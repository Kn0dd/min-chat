package org.example.min.server;

import org.example.min.server.auth.AuthenticationService;
import org.example.min.server.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatServerPlaintextTest {
    private static final int SOCKET_TIMEOUT_MILLIS = 5000;

    @TempDir
    Path tempDirectory;

    @Test
    void answersPingOverPlainTcpWithoutTlsConfiguration() throws Exception {
        int port;
        try (ServerSocket reservedSocket = new ServerSocket(0)) {
            port = reservedSocket.getLocalPort();
        }

        ChatServer server = new ChatServer(new ServerConfig(port, tempDirectory.resolve("chat.db")),
                new AuthenticationService(new UserRepository(tempDirectory.resolve("chat.db"))));
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> serverTask = executor.submit(() -> {
                server.start();
                return null;
            });
            try (Socket client = connectWhenReady(port)) {
                client.setSoTimeout(SOCKET_TIMEOUT_MILLIS);
                try (BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(client.getOutputStream(), StandardCharsets.UTF_8));
                     BufferedReader reader = new BufferedReader(
                             new InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))) {
                    writer.write("{\"type\":\"PING\"}");
                    writer.newLine();
                    writer.flush();

                    String response = reader.readLine();
                    assertNotNull(response);
                    assertTrue(response.contains("\"type\":\"PONG\""), response);
                }
            } finally {
                server.close();
            }
            serverTask.get(SOCKET_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    private static Socket connectWhenReady(int port) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(SOCKET_TIMEOUT_MILLIS / 1000);
        while (System.nanoTime() < deadline) {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress("localhost", port), 250);
                return socket;
            } catch (ConnectException exception) {
                socket.close();
                Thread.sleep(25);
            }
        }
        throw new ConnectException("Chat server did not start in time");
    }
}