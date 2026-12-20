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
package com.flowlogix.testcontainers.its;

import com.flowlogix.testcontainers.ContainerInterface;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Open Liberty that runs outside of a container, which is what the server-local and server-remote profiles are.
 * Against a server with a certificate that it made for itself, like the one of Open Liberty.
 * One test at a time, because system properties and the default SSL context are the same for all tests
 */
@ResourceLock(Resources.SYSTEM_PROPERTIES)
class OpenLibertyTrustIT {
    private static final char[] PASSWORD = "changeit".toCharArray();
    private static final String HOST_PROPERTY = "arq.container.openliberty-remote.configuration.hostName";
    private static final String PORT_PROPERTY = "arq.container.openliberty-remote.configuration.httpsPort";
    private static final Map<String, String> PROPERTIES = Map.of("server.type", "openliberty",
            "test.containers.skip", "true", "arquillian.launch", "openliberty-remote");
    private static HttpsServer server;
    private static SSLContext defaultContext;

    @BeforeAll
    static void startServer(@TempDir Path directory) throws Exception {
        defaultContext = SSLContext.getDefault();
        Path keyStoreFile = directory.resolve("server.p12");
        Path keytoolOutput = directory.resolve("keytool.log");
        Process keytool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", "server", "-keyalg", "RSA", "-dname", "CN=localhost",
                "-ext", "SAN=dns:localhost,ip:127.0.0.1", "-validity", "1", "-storetype", "PKCS12",
                "-keystore", keyStoreFile.toString(), "-storepass", new String(PASSWORD))
                // keytool reports what it made as an error, which is a warning of the build
                .redirectErrorStream(true).redirectOutput(keytoolOutput.toFile()).start();
        int exitCode = keytool.waitFor();
        assertThat(exitCode).as(Files.readString(keytoolOutput)).isZero();

        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(keyStoreFile)) {
            keyStore.load(input, PASSWORD);
        }
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(keyStore, PASSWORD);
        SSLContext serverContext = SSLContext.getInstance("TLS");
        serverContext.init(keys.getKeyManagers(), null, null);

        server = HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(serverContext));
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(HttpsURLConnection.HTTP_NO_CONTENT, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @BeforeEach
    void serverOutsideOfContainer() {
        PROPERTIES.forEach(System::setProperty);
        System.setProperty(PORT_PROPERTY, String.valueOf(server.getAddress().getPort()));
    }

    @AfterEach
    void restore() {
        PROPERTIES.keySet().forEach(System::clearProperty);
        System.clearProperty(HOST_PROPERTY);
        System.clearProperty(PORT_PROPERTY);
        SSLContext.setDefault(defaultContext);
    }

    @Test
    void serverOnThisMachineIsTrusted() throws Exception {
        assertThatThrownBy(() -> status(SSLContext.getDefault())).isInstanceOf(SSLHandshakeException.class);
        System.setProperty(HOST_PROPERTY, "localhost");
        ContainerInterface.create(container -> { }, container -> { }).orElseThrow();
        assertThat(status(SSLContext.getDefault())).isEqualTo(HttpsURLConnection.HTTP_NO_CONTENT);
    }

    @Test
    void serverSomewhereElseIsLeftAlone() throws Exception {
        System.setProperty(HOST_PROPERTY, "192.0.2.1");
        ContainerInterface.create(container -> { }, container -> { }).orElseThrow();
        assertThat(SSLContext.getDefault()).isSameAs(defaultContext);
    }

    private static int status(SSLContext context) throws Exception {
        var connection = (HttpsURLConnection) new URL("https://localhost:" + server.getAddress().getPort() + "/")
                .openConnection();
        connection.setSSLSocketFactory(context.getSocketFactory());
        try {
            return connection.getResponseCode();
        } finally {
            connection.disconnect();
        }
    }
}
