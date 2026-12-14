package org.example.min.client.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.stage.Stage;
import org.example.min.client.net.TcpChatClient;
import org.example.min.common.protocol.ServerResponse;

import java.io.IOException;

public final class ChatClientApplication extends Application {
    private LoginController loginController;
    private ChatController chatController;
    private TcpChatClient client;
    private Stage stage;
    private Parent loginRoot;
    private Parent chatRoot;
    private WindowFrame windowFrame;
    private String host;
    private int port;

    @Override
    public void start(Stage stage) throws IOException {
        this.stage = stage;
        host = System.getenv().getOrDefault("CLIENT_SERVER_HOST", "177.202.91.9");
        port = Integer.parseInt(System.getenv().getOrDefault("CLIENT_SERVER_PORT", "60000"));
        client = new TcpChatClient(host, port);
        FXMLLoader loader = new FXMLLoader(ChatClientApplication.class.getResource("login-view.fxml"));
        loginRoot = loader.load();
        loginController = loader.getController();
        loginController.setClient(client);
        loginController.setHostStage(stage);
        loginController.setAuthenticatedHandler(this::showChat);

        FXMLLoader chatLoader = new FXMLLoader(ChatClientApplication.class.getResource("chat-view.fxml"));
        chatRoot = chatLoader.load();
        chatController = chatLoader.getController();
        chatController.setLogoutHandler(this::showLogin);
        chatController.setNicknameChangedHandler(nickname -> stage.setTitle("MIN Chat - " + nickname));

        windowFrame = new WindowFrame(stage);
        stage.setTitle("MIN Chat - Sign in");
        stage.setScene(windowFrame.createScene(loginRoot, 420, 300));
        stage.show();
    }

    private void showChat(ServerResponse authenticationResponse) {
        chatController.start(client, authenticationResponse);
        stage.setTitle("MIN Chat - " + authenticationResponse.username());
        windowFrame.showContent(chatRoot, 640, 480);
    }

    private void showLogin() {
        if (client != null) {
            client.close();
        }
        client = new TcpChatClient(host, port);
        loginController.setClient(client);
        stage.setTitle("MIN Chat - Sign in");
        windowFrame.showContent(loginRoot, 420, 300);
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