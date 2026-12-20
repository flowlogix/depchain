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
import com.flowlogix.testcontainers.ContainerInterface;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import java.util.Optional;
import java.util.function.Consumer;
import static java.util.function.Predicate.not;

/**
 * Runs the application server in a container. The type of the server is the {@code server.type} system property:
 * Payara (default), GlassFish, WildFly or OpenLiberty
 */
public class AppServerTestContainer implements ContainerInterface {
    private GenericContainer<?> server;

    @SuppressWarnings("checkstyle:MagicNumber")
    @Override
    public ContainerInterface start(Consumer<GenericContainer<?>> preStart, Consumer<GenericContainer<?>> postStart) {
        ServerDefinition definition = ServerDefinition.TYPES
                .get(ServerFamily.of(System.getProperty(ServerFamily.PROPERTY))).get();
        if (Boolean.getBoolean("test.containers.skip")) {
            definition.external();
        } else if (server == null) {
            Optional<String> imageName = Optional.ofNullable(System.getProperty("payara.image.name",
                            System.getProperty("server.image.name")))
                    .filter(not(String::isBlank));
            double memory = Double.parseDouble(System.getProperty("payara.memory.gb",
                    System.getProperty("server.memory.gb", "1.5")));
            server = new GenericContainer<>(DockerImageName.parse(imageName.orElseGet(definition::defaultImageName)))
                    .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig()
                            .withMemory((long) (memory * 1024 * 1024 * 1024)));
            definition.configure(server);
            preStart.accept(server);
            if (Boolean.getBoolean("test.containers.jdk.turn-off-sve")) {
                server.getEnvMap().compute("JAVA_TOOL_OPTIONS",
                        (k, v) ->  v == null ? "-XX:UseSVE=0" : v + " -XX:UseSVE=0");
            }
            server.start();
            definition.started(server);
            postStart.accept(server);
        }
        return this;
    }

    @Override
    public ContainerInterface stop() {
        if (server != null && server.isRunning()) {
            server.stop();
        }
        server = null;
        return this;
    }
}
