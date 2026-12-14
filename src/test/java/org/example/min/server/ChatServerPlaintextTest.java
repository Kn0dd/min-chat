package org.example.min.server;

import org.example.min.server.auth.AuthenticationService;
import org.example.min.server.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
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
            try {
                assertTrue(server.awaitStarted(SOCKET_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS),
                        "Chat server did not start in time");
                try (Socket client = new Socket("localhost", port)) {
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
                }
            } finally {
                server.close();
            }
            serverTask.get(SOCKET_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    @Test
    void removesIdleClientThatStopsSendingRequests() throws Exception {
        int port;
        try (ServerSocket reservedSocket = new ServerSocket(0)) {
            port = reservedSocket.getLocalPort();
        }

        ChatServer server = new ChatServer(new ServerConfig(port, tempDirectory.resolve("chat.db")),
                new AuthenticationService(new UserRepository(tempDirectory.resolve("chat.db"))), 500);
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> serverTask = executor.submit(() -> {
                server.start();
                return null;
            });
            try {
                assertTrue(server.awaitStarted(SOCKET_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS),
                        "Chat server did not start in time");
                try (Socket activeClient = new Socket("localhost", port);
                     BufferedWriter activeWriter = new BufferedWriter(
                             new OutputStreamWriter(activeClient.getOutputStream(), StandardCharsets.UTF_8));
                     BufferedReader activeReader = new BufferedReader(
                             new InputStreamReader(activeClient.getInputStream(), StandardCharsets.UTF_8))) {
                    activeClient.setSoTimeout(SOCKET_TIMEOUT_MILLIS);
                    sendRegistration(activeWriter, "active-login", "Active User");
                    assertTrue(activeReader.readLine().contains("\"type\":\"AUTH_RESULT\""));

                    try (ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor()) {
                        ScheduledFuture<?> heartbeat = heartbeatExecutor.scheduleAtFixedRate(() -> {
                            try {
                                sendPing(activeWriter);
                            } catch (IOException exception) {
                                throw new RuntimeException(exception);
                            }
                        }, 0, 50, TimeUnit.MILLISECONDS);
                        try {
                            try (Socket idleClient = new Socket("localhost", port);
                                 BufferedWriter idleWriter = new BufferedWriter(
                                         new OutputStreamWriter(idleClient.getOutputStream(), StandardCharsets.UTF_8));
                                 BufferedReader idleReader = new BufferedReader(
                                         new InputStreamReader(idleClient.getInputStream(), StandardCharsets.UTF_8))) {
                                idleClient.setSoTimeout(SOCKET_TIMEOUT_MILLIS);
                                sendRegistration(idleWriter, "idle-login", "Idle User");
                                assertTrue(idleReader.readLine().contains("\"type\":\"AUTH_RESULT\""));

                                String joinedCount = readUserCount(activeReader);
                                assertTrue(joinedCount.contains("\"userCount\":2"), joinedCount);

                                String leftCount = readUserCount(activeReader);
                                assertTrue(leftCount.contains("\"userCount\":1"), leftCount);
                            }
                        } finally {
                            heartbeat.cancel(false);
                        }
                    }
                }
            } finally {
                server.close();
            }
            serverTask.get(SOCKET_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    private static void sendRegistration(BufferedWriter writer, String username, String nickname) throws Exception {
        writer.write("{\"type\":\"REGISTER\",\"username\":\"" + username
                + "\",\"password\":\"Secure-pass1\",\"nickname\":\"" + nickname + "\"}");
        writer.newLine();
        writer.flush();
    }

    private static void sendPing(BufferedWriter writer) throws IOException {
        writer.write("{\"type\":\"PING\"}");
        writer.newLine();
        writer.flush();
    }

    private static String readUserCount(BufferedReader reader) throws Exception {
        while (true) {
            String response = reader.readLine();
            assertNotNull(response);
            if (response.contains("\"type\":\"USER_COUNT\"")) {
                return response;
            }
            assertTrue(response.contains("\"type\":\"PONG\""), response);
        }
    }
}