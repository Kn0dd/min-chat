package org.example.min.server;

import org.example.min.server.auth.AuthenticationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

public final class ChatServer implements AutoCloseable {
    private static final int CLIENT_READ_TIMEOUT_MILLIS = 15000;
    private static final Logger LOGGER = LoggerFactory.getLogger(ChatServer.class);
    private static final Logger ACTION_LOGGER = LoggerFactory.getLogger("org.example.min.actions");
    private final ServerConfig config;
    private final AuthenticationService authenticationService;
    private final int clientReadTimeoutMillis;
    private final ChatRoom chatRoom = new ChatRoom();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ExecutorService clientExecutor = Executors.newCachedThreadPool();
    private final CountDownLatch started = new CountDownLatch(1);
    private volatile boolean running;
    private ServerSocket serverSocket;

    ChatServer(ServerConfig config, AuthenticationService authenticationService) {
        this(config, authenticationService, CLIENT_READ_TIMEOUT_MILLIS);
    }

    ChatServer(ServerConfig config, AuthenticationService authenticationService, int clientReadTimeoutMillis) {
        this.config = config;
        this.authenticationService = authenticationService;
        if (clientReadTimeoutMillis < 1) {
            throw new IllegalArgumentException("Client read timeout must be positive");
        }
        this.clientReadTimeoutMillis = clientReadTimeoutMillis;
    }

    public void start() throws IOException {
        running = true;
        try {
            try (ServerSocket socket = new ServerSocket(config.port())) {
                serverSocket = socket;
                started.countDown();
                ACTION_LOGGER.info("Chat server listening on port {}", config.port());
                while (running) {
                    try {
                        Socket clientSocket = socket.accept();
                        try {
                            clientExecutor.execute(new ClientConnection(clientSocket, objectMapper,
                                    authenticationService, chatRoom, clientReadTimeoutMillis));
                            ACTION_LOGGER.info("Client connected");
                        } catch (RejectedExecutionException exception) {
                            clientSocket.close();
                            LOGGER.error("Could not accept a client connection", exception);
                        }
                    } catch (SocketException exception) {
                        if (running) {
                            throw exception;
                        }
                    }
                }
            }
        } finally {
            running = false;
            serverSocket = null;
            chatRoom.closeAll();
            clientExecutor.shutdownNow();
        }
    }

    boolean awaitStarted(long timeout, TimeUnit unit) throws InterruptedException {
        return started.await(timeout, unit);
    }

    @Override
    public void close() throws IOException {
        running = false;
        if (serverSocket != null) {
            serverSocket.close();
        }
        chatRoom.closeAll();
        clientExecutor.shutdownNow();
    }
}