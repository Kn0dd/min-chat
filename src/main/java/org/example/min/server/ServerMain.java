package org.example.min.server;

import org.example.min.server.auth.AuthenticationService;
import org.example.min.server.exception.StorageException;
import org.example.min.server.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

public final class ServerMain {
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerMain.class);

    private ServerMain() {}

    public static void main(String[] args) throws IOException, StorageException {
        try {
            ServerConfig config = ServerConfig.load();
            AuthenticationService authenticationService = new AuthenticationService(
                    new UserRepository(config.databasePath()));
            authenticationService.ensureAdministrator();
            try (ChatServer server = new ChatServer(config, authenticationService)) {
                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try {
                        server.close();
                    } catch (IOException exception) {
                        LOGGER.error("Could not stop chat server cleanly", exception);
                    }
                }));
                server.start();
            }
        } catch (IOException | StorageException exception) {
            LOGGER.error("Server startup failed", exception);
            throw exception;
        }
    }
}