package org.example.min.client.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.example.min.client.net.TcpChatClient;
import org.example.min.common.protocol.ServerResponse;

import java.io.IOException;

public final class ChatClientApplication extends Application {
    private LoginController loginController;
    private ChatController chatController;
    private TcpChatClient client;
    private Stage stage;
    private Parent chatRoot;

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        client = new TcpChatClient("localhost", 5050);
        FXMLLoader loader = new FXMLLoader(ChatClientApplication.class.getResource("login-view.fxml"));
        Scene scene = new Scene(loader.load(), 420, 300);
        loginController = loader.getController();
        loginController.setClient(client);
        loginController.setAuthenticatedHandler(this::showChat);

        FXMLLoader chatLoader = new FXMLLoader(ChatClientApplication.class.getResource("chat-view.fxml"));
        chatRoot = chatLoader.load();
        chatController = chatLoader.getController();

        stage.setTitle("MIN Chat - Sign in");
        stage.setScene(scene);
        stage.show();
    }

    private void showChat(ServerResponse authenticationResponse) {
        chatController.start(client, authenticationResponse);
        stage.setTitle("MIN Chat - " + authenticationResponse.username());
        stage.setScene(new Scene(chatRoot, 640, 480));
    }

    @Override
    public void stop() {
        if (loginController != null) {
            loginController.close();
        }
        if (chatController != null) {
            chatController.close();
        }
        if (client != null) {
            client.close();
        }
    }
}