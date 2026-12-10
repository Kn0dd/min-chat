package org.example.min.server;

import org.example.min.common.security.TlsContextFactory;
import org.example.min.server.auth.AuthenticationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public final class ChatServer implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChatServer.class);
    private static final Logger ACTION_LOGGER = LoggerFactory.getLogger("org.example.min.actions");
    private final ServerConfig config;
    private final AuthenticationService authenticationService;
    private final ChatRoom chatRoom = new ChatRoom();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ExecutorService clientExecutor = Executors.newCachedThreadPool();
    private volatile boolean running;
    private SSLServerSocket serverSocket;

    ChatServer(ServerConfig config, AuthenticationService authenticationService) {
        this.config = config;
        this.authenticationService = authenticationService;
    }

    public void start() throws IOException {
        running = true;
        try {
            SSLContext tlsContext = TlsContextFactory.createServerContext(config.tlsKeyStorePath(),
                    config.tlsKeyStorePassword().toCharArray());
            try (SSLServerSocket socket = (SSLServerSocket) tlsContext.getServerSocketFactory()
                    .createServerSocket(config.port())) {
                TlsContextFactory.configureServerSocket(socket);
                serverSocket = socket;
                ACTION_LOGGER.info("TLS chat server listening on port {}", config.port());
                while (running) {
                    try {
                        Socket clientSocket = socket.accept();
                        try {
                            clientExecutor.execute(new ClientConnection(clientSocket, objectMapper,
                                    authenticationService, chatRoom));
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