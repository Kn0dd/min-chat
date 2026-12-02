package org.example.min.client.ui;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import org.example.min.client.net.TcpChatClient;
import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.protocol.ServerResponse;

import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class LoginController implements Closeable {
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();
    private TcpChatClient client;

    @FXML
    private TextField usernameField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Label statusLabel;

    private Consumer<ServerResponse> authenticatedHandler;
    private boolean requestInProgress;

    void setClient(TcpChatClient client) {
        this.client = client;
        client.setResponseHandler(this::handleResponse);
    }

    public void setAuthenticatedHandler(Consumer<ServerResponse> authenticatedHandler) {
        this.authenticatedHandler = authenticatedHandler;
    }

    @FXML
    private void onLogin() {
        authenticate(MessageType.LOGIN);
    }

    @FXML
    private void onRegister() {
        authenticate(MessageType.REGISTER);
    }

    private void authenticate(MessageType type) {
        if (requestInProgress) {
            return;
        }

        String username = usernameField.getText();
        String password = passwordField.getText();
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            statusLabel.setText("Enter a username and password");
            return;
        }

        requestInProgress = true;
        statusLabel.setText("Connecting...");
        ClientRequest request = new ClientRequest(type, username, password, null);
        networkExecutor.submit(() -> sendAuthenticationRequest(request));
    }

    private void sendAuthenticationRequest(ClientRequest request) {
        try {
            client.connect();
            client.send(request);
        } catch (IOException exception) {
            Platform.runLater(() -> {
                requestInProgress = false;
                statusLabel.setText("Could not connect to the server");
            });
        }
    }

    private void handleResponse(ServerResponse response) {
        Platform.runLater(() -> {
            if (response.type() == MessageType.ERROR) {
                requestInProgress = false;
                statusLabel.setText(response.content());
                return;
            }
            if (response.type() != MessageType.AUTH_RESULT) {
                return;
            }

            requestInProgress = false;
            if (!response.success()) {
                statusLabel.setText(response.content());
                return;
            }
            passwordField.clear();
            if (authenticatedHandler != null) {
                authenticatedHandler.accept(response);
            }
        });
    }

    @Override
    public void close() {
        networkExecutor.shutdownNow();
    }
}