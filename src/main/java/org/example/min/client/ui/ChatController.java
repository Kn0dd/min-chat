package org.example.min.client.ui;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.example.min.client.net.TcpChatClient;
import org.example.min.common.protocol.AvatarData;
import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.protocol.ServerResponse;
import org.example.min.server.auth.AuthenticationService;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class ChatController implements Closeable {
    private final ExecutorService sendExecutor = Executors.newSingleThreadExecutor();
    private final Map<String, String> avatarsByNickname = new HashMap<>();
    private final Map<String, Image> avatarImages = new HashMap<>();
    private TcpChatClient client;
    private String ownNickname = "";
    private String ownAvatar;
    private boolean administrator;
    private Stage participantsWindow;
    private ListView<String> participantsList;
    private Label participantsStatusLabel;
    private boolean disconnectedByAdministrator;
    private Stage accountEditWindow;
    private AccountEditController accountEditController;
    private Stage passwordChangeWindow;
    private PasswordChangeController passwordChangeController;
    private Runnable logoutHandler;
    private Consumer<String> nicknameChangedHandler;
    private boolean logoutPending;

    @FXML
    private HBox chatHeader;

    @FXML
    private Button currentUserButton;

    @FXML
    private ImageView currentUserAvatarView;

    @FXML
    private Label currentUserNicknameLabel;

    @FXML
    private ListView<ChatMessage> messagesList;

    @FXML
    private TextField messageField;

    @FXML
    private Label participantCountLabel;

    @FXML
    private Label statusLabel;

    @FXML
    private void initialize() {
        currentUserAvatarView.setClip(new Circle(14, 14, 14));
        participantCountLabel.setMinWidth(0);
        participantCountLabel.prefWidthProperty().bind(chatHeader.widthProperty().multiply(0.25));
    }

    void start(TcpChatClient client, ServerResponse authenticationResponse) {
        this.client = client;
        ownNickname = authenticationResponse.username() == null ? "" : authenticationResponse.username();
        ownAvatar = authenticationResponse.avatar();
        avatarsByNickname.clear();
        avatarImages.clear();
        messagesList.getItems().clear();
        if (ownAvatar != null) {
            avatarsByNickname.put(ownNickname, ownAvatar);
        }
        setCurrentUserProfile(ownNickname, ownAvatar);
        disconnectedByAdministrator = false;
        logoutPending = false;
        participantCountLabel.getStyleClass().remove("participant-count-link");
        participantCountLabel.setOnMouseClicked(null);
        messagesList.setCellFactory(view -> new ChatMessageCell());
        administrator = authenticationResponse.administrator()
                || AuthenticationService.ADMINISTRATOR_NICKNAME.equalsIgnoreCase(ownNickname);
        participantCountLabel.setText("Connected users: " + authenticationResponse.userCount());
        if (administrator) {
            participantCountLabel.getStyleClass().add("participant-count-link");
            participantCountLabel.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY) {
                    showParticipantsWindow();
                }
            });
        }
        client.setResponseHandler(this::handleServerResponse);
    }

    void setLogoutHandler(Runnable logoutHandler) {
        this.logoutHandler = logoutHandler;
    }

    void setNicknameChangedHandler(Consumer<String> nicknameChangedHandler) {
        this.nicknameChangedHandler = nicknameChangedHandler;
    }

    @FXML
    private void onSendMessage() {
        String content = messageField.getText();
        if (content == null || content.isBlank()) {
            return;
        }

        messageField.clear();
        sendExecutor.submit(() -> {
            try {
                client.send(new ClientRequest(MessageType.CHAT_SEND, null, null, content.strip(), null, null));
            } catch (IOException exception) {
                Platform.runLater(() -> statusLabel.setText("Could not send the message"));
            }
        });
    }

    private void handleServerResponse(ServerResponse response) {
        Platform.runLater(() -> {
            if (response.type() == MessageType.CHAT_MESSAGE) {
                if (response.username() != null && response.avatar() != null) {
                    avatarsByNickname.put(response.username(), response.avatar());
                }
                messagesList.getItems().add(new ChatMessage(response.username(), response.content()));
            } else if (response.type() == MessageType.USER_COUNT) {
                participantCountLabel.setText("Connected users: " + response.userCount());
                if (participantsWindow != null && participantsWindow.isShowing()) {
                    requestParticipantList();
                }
            } else if (response.type() == MessageType.USER_LIST) {
                showParticipantNicknames(splitNicknames(response.content()));
            } else if (response.type() == MessageType.ACCOUNT_UPDATED) {
                handleAccountUpdated(response);
            } else if (response.type() == MessageType.PASSWORD_CHANGED) {
                if (passwordChangeController != null) {
                    passwordChangeController.changeSucceeded();
                }
                statusLabel.setText("Password changed successfully");
            } else if (response.type() == MessageType.LOGOUT_RESULT) {
                completeLogout();
            } else if (response.type() == MessageType.ERROR) {
                if (response.content() != null && response.content().contains("disconnected by the administrator")) {
                    disconnectedByAdministrator = true;
                }
                if (disconnectedByAdministrator && "Connection to server was closed".equals(response.content())) {
                    return;
                }
                if (logoutPending) {
                    completeLogout();
                    return;
                }
                statusLabel.setText(response.content());
                if (accountEditController != null && accountEditController.isRequestInProgress()) {
                    accountEditController.showError(response.content());
                }
                if (passwordChangeController != null) {
                    passwordChangeController.showError(response.content());
                }
                if (participantsStatusLabel != null && !disconnectedByAdministrator) {
                    participantsStatusLabel.setText(response.content());
                }
            }
        });
    }

    @FXML
    private void onCurrentUserClicked() {
        MenuItem editAccount = new MenuItem("Изменить аккаунт");
        editAccount.setOnAction(event -> showAccountEditWindow());
        MenuItem changePassword = new MenuItem("Изменить пароль");
        changePassword.setOnAction(event -> showPasswordChangeWindow());
        MenuItem signOut = new MenuItem("Выйти из аккаунта");
        signOut.setOnAction(event -> requestLogout());

        ContextMenu menu = new ContextMenu(editAccount, changePassword, signOut);
        menu.show(currentUserButton, Side.BOTTOM, 0, 0);
    }

    private void showAccountEditWindow() {
        if (accountEditWindow != null && accountEditWindow.isShowing()) {
            accountEditWindow.toFront();
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(ChatClientApplication.class.getResource("account-edit-view.fxml"));
            Parent root = loader.load();
            accountEditController = loader.getController();
            Stage stage = new Stage();
            accountEditWindow = stage;
            WindowFrame windowFrame = new WindowFrame(stage);
            stage.initOwner(currentUserButton.getScene().getWindow());
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setTitle("MIN Chat - Изменить аккаунт");
            stage.setScene(windowFrame.createScene(root, 420, 390));
            accountEditController.setStage(stage);
            accountEditController.setProfile(ownNickname, ownAvatar);
            accountEditController.setSaveHandler(this::requestAccountUpdate);
            stage.setOnHidden(event -> {
                if (accountEditWindow == stage) {
                    accountEditWindow = null;
                    accountEditController = null;
                }
            });
            stage.show();
        } catch (IOException exception) {
            statusLabel.setText("Could not open the account editor");
        }
    }

    private void showPasswordChangeWindow() {
        if (passwordChangeWindow != null && passwordChangeWindow.isShowing()) {
            passwordChangeWindow.toFront();
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(ChatClientApplication.class.getResource("password-change-view.fxml"));
            Parent root = loader.load();
            passwordChangeController = loader.getController();
            Stage stage = new Stage();
            passwordChangeWindow = stage;
            WindowFrame windowFrame = new WindowFrame(stage);
            stage.initOwner(currentUserButton.getScene().getWindow());
            stage.initModality(Modality.WINDOW_MODAL);
            stage.setTitle("MIN Chat - Изменить пароль");
            stage.setScene(windowFrame.createScene(root, 400, 340));
            passwordChangeController.setStage(stage);
            passwordChangeController.setChangeHandler(this::requestPasswordChange);
            stage.setOnHidden(event -> {
                if (passwordChangeWindow == stage) {
                    passwordChangeWindow = null;
                    passwordChangeController = null;
                }
            });
            stage.show();
        } catch (IOException exception) {
            statusLabel.setText("Could not open the password window");
        }
    }

    private void requestAccountUpdate(ClientRequest request) {
        sendExecutor.submit(() -> {
            try {
                client.send(request);
            } catch (IOException exception) {
                Platform.runLater(() -> {
                    if (accountEditController != null) {
                        accountEditController.showError("Could not reach the chat server");
                    }
                });
            }
        });
    }

    private void requestPasswordChange(ClientRequest request) {
        sendExecutor.submit(() -> {
            try {
                client.send(request);
            } catch (IOException exception) {
                Platform.runLater(() -> {
                    if (passwordChangeController != null) {
                        passwordChangeController.showError("Could not reach the chat server");
                    }
                });
            }
        });
    }

    private void requestLogout() {
        if (logoutPending) {
            return;
        }
        logoutPending = true;
        statusLabel.setText("Signing out...");
        sendExecutor.submit(() -> {
            try {
                client.send(new ClientRequest(MessageType.LOGOUT, null, null, null, null, null));
            } catch (IOException exception) {
                Platform.runLater(this::completeLogout);
            }
        });
    }

    private void handleAccountUpdated(ServerResponse response) {
        String previousNickname = response.content();
        boolean ownProfileUpdated = previousNickname != null && previousNickname.equalsIgnoreCase(ownNickname);
        if (previousNickname != null) {
            avatarsByNickname.remove(previousNickname);
        }
        if (response.username() != null && response.avatar() != null) {
            avatarsByNickname.put(response.username(), response.avatar());
        }
        if (ownProfileUpdated) {
            ownNickname = response.username();
            ownAvatar = response.avatar();
            setCurrentUserProfile(ownNickname, ownAvatar);
            if (nicknameChangedHandler != null) {
                nicknameChangedHandler.accept(ownNickname);
            }
            if (accountEditController != null) {
                accountEditController.saveSucceeded();
            }
            statusLabel.setText("Account updated");
        }
        messagesList.refresh();
        if (administrator && participantsWindow != null && participantsWindow.isShowing()) {
            requestParticipantList();
        }
    }

    private void setCurrentUserProfile(String nickname, String encodedAvatar) {
        currentUserNicknameLabel.setText(nickname == null ? "" : nickname);
        Image image = getAvatarImage(encodedAvatar);
        if (image == null) {
            image = getDefaultAvatarImage();
        }
        currentUserAvatarView.setImage(image);
        currentUserAvatarView.setVisible(image != null);
        currentUserAvatarView.setManaged(image != null);
    }

    private Image getDefaultAvatarImage() {
        try (var input = ChatController.class.getResourceAsStream("Logo.jpg")) {
            if (input == null) {
                return null;
            }
            String encodedAvatar = AvatarData.normalize(Base64.getEncoder().encodeToString(input.readAllBytes()));
            return getAvatarImage(encodedAvatar);
        } catch (IOException | IllegalArgumentException exception) {
            return null;
        }
    }

    private void completeLogout() {
        logoutPending = false;
        if (participantsWindow != null) {
            participantsWindow.close();
            participantsWindow = null;
            participantsList = null;
            participantsStatusLabel = null;
        }
        if (accountEditWindow != null) {
            accountEditWindow.close();
            accountEditWindow = null;
            accountEditController = null;
        }
        if (passwordChangeWindow != null) {
            passwordChangeWindow.close();
            passwordChangeWindow = null;
            passwordChangeController = null;
        }
        if (logoutHandler != null) {
            logoutHandler.run();
        }
    }

    private void showParticipantsWindow() {
        if (participantsWindow == null) {
            participantsWindow = createParticipantsWindow();
        }
        participantsWindow.show();
        participantsWindow.toFront();
        requestParticipantList();
    }

    private Stage createParticipantsWindow() {
        participantsList = new ListView<>();
        participantsList.setCellFactory(view -> new ParticipantCell());
        VBox.setVgrow(participantsList, Priority.ALWAYS);

        participantsStatusLabel = new Label();
        participantsStatusLabel.setWrapText(true);

        VBox root = new VBox(12, participantsList, participantsStatusLabel);
        root.setPadding(new Insets(16));
        root.getStyleClass().add("screen");

        Stage stage = new Stage();
        WindowFrame windowFrame = new WindowFrame(stage);
        stage.setTitle("Connected users");
        stage.setScene(windowFrame.createScene(root, 380, 420));
        if (participantCountLabel.getScene() != null) {
            stage.initOwner(participantCountLabel.getScene().getWindow());
        }
        return stage;
    }

    private void requestParticipantList() {
        sendExecutor.submit(() -> send(new ClientRequest(MessageType.LIST_USERS, null, null, null, null, null)));
    }

    private void requestKick(String nickname) {
        sendExecutor.submit(() -> send(new ClientRequest(MessageType.KICK, null, null, nickname, null, null)));
    }

    private void send(ClientRequest request) {
        try {
            client.send(request);
        } catch (IOException exception) {
            Platform.runLater(() -> statusLabel.setText("Could not reach the chat server"));
        }
    }

    private void showParticipantNicknames(List<String> nicknames) {
        if (participantsList == null) {
            return;
        }
        participantsList.getItems().setAll(nicknames);
        if (participantsStatusLabel != null) {
            participantsStatusLabel.setText(nicknames.isEmpty() ? "Nobody is connected" : "");
        }
    }

    private static List<String> splitNicknames(String content) {
        if (content == null || content.isEmpty()) {
            return List.of();
        }
        return List.of(content.split("\u001e", -1));
    }

    private Image getAvatarImage(String encodedAvatar) {
        if (encodedAvatar == null) {
            return null;
        }
        return avatarImages.computeIfAbsent(encodedAvatar, encoded -> {
            try {
                String normalizedAvatar = AvatarData.normalize(encoded);
                if (normalizedAvatar == null) {
                    return null;
                }
                byte[] imageBytes = Base64.getDecoder().decode(normalizedAvatar);
                Image image = new Image(new ByteArrayInputStream(imageBytes), 36, 36, true, true);
                return image.isError() ? null : image;
            } catch (IllegalArgumentException exception) {
                return null;
            }
        });
    }

    private record ChatMessage(String nickname, String content) {
    }

    private final class ChatMessageCell extends ListCell<ChatMessage> {
        private final ImageView avatarView = new ImageView();
        private final Label avatarPlaceholder = new Label();
        private final StackPane avatarPane = new StackPane(avatarView, avatarPlaceholder);
        private final Label nicknameLabel = new Label();
        private final Label contentLabel = new Label();
        private final VBox messageText = new VBox(2, nicknameLabel, contentLabel);
        private final HBox row = new HBox(10, avatarPane, messageText);
        private ChatMessageCell() {
            avatarView.setFitWidth(36);
            avatarView.setFitHeight(36);
            avatarView.setPreserveRatio(true);
            avatarView.setClip(new Circle(18, 18, 18));
            avatarPlaceholder.getStyleClass().add("avatar-placeholder");
            avatarPlaceholder.setMinSize(36, 36);
            avatarPlaceholder.setPrefSize(36, 36);
            avatarPlaceholder.setMaxSize(36, 36);
            nicknameLabel.getStyleClass().add("chat-message-nickname");
            contentLabel.getStyleClass().add("chat-message-content");
            contentLabel.setWrapText(true);
            messageText.setFillWidth(true);
            HBox.setHgrow(messageText, Priority.ALWAYS);
            row.setAlignment(Pos.TOP_LEFT);
            row.setPadding(new Insets(4, 8, 4, 8));
        }

        @Override
        protected void updateItem(ChatMessage message, boolean empty) {
            super.updateItem(message, empty);
            if (empty || message == null) {
                setGraphic(null);
                return;
            }

            Image avatarImage = getAvatarImage(avatarsByNickname.get(message.nickname()));
            avatarView.setImage(avatarImage);
            avatarView.setVisible(avatarImage != null);
            avatarView.setManaged(avatarImage != null);
            avatarPlaceholder.setVisible(avatarImage == null);
            avatarPlaceholder.setManaged(avatarImage == null);
            avatarPlaceholder.setText(message.nickname() == null || message.nickname().isEmpty()
                    ? "?" : message.nickname().substring(0, 1).toUpperCase());
            nicknameLabel.setText(message.nickname() == null ? "" : message.nickname());
            contentLabel.setText(message.content() == null ? "" : message.content());
            setGraphic(row);
        }

    }

    @Override
    public void close() {
        sendExecutor.shutdownNow();
        if (participantsWindow != null) {
            participantsWindow.close();
        }
        if (accountEditWindow != null) {
            accountEditWindow.close();
        }
        if (passwordChangeWindow != null) {
            passwordChangeWindow.close();
        }
    }

    private final class ParticipantCell extends ListCell<String> {
        private final Label nicknameLabel = new Label();
        private final Button disconnectButton = new Button("Disconnect");
        private final HBox row = new HBox(8, nicknameLabel, disconnectButton);

        private ParticipantCell() {
            HBox.setHgrow(nicknameLabel, Priority.ALWAYS);
            nicknameLabel.setMaxWidth(Double.MAX_VALUE);
            row.setAlignment(Pos.CENTER_LEFT);
            disconnectButton.getStyleClass().addAll("action-button", "kick-button");
            disconnectButton.setOnAction(event -> {
                String nickname = getItem();
                if (nickname != null && !nickname.equalsIgnoreCase(ownNickname)) {
                    requestKick(nickname);
                }
            });
        }

        @Override
        protected void updateItem(String nickname, boolean empty) {
            super.updateItem(nickname, empty);
            if (empty || nickname == null) {
                setGraphic(null);
                return;
            }
            nicknameLabel.setText(nickname);
            boolean self = nickname.equalsIgnoreCase(ownNickname);
            disconnectButton.setDisable(self);
            disconnectButton.setText(self ? "You" : "Disconnect");
            setGraphic(row);
        }
    }
}