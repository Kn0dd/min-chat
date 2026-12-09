package org.example.min.client.ui;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.example.min.client.net.TcpChatClient;
import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.protocol.ServerResponse;
import org.example.min.server.auth.AuthenticationService;

import java.io.Closeable;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ChatController implements Closeable {
    private final ExecutorService sendExecutor = Executors.newSingleThreadExecutor();
    private TcpChatClient client;
    private String ownNickname = "";
    private boolean administrator;
    private Stage participantsWindow;
    private ListView<String> participantsList;
    private Label participantsStatusLabel;
    private boolean disconnectedByAdministrator;

    @FXML
    private ListView<String> messagesList;

    @FXML
    private TextField messageField;

    @FXML
    private Label participantCountLabel;

    @FXML
    private Label statusLabel;

    void start(TcpChatClient client, ServerResponse authenticationResponse) {
        this.client = client;
        ownNickname = authenticationResponse.username() == null ? "" : authenticationResponse.username();
        administrator = AuthenticationService.ADMINISTRATOR_NICKNAME.equalsIgnoreCase(ownNickname);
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

    @FXML
    private void onSendMessage() {
        String content = messageField.getText();
        if (content == null || content.isBlank()) {
            return;
        }

        messageField.clear();
        sendExecutor.submit(() -> {
            try {
                client.send(new ClientRequest(MessageType.CHAT_SEND, null, null, content.strip(), null));
            } catch (IOException exception) {
                Platform.runLater(() -> statusLabel.setText("Could not send the message"));
            }
        });
    }

    private void handleServerResponse(ServerResponse response) {
        Platform.runLater(() -> {
            if (response.type() == MessageType.CHAT_MESSAGE) {
                messagesList.getItems().add(response.username() + ": " + response.content());
            } else if (response.type() == MessageType.USER_COUNT) {
                participantCountLabel.setText("Connected users: " + response.userCount());
                if (participantsWindow != null && participantsWindow.isShowing()) {
                    requestParticipantList();
                }
            } else if (response.type() == MessageType.USER_LIST) {
                showParticipantNicknames(splitNicknames(response.content()));
            } else if (response.type() == MessageType.ERROR) {
                if (response.content() != null && response.content().contains("disconnected by the administrator")) {
                    disconnectedByAdministrator = true;
                }
                if (disconnectedByAdministrator && "Connection to server was closed".equals(response.content())) {
                    return;
                }
                statusLabel.setText(response.content());
                if (participantsStatusLabel != null && !disconnectedByAdministrator) {
                    participantsStatusLabel.setText(response.content());
                }
            }
        });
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
        root.getStyleClass().addAll("window-root", "screen");

        Stage stage = new Stage();
        stage.setTitle("Connected users");
        Scene scene = new Scene(root, 380, 420);
        scene.getStylesheets().add(ChatClientApplication.class.getResource("app.css").toExternalForm());
        stage.setScene(scene);
        if (participantCountLabel.getScene() != null) {
            stage.initOwner(participantCountLabel.getScene().getWindow());
        }
        return stage;
    }

    private void requestParticipantList() {
        sendExecutor.submit(() -> send(new ClientRequest(MessageType.LIST_USERS, null, null, null, null)));
    }

    private void requestKick(String nickname) {
        sendExecutor.submit(() -> send(new ClientRequest(MessageType.KICK, null, null, nickname, null)));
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

    @Override
    public void close() {
        sendExecutor.shutdownNow();
        if (participantsWindow != null) {
            participantsWindow.close();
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