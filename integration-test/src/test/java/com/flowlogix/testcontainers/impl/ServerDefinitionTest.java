/*
 * Copyright (C) 2011-2026 Flow Logix, Inc. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.flowlogix.testcontainers.impl;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.GenericContainer;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServerDefinitionTest {
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "payara", "glassfish", "Payara"})
    void payaraAndGlassFishByDefault(String serverType) {
        assertThat(ServerDefinition.of(serverType)).isInstanceOf(GlassFishDefinition.class);
        assertThat(ServerDefinition.of(serverType).defaultImageName()).isEqualTo("payara/server-full");
    }

    @Test
    void unsupported() {
        assertThatThrownBy(() -> ServerDefinition.of("tomcat"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported server.type: tomcat, supported: glassfish, openliberty, payara, wildfly");
    }

    @Nested
    class WildFly {
        private static final int HTTP_PORT = 12080;
        private static final int HTTPS_PORT = 12443;
        private final WildFlyDefinition definition = new WildFlyDefinition(HTTP_PORT, HTTPS_PORT);

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " "})
        void commandAddsUserAndListensOnAllInterfaces(String serverConfig) {
            assertThat(definition.command(serverConfig))
                    .startsWith("\"$JBOSS_HOME/bin/add-user.sh\" -u admin -p admin --silent && exec ")
                    .contains("standalone.sh\" -b 0.0.0.0 -bmanagement 0.0.0.0")
                    .contains("-Djboss.http.port=12080 -Djboss.https.port=12443")
                    .endsWith("--debug '*:8787'");
        }

        @Test
        void commandWithServerConfig() {
            assertThat(definition.command(" standalone-full.xml ")).endsWith(" --server-config='standalone-full.xml'");
        }

        @Test
        void sameHttpPortsInsideAndOutside() {
            try (var server = new GenericContainer<>("quay.io/wildfly/wildfly")) {
                definition.configure(server);
                assertThat(server.getPortBindings()).containsExactlyInAnyOrder("12080:12080/tcp", "12443:12443/tcp");
                assertThat(server.getExposedPorts()).containsExactly(WildFlyDefinition.MANAGEMENT_PORT,
                        WildFlyDefinition.DEBUG_PORT, HTTP_PORT, HTTPS_PORT);
                assertThat(server.getCommandParts()).startsWith("sh", "-c");
            }
        }
    }

    @Nested
    class OpenLiberty {
        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " "})
        void jakartaEEByDefault(String features) throws Exception {
            assertThat(features(OpenLibertyDefinition.serverConfig("localhost", features)))
                    .containsExactly("jakartaee-11.0", "restConnector-2.0");
        }

        @Test
        void featuresFromProperty() throws Exception {
            assertThat(features(OpenLibertyDefinition.serverConfig("localhost", "webProfile-10.0, mpHealth-4.0,")))
                    .containsExactly("webProfile-10.0", "mpHealth-4.0", "restConnector-2.0");
        }

        @Test
        void valuesAreEscaped() throws Exception {
            Document config = parse(OpenLibertyDefinition.serverConfig("a\"<&b", "x<y"));
            assertThat(attribute(config, "variable", "value")).isEqualTo("a\"<&b");
            assertThat(features(OpenLibertyDefinition.serverConfig("a\"<&b", "x<y"))).first().isEqualTo("x<y");
        }

        private List<String> features(String config) throws Exception {
            NodeList nodes = parse(config).getElementsByTagName("feature");
            List<String> features = new ArrayList<>();
            for (int ii = 0; ii < nodes.getLength(); ii++) {
                features.add(nodes.item(ii).getTextContent());
            }
            return features;
        }

        private String attribute(Document config, String element, String attribute) {
            return config.getElementsByTagName(element).item(0).getAttributes().getNamedItem(attribute).getNodeValue();
        }

        private Document parse(String config) throws Exception {
            return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(config)));
        }
    }
}
