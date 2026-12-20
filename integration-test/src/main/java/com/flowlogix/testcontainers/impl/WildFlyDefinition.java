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

import com.flowlogix.plugins.common.ServerFamily;
import org.apache.commons.lang3.StringUtils;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import java.util.List;
import java.util.Map;

/**
 * WildFly, with a management user added.
 * The one in the image only works from inside of the container.
 * Arquillian asks the server for the location of the application, so the server has to listen
 * on the same HTTP ports inside and outside of the container.
 */
record WildFlyDefinition(int httpPort, int httpsPort) implements ServerDefinition {
    static final int MANAGEMENT_PORT = ServerFamily.WILDFLY.getAdminPort();
    static final int DEBUG_PORT = 8787;
    /**
     * System property with the configuration file of the server, standalone-full.xml for example.
     */
    static final String SERVER_CONFIG_PROPERTY = "wildfly.server.config";

    WildFlyDefinition() {
        this(ServerProperties.freePort(), ServerProperties.freePort());
    }

    @Override
    public String defaultImageName() {
        return "quay.io/wildfly/wildfly";
    }

    @Override
    public void configure(GenericContainer<?> server) {
        server.withExposedPorts(MANAGEMENT_PORT, DEBUG_PORT, httpPort, httpsPort)
                .withCommand("sh", "-c", command(System.getProperty(SERVER_CONFIG_PROPERTY)))
                .waitingFor(Wait.forLogMessage(".*WFLYSRV002[56].*\\n", 1));
        server.setPortBindings(List.of(httpPort + ":" + httpPort, httpsPort + ":" + httpsPort));
    }

    @Override
    public void started(GenericContainer<?> server) {
        System.out.printf("# Server debugger location: %s:%d%n", server.getHost(), server.getMappedPort(DEBUG_PORT));
        int managementPort = server.getMappedPort(MANAGEMENT_PORT);
        ServerProperties.server(server.getHost(), managementPort, httpPort, httpsPort);
        ServerProperties.arquillian("wildfly-docker", Map.of("managementAddress", server.getHost(),
                "managementPort", managementPort, "username", ServerFamily.ADMIN_USER, "password", ServerFamily.ADMIN_PASSWORD));
    }

    String command(String serverConfig) {
        return """
                "$JBOSS_HOME/bin/add-user.sh" -u %s -p %s --silent \
                && exec "$JBOSS_HOME/bin/standalone.sh" -b 0.0.0.0 -bmanagement 0.0.0.0 \
                -Djboss.http.port=%d -Djboss.https.port=%d --debug '*:%d'%s"""
                .formatted(ServerFamily.ADMIN_USER, ServerFamily.ADMIN_PASSWORD, httpPort, httpsPort, DEBUG_PORT,
                        StringUtils.isBlank(serverConfig) ? "" : " --server-config='%s'".formatted(serverConfig.strip()));
    }
}
