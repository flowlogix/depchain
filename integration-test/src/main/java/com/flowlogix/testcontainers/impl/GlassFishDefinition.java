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

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * Payara and GlassFish.
 */
@SuppressWarnings("checkstyle:MagicNumber")
class GlassFishDefinition implements ServerDefinition {
    @Override
    public String defaultImageName() {
        return "payara/server-full";
    }

    @Override
    public void configure(GenericContainer<?> server) {
        server.withExposedPorts(4848, 8080, 8181, 9009, 8686, 9010)
                .waitingFor(Wait.forLogMessage(".*(Payara Server|GlassFish).*startup time.*\\n", 1));
    }

    @Override
    public void started(GenericContainer<?> server) {
        System.out.printf("# Server debugger location: %s:%d%n", server.getHost(), server.getMappedPort(9009));
        System.out.printf("# Server JMX location: %s:%d,%d%n", server.getHost(),
                server.getMappedPort(8686), server.getMappedPort(9010));
        setServerSystemProperty("adminHost", server.getHost());
        setServerSystemProperty("adminPort", server.getMappedPort(4848));
        setServerSystemProperty("httpPort", server.getMappedPort(8080));
        setServerSystemProperty("httpsPort", server.getMappedPort(8181));
        ServerProperties.setIfBlank("sslPort", server.getMappedPort(8181));
    }

    private static void setServerSystemProperty(String property, Object value) {
        ServerProperties.set(property, value);
        ServerProperties.set("glassfish." + property, value);
    }
}
