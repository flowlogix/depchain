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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static com.flowlogix.testcontainers.impl.ServerProperties.ARQUILLIAN_LAUNCH_PROPERTY;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * One at a time, because system properties are the same for all tests that run in parallel.
 */
@ResourceLock(Resources.SYSTEM_PROPERTIES)
class ServerPropertiesTest {
    private static final String PROPERTY = ServerPropertiesTest.class.getName();
    private static final String ARQUILLIAN_PROPERTY = "arq.container.mine.configuration.managementPort";
    private String launched;

    @BeforeEach
    void saveProperties() {
        launched = System.clearProperty(ARQUILLIAN_LAUNCH_PROPERTY);
    }

    @AfterEach
    void restoreProperties() {
        List.of(PROPERTY, ARQUILLIAN_PROPERTY, ARQUILLIAN_LAUNCH_PROPERTY).forEach(System::clearProperty);
        Optional.ofNullable(launched).ifPresent(value -> System.setProperty(ARQUILLIAN_LAUNCH_PROPERTY, value));
    }

    @Test
    void setIfBlank() {
        ServerProperties.setIfBlank(PROPERTY, 1);
        assertThat(System.getProperty(PROPERTY)).isEqualTo("1");
        ServerProperties.setIfBlank(PROPERTY, 2);
        assertThat(System.getProperty(PROPERTY)).isEqualTo("1");
        System.setProperty(PROPERTY, " ");
        ServerProperties.setIfBlank(PROPERTY, 3);
        assertThat(System.getProperty(PROPERTY)).isEqualTo("3");
    }

    @Test
    void launchedArquillianContainerIsConfigured() {
        System.setProperty(ARQUILLIAN_LAUNCH_PROPERTY, "mine");
        assertThat(ServerProperties.arquillian("wildfly-docker", Map.of("managementPort", 1))).isEqualTo("mine");
        assertThat(System.getProperty(ARQUILLIAN_PROPERTY)).isEqualTo("1");
        assertThat(System.getProperty(ARQUILLIAN_LAUNCH_PROPERTY)).isEqualTo("mine");
    }

    @Test
    void defaultArquillianContainerIsLaunched() {
        assertThat(ServerProperties.arquillian("wildfly-docker", Map.of())).isEqualTo("wildfly-docker");
        assertThat(System.getProperty(ARQUILLIAN_LAUNCH_PROPERTY)).isEqualTo("wildfly-docker");
    }
}
