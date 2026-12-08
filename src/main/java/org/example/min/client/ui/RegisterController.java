package org.example.min.client.ui;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.example.min.client.net.TcpChatClient;
import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.protocol.ServerResponse;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class RegisterController {
    private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();
    private TcpChatClient client;
    private Stage stage;
    private Consumer<ServerResponse> registeredHandler;
    private Runnable closedHandler;
    private boolean requestInProgress;
    private boolean completedSuccessfully;

    @FXML
    private TextField nicknameField;

    @FXML
    private TextField loginField;

    @FXML
    private PasswordField passwordField;

    @FXML
    private Label statusLabel;

    void setClient(TcpChatClient client) {
        this.client = client;
        client.setResponseHandler(this::handleResponse);
    }

    void setStage(Stage stage) {
        this.stage = stage;
        stage.setOnHidden(event -> {
            networkExecutor.shutdownNow();
            if (!completedSuccessfully && closedHandler != null) {
                closedHandler.run();
            }
        });
    }

    void setRegisteredHandler(Consumer<ServerResponse> registeredHandler) {
        this.registeredHandler = registeredHandler;
    }

    void setClosedHandler(Runnable closedHandler) {
        this.closedHandler = closedHandler;
    }

    @FXML
    private void onCreateAccount() {
        if (requestInProgress) {
            return;
        }

        String nickname = nicknameField.getText();
        String login = loginField.getText();
        String password = passwordField.getText();
        if (isBlank(nickname) || isBlank(login) || password == null || password.isEmpty()) {
            statusLabel.setText("Enter a nickname, login and password");
            return;
        }

        requestInProgress = true;
        statusLabel.setText("Creating account...");
        ClientRequest request = new ClientRequest(MessageType.REGISTER, login, password, null, nickname);
        networkExecutor.submit(() -> sendRegistrationRequest(request));
    }

    @FXML
    private void onCancel() {
        if (stage != null) {
            stage.close();
        }
    }

    private void sendRegistrationRequest(ClientRequest request) {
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
            completedSuccessfully = true;
            if (registeredHandler != null) {
                registeredHandler.accept(response);
            }
            if (stage != null) {
                stage.close();
            }
        });
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
