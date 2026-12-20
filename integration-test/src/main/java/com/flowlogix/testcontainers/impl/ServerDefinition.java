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

import org.apache.commons.lang3.StringUtils;
import org.testcontainers.containers.GenericContainer;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What is different between the application servers that run in a container.
 * Chosen by the {@code server.type} system property
 */
interface ServerDefinition {
    /**
     * System property with the type of the server: payara (default), glassfish, wildfly or openliberty.
     */
    String SERVER_TYPE_PROPERTY = "server.type";

    /**
     * Server types, and what creates their definitions. Payara and GlassFish are the same, and need no type.
     */
    Map<String, Supplier<ServerDefinition>> TYPES = Map.of(
            "", GlassFishDefinition::new,
            "payara", GlassFishDefinition::new,
            "glassfish", GlassFishDefinition::new,
            "wildfly", WildFlyDefinition::new,
            "openliberty", OpenLibertyDefinition::new);

    /**
     * Image to run when none is specified.
     *
     * @return name of the image
     */
    String defaultImageName();

    /**
     * Sets ports, startup command and the way to tell that the server is ready, before the container is started.
     */
    void configure(GenericContainer<?> server);

    /**
     * Tells the tests and Arquillian where the server is, after the container is started.
     */
    void started(GenericContainer<?> server);

    /**
     * Prepares the tests for a server that runs outside of a container, which nothing is known about.
     */
    default void external() {
    }

    static ServerDefinition of(String serverType) {
        return Optional.ofNullable(TYPES.get(StringUtils.stripToEmpty(serverType).toLowerCase(Locale.ROOT)))
                .orElseThrow(() -> new IllegalArgumentException(String.format("Unsupported %s: %s, supported: %s",
                        SERVER_TYPE_PROPERTY, serverType, TYPES.keySet().stream().filter(StringUtils::isNotEmpty).sorted()
                                .collect(Collectors.joining(", "))))).get();
    }
}
