package org.example.min.common.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TlsContextFactoryTest {
    private static final String STORE_PASSWORD = "test-password";
    private static final int SOCKET_TIMEOUT_MILLIS = 5000;

    @TempDir
    Path tempDirectory;

    private Path keyStorePath;
    private Path trustStorePath;

    @BeforeEach
    void createCertificateAndTrustStore() throws Exception {
        keyStorePath = tempDirectory.resolve("server.p12");
        trustStorePath = tempDirectory.resolve("client-truststore.p12");
        Path certificatePath = tempDirectory.resolve("server.crt");

        runKeytool("-genkeypair", "-alias", "test-server", "-keyalg", "RSA", "-keysize", "2048",
                "-validity", "2", "-dname", "CN=localhost", "-ext", "SAN=dns:localhost",
                "-storetype", "PKCS12", "-keystore", keyStorePath.toString(), "-storepass", STORE_PASSWORD,
                "-keypass", STORE_PASSWORD, "-noprompt");
        runKeytool("-exportcert", "-rfc", "-alias", "test-server", "-keystore", keyStorePath.toString(),
                "-storepass", STORE_PASSWORD, "-file", certificatePath.toString());
        runKeytool("-importcert", "-noprompt", "-alias", "test-server", "-file", certificatePath.toString(),
                "-storetype", "PKCS12", "-keystore", trustStorePath.toString(), "-storepass", STORE_PASSWORD);
    }

    @Test
    void establishesTlsAndExchangesDataWithTrustedCertificate() throws Exception {
        SSLContext serverContext = serverContext();
        SSLContext clientContext = clientContext();

        try (SSLServerSocket serverSocket = createServerSocket(serverContext);
             ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<String> serverProtocol = acceptHandshakeAndRespond(serverSocket, executor);
            try (SSLSocket clientSocket = connectClient(serverSocket, clientContext, "localhost")) {
                clientSocket.setSoTimeout(SOCKET_TIMEOUT_MILLIS);
                clientSocket.startHandshake();
                byte[] response = clientSocket.getInputStream().readNBytes(6);
                assertArrayEquals("tls-ok".getBytes(StandardCharsets.UTF_8), response);
                assertTlsProtocol(clientSocket.getSession().getProtocol());
            }
            assertTlsProtocol(serverProtocol.get(SOCKET_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS));
        }
    }

    @Test
    void rejectsCertificateForDifferentHostname() throws Exception {
        SSLContext serverContext = serverContext();
        SSLContext clientContext = clientContext();

        try (SSLServerSocket serverSocket = createServerSocket(serverContext);
             ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<String> serverProtocol = acceptHandshakeAndRespond(serverSocket, executor);
            try (SSLSocket clientSocket = connectClient(serverSocket, clientContext, "not-localhost.example")) {
                clientSocket.setSoTimeout(SOCKET_TIMEOUT_MILLIS);
                assertThrows(SSLHandshakeException.class, clientSocket::startHandshake);
            }
            assertThrows(ExecutionException.class,
                    () -> serverProtocol.get(SOCKET_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS));
        }
    }

    @Test
    void rejectsIncorrectServerKeystorePassword() {
        assertThrows(IOException.class,
                () -> TlsContextFactory.createServerContext(keyStorePath, "wrong-password".toCharArray()));
    }

    @Test
    void rejectsKeystoreWithoutPrivateKey() {
        assertThrows(IOException.class,
                () -> TlsContextFactory.createServerContext(trustStorePath, STORE_PASSWORD.toCharArray()));
    }

    private SSLContext serverContext() throws IOException {
        return TlsContextFactory.createServerContext(keyStorePath, STORE_PASSWORD.toCharArray());
    }

    private SSLContext clientContext() throws IOException {
        return TlsContextFactory.createClientContext(trustStorePath, STORE_PASSWORD.toCharArray());
    }

    private static SSLServerSocket createServerSocket(SSLContext context) throws IOException {
        SSLServerSocket serverSocket = (SSLServerSocket) context.getServerSocketFactory().createServerSocket(0);
        TlsContextFactory.configureServerSocket(serverSocket);
        return serverSocket;
    }

    private static Future<String> acceptHandshakeAndRespond(SSLServerSocket serverSocket,
                                                             ExecutorService executor) {
        return executor.submit(() -> {
            try (SSLSocket socket = (SSLSocket) serverSocket.accept()) {
                socket.setSoTimeout(SOCKET_TIMEOUT_MILLIS);
                socket.startHandshake();
                socket.getOutputStream().write("tls-ok".getBytes(StandardCharsets.UTF_8));
                return socket.getSession().getProtocol();
            }
        });
    }

    private static SSLSocket connectClient(SSLServerSocket serverSocket, SSLContext context, String peerHost)
            throws IOException {
        Socket transport = new Socket();
        transport.connect(new InetSocketAddress("localhost", serverSocket.getLocalPort()), SOCKET_TIMEOUT_MILLIS);
        SSLSocket socket = (SSLSocket) context.getSocketFactory()
                .createSocket(transport, peerHost, serverSocket.getLocalPort(), true);
        TlsContextFactory.configureClientSocket(socket);
        return socket;
    }

    private static void runKeytool(String... arguments) throws Exception {
        String executable = System.getProperty("os.name").toLowerCase().contains("win")
                ? "keytool.exe" : "keytool";
        Path keytool = Path.of(System.getProperty("java.home"), "bin", executable);
        ArrayList<String> command = new ArrayList<>();
        command.add(keytool.toString());
        command.addAll(List.of(arguments));

        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.waitFor(), output);
    }

    private static void assertTlsProtocol(String protocol) {
        assertTrue(protocol.equals("TLSv1.2") || protocol.equals("TLSv1.3"));
    }
}