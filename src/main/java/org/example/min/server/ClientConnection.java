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
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

final class ClientConnection implements Runnable {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientConnection.class);
    private static final Logger ACTION_LOGGER = LoggerFactory.getLogger("org.example.min.actions");
    private final Socket socket;
    private final ObjectMapper objectMapper;
    private final AuthenticationService authenticationService;
    private final ChatRoom chatRoom;
    private final int readTimeoutMillis;
    private final Object writeLock = new Object();
    private BufferedWriter writer;
    private String authenticatedLogin;
    private String displayNickname;

    ClientConnection(Socket socket, ObjectMapper objectMapper, AuthenticationService authenticationService,
                     ChatRoom chatRoom, int readTimeoutMillis) {
        this.socket = socket;
        this.objectMapper = objectMapper;
        this.authenticationService = authenticationService;
        this.chatRoom = chatRoom;
        this.readTimeoutMillis = readTimeoutMillis;
    }

    @Override
    public void run() {
        try (socket) {
            socket.setSoTimeout(readTimeoutMillis);
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter connectionWriter = new BufferedWriter(
                         new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
                writer = connectionWriter;
                String line;
                while ((line = reader.readLine()) != null) {
                    handle(line);
                }
            }
        } catch (SocketTimeoutException ignored) {
            // The client did not send a heartbeat before the read timeout.
        } catch (IOException exception) {
            LOGGER.error("Socket I/O failed for a client connection", exception);
        } finally {
            chatRoom.leave(this);
            if (authenticatedLogin != null) {
                ACTION_LOGGER.info("User disconnected: {}", authenticatedLogin);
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
            } else if (request.type() == MessageType.LIST_USERS) {
                response = listUsers();
            } else if (request.type() == MessageType.KICK) {
                response = kickUser(request);
            } else if (request.type() == MessageType.UPDATE_ACCOUNT) {
                response = updateAccount(request);
            } else if (request.type() == MessageType.CHANGE_PASSWORD) {
                response = changePassword(request);
            } else if (request.type() == MessageType.LOGOUT) {
                response = logout();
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
            if (response.type() == MessageType.LOGOUT_RESULT) {
                closeConnection();
            }
        }
    }

    private ServerResponse authenticate(ClientRequest request) throws StorageException {
        if (authenticatedLogin != null) {
            return ServerResponse.error(ErrorCode.ALREADY_AUTHENTICATED, "This connection is already authenticated");
        }
        AuthenticationResult result;
        try {
            result = request.type() == MessageType.REGISTER
                    ? authenticationService.register(request.username(), request.password(), request.nickname(),
                    request.avatar())
                    : authenticationService.login(request.username(), request.password());
        } catch (AuthenticationException exception) {
            ACTION_LOGGER.info("Authentication attempt failed");
            return new ServerResponse(MessageType.AUTH_RESULT, false, null, exception.getMessage(), null,
                    exception.errorCode(), null);
        }

        var userCount = chatRoom.joinIfAbsent(this, result.login(), result.nickname(), result.avatar());
        if (userCount.isEmpty()) {
            ACTION_LOGGER.info("Rejected duplicate session for {}", result.login());
            return ServerResponse.error(ErrorCode.SESSION_ALREADY_ACTIVE,
                    "This account is already connected");
        }

        authenticatedLogin = result.login();
        displayNickname = result.nickname();
        if (request.type() == MessageType.REGISTER) {
            ACTION_LOGGER.info("User registered: {} as {}", authenticatedLogin, displayNickname);
        } else {
            ACTION_LOGGER.info("User authenticated: {} as {}", authenticatedLogin, displayNickname);
        }
        return new ServerResponse(MessageType.AUTH_RESULT, true, displayNickname,
                result.message(), userCount.getAsInt(), null, result.avatar(), isAdministrator());
    }

    private ServerResponse sendChatMessage(ClientRequest request) {
        if (authenticatedLogin == null) {
            return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "Sign in before sending chat messages");
        }
        if (request.content() == null || request.content().isBlank() || request.content().length() > 2000) {
            return ServerResponse.error(ErrorCode.INVALID_REQUEST, "Message must contain between 1 and 2000 characters");
        }

        chatRoom.broadcastMessage(this, request.content().strip());
        ACTION_LOGGER.info("Chat message sent by {}", displayNickname);
        return null;
    }

    private ServerResponse listUsers() {
        if (authenticatedLogin == null) {
            return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "Sign in before viewing connected users");
        }
        if (!isAdministrator()) {
            return ServerResponse.error(ErrorCode.NOT_AUTHORIZED, "Only the administrator can view connected users");
        }
        return ServerResponse.userList(String.join("\u001e", chatRoom.nicknames()));
    }

    private ServerResponse kickUser(ClientRequest request) {
        if (authenticatedLogin == null) {
            return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "Sign in before disconnecting users");
        }
        if (!isAdministrator()) {
            return ServerResponse.error(ErrorCode.NOT_AUTHORIZED, "Only the administrator can disconnect users");
        }
        String nickname = request.content() == null ? "" : request.content().strip();
        if (nickname.isEmpty()) {
            return ServerResponse.error(ErrorCode.INVALID_REQUEST, "A nickname is required");
        }
        if (nickname.equalsIgnoreCase(displayNickname)) {
            return ServerResponse.error(ErrorCode.INVALID_REQUEST, "You cannot disconnect yourself");
        }
        if (!chatRoom.disconnectByNickname(nickname)) {
            return ServerResponse.error(ErrorCode.INVALID_REQUEST, "That user is not connected");
        }
        ACTION_LOGGER.info("Administrator disconnected {}", nickname);
        return null;
    }

    private ServerResponse updateAccount(ClientRequest request) throws StorageException {
        if (authenticatedLogin == null) {
            return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "Sign in before updating your account");
        }
        try {
            AuthenticationResult result = authenticationService.updateProfile(authenticatedLogin,
                    request.nickname(), request.avatar());
            if (!chatRoom.updateParticipantProfile(this, result.nickname(), result.avatar())) {
                return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "Your chat session is no longer active");
            }
            displayNickname = result.nickname();
            ACTION_LOGGER.info("User profile updated: {} as {}", authenticatedLogin, displayNickname);
            return null;
        } catch (AuthenticationException exception) {
            return ServerResponse.error(exception.errorCode(), exception.getMessage());
        }
    }

    private ServerResponse changePassword(ClientRequest request) throws StorageException {
        if (authenticatedLogin == null) {
            return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "Sign in before changing your password");
        }
        try {
            authenticationService.changePassword(authenticatedLogin, request.password(), request.content());
            ACTION_LOGGER.info("Password changed for {}", authenticatedLogin);
            return ServerResponse.passwordChanged();
        } catch (AuthenticationException exception) {
            return ServerResponse.error(exception.errorCode(), exception.getMessage());
        }
    }

    private ServerResponse logout() {
        if (authenticatedLogin == null) {
            return ServerResponse.error(ErrorCode.NOT_AUTHENTICATED, "You are not signed in");
        }
        String login = authenticatedLogin;
        chatRoom.leave(this);
        ACTION_LOGGER.info("User signed out: {}", login);
        authenticatedLogin = null;
        displayNickname = null;
        return ServerResponse.logoutResult();
    }

    private boolean isAdministrator() {
        return AuthenticationService.ADMINISTRATOR_LOGIN.equalsIgnoreCase(authenticatedLogin);
    }
}