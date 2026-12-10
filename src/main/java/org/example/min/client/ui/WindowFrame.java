package org.example.min.client.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

final class WindowFrame {
    private final Stage stage;
    private final BorderPane root = new BorderPane();
    private final Label titleLabel = new Label();
    private double dragOffsetX;
    private double dragOffsetY;

    WindowFrame(Stage stage) {
        this.stage = stage;
        stage.initStyle(StageStyle.UNDECORATED);

        Image logo = new Image(ChatClientApplication.class.getResource("icon.png").toExternalForm());
        stage.getIcons().add(logo);
        ImageView logoView = new ImageView(logo);
        logoView.setFitWidth(20);
        logoView.setFitHeight(20);
        logoView.setPreserveRatio(true);

        titleLabel.getStyleClass().add("title-bar-label");
        titleLabel.textProperty().bind(stage.titleProperty());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox titleBar = new HBox(8, logoView, titleLabel, spacer, windowButton("—", this::minimize),
                windowButton("□", this::toggleMaximized), closeButton());
        titleBar.getStyleClass().add("title-bar");
        titleBar.setAlignment(Pos.CENTER_LEFT);
        titleBar.setPadding(new Insets(0));
        enableDragging(titleBar);

        root.getStyleClass().add("window-root");
        root.setTop(titleBar);
        root.getStylesheets().add(ChatClientApplication.class.getResource("app.css").toExternalForm());
    }

    Scene createScene(Parent content, double width, double height) {
        root.setCenter(content);
        return new Scene(root, width, height);
    }

    void showContent(Parent content, double width, double height) {
        root.setCenter(content);
        stage.setWidth(width);
        stage.setHeight(height);
    }

    private Button windowButton(String text, Runnable action) {
        Button button = new Button(text);
        button.getStyleClass().add("window-button");
        button.setFocusTraversable(false);
        button.setOnAction(event -> action.run());
        return button;
    }

    private Button closeButton() {
        Button button = windowButton("✕", stage::close);
        button.getStyleClass().add("close");
        return button;
    }

    private void enableDragging(HBox titleBar) {
        titleBar.setOnMousePressed(event -> {
            if (event.getButton() != MouseButton.PRIMARY || stage.isMaximized() || isWindowButton(event.getTarget())) {
                return;
            }
            dragOffsetX = event.getSceneX();
            dragOffsetY = event.getSceneY();
        });
        titleBar.setOnMouseDragged(event -> {
            if (event.getButton() != MouseButton.PRIMARY || stage.isMaximized()) {
                return;
            }
            stage.setX(event.getScreenX() - dragOffsetX);
            stage.setY(event.getScreenY() - dragOffsetY);
        });
        titleBar.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY
                    && event.getClickCount() == 2
                    && !isWindowButton(event.getTarget())) {
                toggleMaximized();
            }
        });
    }

    private static boolean isWindowButton(Object target) {
        if (!(target instanceof Node node)) {
            return false;
        }
        Node current = node;
        while (current != null) {
            if (current instanceof Button) {
                return true;
            }
            current = current.getParent();
        }
        return false;
    }

    private void minimize() {
        stage.setIconified(true);
    }

    private void toggleMaximized() {
        stage.setMaximized(!stage.isMaximized());
    }
}
