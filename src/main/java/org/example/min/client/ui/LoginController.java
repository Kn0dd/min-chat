package org.example.min.client.ui;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Stage;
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
    private Stage hostStage;
    private Stage registerStage;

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
        restoreResponseHandler();
    }

    void setHostStage(Stage hostStage) {
        this.hostStage = hostStage;
    }

    public void setAuthenticatedHandler(Consumer<ServerResponse> authenticatedHandler) {
        this.authenticatedHandler = authenticatedHandler;
    }

    @FXML
    private void onLogin() {
        authenticate();
    }

    @FXML
    private void onRegister() {
        if (registerStage != null && registerStage.isShowing()) {
            registerStage.requestFocus();
            return;
        }

        try {
            FXMLLoader loader = new FXMLLoader(ChatClientApplication.class.getResource("register-view.fxml"));
            Parent registerRoot = loader.load();
            RegisterController registerController = loader.getController();

            Stage stage = new Stage();
            registerStage = stage;
            WindowFrame windowFrame = new WindowFrame(stage);
            if (hostStage != null) {
                stage.initOwner(hostStage);
                stage.initModality(Modality.WINDOW_MODAL);
            }
            stage.setTitle("MIN Chat - Register");
            stage.setScene(windowFrame.createScene(registerRoot, 420, 440));

            registerController.setStage(stage);
            registerController.setClient(client);
            registerController.setRegisteredHandler(this::onRegistered);
            registerController.setClosedHandler(this::restoreResponseHandler);
            stage.show();
        } catch (IOException exception) {
            statusLabel.setText("Could not open the registration window");
        }
    }

    private void authenticate() {
        if (requestInProgress) {
            return;
        }

        String username = usernameField.getText();
        String password = passwordField.getText();
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            statusLabel.setText("Enter a login and password");
            return;
        }

        requestInProgress = true;
        statusLabel.setText("Connecting...");
        ClientRequest request = new ClientRequest(MessageType.LOGIN, username, password, null, null, null);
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

    private void onRegistered(ServerResponse response) {
        if (authenticatedHandler != null) {
            authenticatedHandler.accept(response);
        }
    }

    private void restoreResponseHandler() {
        if (client != null) {
            client.setResponseHandler(this::handleResponse);
        }
    }

    @Override
    public void close() {
        networkExecutor.shutdownNow();
        if (registerStage != null) {
            registerStage.close();
        }
    }
}
