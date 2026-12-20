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

import com.flowlogix.plugins.common.Hosts;
import com.flowlogix.plugins.common.OpenLiberty;
import com.flowlogix.plugins.common.ServerFamily;
import com.google.common.xml.XmlEscapers;
import nl.altindag.ssl.SSLFactory;
import nl.altindag.ssl.util.CertificateExtractingClient;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.images.builder.Transferable;
import javax.net.ssl.SSLContext;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import static com.flowlogix.testcontainers.impl.ServerProperties.arquillianProperty;

/**
 * Open Liberty, with the configuration of the server in the image replaced.
 * The one here lets Arquillian deploy from outside of the container,
 * which is done over HTTPS with a user name and a password.
 * More configuration can be added before the container starts,
 * by copying files to {@code /config/configDropins/overrides}
 */
class OpenLibertyDefinition implements ServerDefinition {
    static final String SERVER_CONFIG = "/config/server.xml";
    static final int HTTP_PORT = ServerFamily.OPENLIBERTY.getHttpPort();
    static final int HTTPS_PORT = ServerFamily.OPENLIBERTY.getAdminPort();
    static final int DEBUG_PORT = 7777;
    /**
     * System property with the features of the server, separated by commas.
     */
    static final String FEATURES_PROPERTY = "openliberty.features";
    static final String DEFAULT_FEATURES = "jakartaee-11.0";
    /**
     * Seconds to wait for an application to start, the default of Arquillian is too short for a new server.
     */
    static final int DEPLOY_TIMEOUT = 120;
    /**
     * A server that does not show its certificate for this long is not going to, and the build does not wait forever.
     */
    static final int TRUST_TIMEOUT_MILLIS = 30_000;

    @Override
    public String defaultImageName() {
        return "icr.io/appcafe/open-liberty:full-java25-openj9-ubi-minimal";
    }

    @Override
    public void configure(GenericContainer<?> server) {
        String config = serverConfig(DockerClientFactory.instance().dockerHostIpAddress(),
                System.getProperty(FEATURES_PROPERTY));
        server.withExposedPorts(HTTP_PORT, HTTPS_PORT, DEBUG_PORT)
                .withCopyToContainer(Transferable.of(config), SERVER_CONFIG)
                .withEnv("WLP_DEBUG_SUSPEND", "n")
                .withEnv("WLP_DEBUG_REMOTE", "y")
                // clean, because what the image remembers is for the features of its own configuration
                .withCommand("/opt/ol/wlp/bin/server", "debug", OpenLiberty.DEFAULT_SERVER, "--clean")
                .waitingFor(new WaitAllStrategy()
                        .withStrategy(Wait.forLogMessage(".*CWWKF0011I.*\\n", 1))
                        .withStrategy(Wait.forListeningPorts(HTTPS_PORT)));
    }

    @Override
    public void started(GenericContainer<?> server) {
        System.out.printf("# Server debugger location: %s:%d%n", server.getHost(), server.getMappedPort(DEBUG_PORT));
        int httpPort = server.getMappedPort(HTTP_PORT);
        int httpsPort = server.getMappedPort(HTTPS_PORT);
        ServerProperties.server(server.getHost(), httpsPort, httpPort, httpsPort);

        // Arquillian cannot be told to accept the certificate that the server made for itself
        trust(server.getHost(), httpsPort);

        String container = ServerProperties.arquillian("openliberty-remote", Map.of("hostName", server.getHost(),
                "serverName", OpenLiberty.DEFAULT_SERVER,
                "username", ServerFamily.ADMIN_USER, "password", ServerFamily.ADMIN_PASSWORD,
                "httpPort", httpPort, "httpsPort", httpsPort));
        ServerProperties.setIfBlank(arquillianProperty(container, "appDeployTimeout"), DEPLOY_TIMEOUT);
    }

    /**
     * Arquillian deploys remotely to a server that it is given the host of, over HTTPS.
     * A server on this machine made its certificate itself too, so it is trusted here.
     * A server anywhere else has to have a certificate that this JVM trusts already.
     */
    @Override
    public void external() {
        String container = System.getProperty(ServerProperties.ARQUILLIAN_LAUNCH_PROPERTY, "");
        String host = System.getProperty(arquillianProperty(container, "hostName"), "");
        if (!host.isBlank() && Hosts.isLoopback(host)) {
            trust(host, Integer.getInteger(arquillianProperty(container, "httpsPort"), HTTPS_PORT));
        }
    }

    /**
     * Makes this JVM trust the certificate that the server made for itself,
     * in addition to the certificates that the JVM trusts already.
     */
    private static void trust(String host, int port) {
        String server = "https://%s:%d".formatted(host, port);
        var certificates = CertificateExtractingClient.builder().withTimeout(TRUST_TIMEOUT_MILLIS).build().get(server);
        Validate.validState(!certificates.isEmpty(), "No certificate from the server at %s", server);
        SSLContext.setDefault(SSLFactory.builder().withDefaultTrustMaterial().withTrustMaterial(certificates)
                .build().getSslContext());
    }

    /**
     * Configuration of the server, in place of the one in the image.
     *
     * @param hostName name that the server is reached by, which its certificate is made for
     * @param features features of the server, separated by commas, Jakarta EE when blank
     */
    static String serverConfig(String hostName, String features) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <server description="Integration tests">
                    <featureManager>
                        %s
                        %s
                    </featureManager>
                    <variable name="defaultHostName" value="%s"/>
                    <quickStartSecurity userName="%s" userPassword="%s"/>
                    <keyStore id="defaultKeyStore" password="integration-tests"/>
                    <httpEndpoint id="defaultHttpEndpoint" host="*" httpPort="%d" httpsPort="%d"/>
                    <!-- Arquillian deploys by uploading applications here -->
                    %s
                    <applicationMonitor updateTrigger="polled" pollingRate="500ms"/>
                </server>
                """.formatted(Arrays.stream(StringUtils.defaultIfBlank(features, DEFAULT_FEATURES).split(","))
                        .map(String::strip).filter(StringUtils::isNotEmpty)
                        .map(feature -> "<feature>%s</feature>".formatted(XmlEscapers.xmlContentEscaper().escape(feature)))
                        .collect(Collectors.joining("\n        ")),
                OpenLiberty.REST_CONNECTOR_FEATURE, XmlEscapers.xmlAttributeEscaper().escape(hostName),
                ServerFamily.ADMIN_USER, ServerFamily.ADMIN_PASSWORD, HTTP_PORT, HTTPS_PORT, OpenLiberty.REMOTE_FILE_ACCESS);
    }
}
