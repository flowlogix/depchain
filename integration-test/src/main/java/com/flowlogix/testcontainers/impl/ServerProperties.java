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

import lombok.SneakyThrows;
import org.apache.commons.lang3.StringUtils;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.Map;

/**
 * System properties that tell the tests and Arquillian where the server is.
 */
final class ServerProperties {
    static final String ARQUILLIAN_LAUNCH_PROPERTY = "arquillian.launch";

    private ServerProperties() {
    }

    static void set(String property, Object value) {
        System.setProperty(property, String.valueOf(value));
    }

    static void setIfBlank(String property, Object value) {
        if (StringUtils.isBlank(System.getProperty(property))) {
            set(property, value);
        }
    }

    /**
     * Where the server is, for the tests.
     */
    static void server(String host, int adminPort, int httpPort, int httpsPort) {
        Map.of("adminHost", host, "adminPort", adminPort, "httpPort", httpPort, "httpsPort", httpsPort)
                .forEach(ServerProperties::set);
        setIfBlank("sslPort", httpsPort);
    }

    /**
     * Configures the Arquillian container that the tests run with, the one that is launched.
     * When none is chosen, the default one is, so the properties set here are the ones that are used
     *
     * @return name of the Arquillian container that was configured
     */
    static String arquillian(String defaultContainer, Map<String, ?> configuration) {
        setIfBlank(ARQUILLIAN_LAUNCH_PROPERTY, defaultContainer);
        String container = System.getProperty(ARQUILLIAN_LAUNCH_PROPERTY);
        configuration.forEach((property, value) -> set(arquillianProperty(container, property), value));
        return container;
    }

    /**
     * Arquillian reads these in addition to arquillian.xml, so the container does not have to be there.
     */
    static String arquillianProperty(String container, String property) {
        return String.format("arq.container.%s.configuration.%s", container, property);
    }

    /**
     * For servers that have to listen on the same port inside and outside of the container.
     */
    @SneakyThrows(IOException.class)
    static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
