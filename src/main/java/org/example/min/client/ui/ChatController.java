package org.example.min.client.ui;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import org.example.min.client.net.TcpChatClient;
import org.example.min.common.protocol.ClientRequest;
import org.example.min.common.protocol.MessageType;
import org.example.min.common.protocol.ServerResponse;

import java.io.Closeable;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ChatController implements Closeable {
    private final ExecutorService sendExecutor = Executors.newSingleThreadExecutor();
    private TcpChatClient client;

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
        participantCountLabel.setText("Connected users: " + authenticationResponse.userCount());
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
            } else if (response.type() == MessageType.ERROR) {
                statusLabel.setText(response.content());
            }
        });
    }

    @Override
    public void close() {
        sendExecutor.shutdownNow();
    }
}