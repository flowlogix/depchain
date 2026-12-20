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
import org.testcontainers.containers.GenericContainer;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What is different between the application servers that run in a container.
 * Chosen by the {@code server.type} system property
 */
interface ServerDefinition {
    /**
     * What creates the definition of each server.
     */
    Map<ServerFamily, Supplier<ServerDefinition>> TYPES = Map.of(
            ServerFamily.GLASSFISH, GlassFishDefinition::new,
            ServerFamily.WILDFLY, WildFlyDefinition::new,
            ServerFamily.OPENLIBERTY, OpenLibertyDefinition::new);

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
}
