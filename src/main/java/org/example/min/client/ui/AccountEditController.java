package org.example.min.client.ui;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.example.min.common.protocol.AvatarData;
import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.MessageType;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.Base64;
import java.util.function.Consumer;

public final class AccountEditController {
    private Stage stage;
    private Consumer<ClientRequest> saveHandler;
    private String avatar;
    private boolean requestInProgress;

    @FXML
    private TextField nicknameField;

    @FXML
    private ImageView avatarPreview;

    @FXML
    private Label statusLabel;

    @FXML
    private void initialize() {
        avatarPreview.setClip(new Circle(48, 48, 48));
    }

    void setStage(Stage stage) {
        this.stage = stage;
    }

    void setProfile(String nickname, String currentAvatar) {
        nicknameField.setText(nickname);
        try {
            avatar = AvatarData.normalize(currentAvatar);
            if (avatar == null) {
                try (var input = AccountEditController.class.getResourceAsStream("Logo.jpg")) {
                    if (input != null) {
                        byte[] imageBytes = input.readAllBytes();
                        avatar = AvatarData.normalize(Base64.getEncoder().encodeToString(imageBytes));
                    }
                }
            }
            showAvatar(avatar);
        } catch (IOException | IllegalArgumentException exception) {
            statusLabel.setText("Could not load the current avatar");
        }
    }

    void setSaveHandler(Consumer<ClientRequest> saveHandler) {
        this.saveHandler = saveHandler;
    }

    void showError(String message) {
        requestInProgress = false;
        statusLabel.setText(message == null ? "Could not update the account" : message);
    }

    void saveSucceeded() {
        requestInProgress = false;
        if (stage != null) {
            stage.close();
        }
    }

    boolean isRequestInProgress() {
        return requestInProgress;
    }

    @FXML
    private void onChooseAvatar() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Choose an avatar");
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Image files", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("All files", "*.*"));
        File file = fileChooser.showOpenDialog(stage);
        if (file == null) {
            return;
        }
        try {
            AvatarCropDialog.show(file, stage).ifPresent(selectedAvatar -> {
                avatar = selectedAvatar;
                showAvatar(avatar);
                statusLabel.setText("");
            });
        } catch (IllegalArgumentException exception) {
            statusLabel.setText("Choose a supported image file");
        }
    }

    @FXML
    private void onSave() {
        if (requestInProgress) {
            return;
        }
        String nickname = nicknameField.getText();
        if (nickname == null || nickname.isBlank()) {
            statusLabel.setText("Enter a nickname");
            return;
        }
        if (saveHandler == null) {
            statusLabel.setText("Could not reach the chat server");
            return;
        }
        requestInProgress = true;
        statusLabel.setText("Saving account...");
        saveHandler.accept(new ClientRequest(MessageType.UPDATE_ACCOUNT, null, null, null,
                nickname.strip(), avatar));
    }

    @FXML
    private void onCancel() {
        if (stage != null) {
            stage.close();
        }
    }

    private void showAvatar(String encodedAvatar) {
        if (encodedAvatar == null) {
            avatarPreview.setImage(null);
            return;
        }
        byte[] imageBytes = Base64.getDecoder().decode(encodedAvatar);
        Image image = new Image(new ByteArrayInputStream(imageBytes), 96, 96, true, true);
        if (image.isError()) {
            throw new IllegalArgumentException("Invalid avatar image");
        }
        avatarPreview.setImage(image);
    }
}