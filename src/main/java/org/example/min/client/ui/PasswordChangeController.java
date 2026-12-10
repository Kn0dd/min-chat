package org.example.min.client.ui;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.stage.Stage;
import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.validation.PasswordPolicy;

import java.util.function.Consumer;

public final class PasswordChangeController {
    private Stage stage;
    private Consumer<ClientRequest> changeHandler;
    private boolean requestInProgress;

    @FXML
    private PasswordField oldPasswordField;

    @FXML
    private PasswordField newPasswordField;

    @FXML
    private Label statusLabel;

    void setStage(Stage stage) {
        this.stage = stage;
    }

    void setChangeHandler(Consumer<ClientRequest> changeHandler) {
        this.changeHandler = changeHandler;
    }

    void showError(String message) {
        requestInProgress = false;
        statusLabel.setText(message == null ? "Could not change the password" : message);
    }

    void changeSucceeded() {
        requestInProgress = false;
        oldPasswordField.clear();
        newPasswordField.clear();
        if (stage != null) {
            stage.close();
        }
    }

    @FXML
    private void onChange() {
        if (requestInProgress) {
            return;
        }
        String oldPassword = oldPasswordField.getText();
        String newPassword = newPasswordField.getText();
        if (oldPassword == null || oldPassword.isEmpty() || newPassword == null || newPassword.isEmpty()) {
            statusLabel.setText("Enter the old and new passwords");
            return;
        }
        String passwordError = PasswordPolicy.validationError(newPassword);
        if (passwordError != null) {
            statusLabel.setText(passwordError);
            return;
        }
        if (changeHandler == null) {
            statusLabel.setText("Could not reach the chat server");
            return;
        }
        requestInProgress = true;
        statusLabel.setText("Changing password...");
        changeHandler.accept(new ClientRequest(MessageType.CHANGE_PASSWORD, null, oldPassword,
                newPassword, null, null));
    }

    @FXML
    private void onCancel() {
        if (stage != null) {
            stage.close();
        }
    }
}