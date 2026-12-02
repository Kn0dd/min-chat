package org.example.min.server;

import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.ErrorCode;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.protocol.ServerResponse;
import org.example.min.server.auth.AuthenticationResult;
import org.example.min.server.auth.AuthenticationService;
import org.example.min.server.exception.AuthenticationException;
import org.example.min.server.exception.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

final class ClientConnection implements Runnable {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientConnection.class);
    private static final Logger ACTION_LOGGER = LoggerFactory.getLogger("org.example.min.actions");
    private final Socket socket;
    private final ObjectMapper objectMapper;
    private final AuthenticationService authenticationService;
    private final ChatRoom chatRoom;
    private final Object writeLock = new Object();
    private BufferedWriter writer;
    private String authenticatedUsername;

    ClientConnection(Socket socket, ObjectMapper objectMapper, AuthenticationService authenticationService,
                     ChatRoom chatRoom) {
        this.socket = socket;
        this.objectMapper = objectMapper;
        this.authenticationService = authenticationService;
        this.chatRoom = chatRoom;
    }

    @Override
    public void run() {
        try (socket;
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter connectionWriter = new BufferedWriter(
                     new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            writer = connectionWriter;
            String line;
            while ((line = reader.readLine()) != null) {
                handle(line);
            }
        } catch (IOException exception) {
            LOGGER.error("Socket I/O failed for a client connection", exception);
        } finally {
            chatRoom.leave(this);
            if (authenticatedUsername != null) {
                ACTION_LOGGER.info("User disconnected: {}", authenticatedUsername);
            }
        }
    }

    void send(ServerResponse response) throws IOException {
        synchronized (writeLock) {
            if (writer == null) {
                throw new IOException("Connection is not ready");
            }
            writer.write(objectMapper.writeValueAsString(response));
            writer.newLine();
            writer.flush();
        }
    }

    void closeConnection() {
        try {
            socket.close();
        } catch (IOException ignored) {
            // The connection is already closed.
        }
    }

    private void handle(String line) throws IOException {
        ServerResponse response;
        try {
            ClientRequest request = objectMapper.readValue(line, ClientRequest.class);
            if (request == null || request.type() == null) {
                response = ServerResponse.error(ErrorCode.INVALID_REQUEST, "A message type is required");
            } else if (request.type() == MessageType.PING) {
                response = ServerResponse.pong();
            } else if (request.type() == MessageType.REGISTER || request.type() == MessageType.LOGIN) {
                response = authenticate(request);
            } else if (request.type() == MessageType.CHAT_SEND) {
                response = sendChatMessage(request);
            } else {
                response = ServerResponse.error(ErrorCode.NOT_IMPLEMENTED, "This command is not available yet");
            }
        } catch (JacksonException exception) {
            LOGGER.error("Rejected malformed JSON request");
            response = ServerResponse.error(ErrorCode.INVALID_REQUEST, "Invalid JSON request");
        } catch (StorageException exception) {
            LOGGER.error("Could not access user storage", exception);
            response = ServerResponse.error(ErrorCode.SERVER_ERROR, "The server could not process the request");
        }

        if (response != null) {
            send(response);
        }
    }

    private ServerResponse authenticate(ClientRequest request) throws StorageException {
        if (authenticatedUsername != null) {
            return ServerResponse.error(ErrorCode.ALREADY_AUTHENTICATED, "This connection is already authenticated");
        }
        AuthenticationResult result;
        try {
            result = request.type() == MessageType.REGISTER
                    ? authenticationService.register(request.username(), request.password())
                    : authenticationService.login(request.username(), request.password());
        } catch (AuthenticationException exception) {
            ACTION_LOGGER.info("Authentication attempt failed");
            return new ServerResponse(MessageType.AUTH_RESULT, false, null, exception.getMessage(), null,
                    exception.errorCode());
        }

        authenticatedUsername = result.username();
        int userCount = chatRoom.join(this);
        if (request.type() == MessageType.REGISTER) {
            ACTION_LOGGER.info("User registered: {}", authenticatedUsername);
        } else {
            ACTION_LOGGER.info("User authenticated: {}", authenticatedUsername);
        }
        return new ServerResponse(MessageType.AUTH_RESULT, true, authenticatedUsername,
                result.message(), userCount, null);
    }

    private ServerResponse sendChatMessage(ClientRequest request) {
        if (authenticatedUsername == null) {
            return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "Sign in before sending chat messages");
        }
        if (request.content() == null || request.content().isBlank() || request.content().length() > 2000) {
            return ServerResponse.error(ErrorCode.INVALID_REQUEST, "Message must contain between 1 and 2000 characters");
        }

        chatRoom.broadcastMessage(authenticatedUsername, request.content().strip());
        ACTION_LOGGER.info("Chat message sent by {}", authenticatedUsername);
        return null;
    }
}