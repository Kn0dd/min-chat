package org.example.min.client.ui;

import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;

import java.io.File;
import java.util.Optional;

final class AvatarCropDialog {
    private static final double MAX_PREVIEW_WIDTH = 480;
    private static final double MAX_PREVIEW_HEIGHT = 360;

    private AvatarCropDialog() {
    }

    static Optional<String> show(File file, Window owner) {
        Image image = new Image(file.toURI().toString(), MAX_PREVIEW_WIDTH, MAX_PREVIEW_HEIGHT,
                true, true, false);
        if (image.isError() || image.getPixelReader() == null) {
            throw new IllegalArgumentException("The selected file is not a supported image");
        }

        int imageWidth = (int) image.getWidth();
        int imageHeight = (int) image.getHeight();
        ImageView imageView = new ImageView(image);
        imageView.setFitWidth(imageWidth);
        imageView.setFitHeight(imageHeight);
        imageView.setMouseTransparent(true);

        Pane preview = new Pane(imageView);
        preview.setMinSize(imageWidth, imageHeight);
        preview.setPrefSize(imageWidth, imageHeight);
        preview.setMaxSize(imageWidth, imageHeight);

        Rectangle cropArea = new Rectangle();
        cropArea.setFill(Color.color(0, 0, 0, 0.24));
        cropArea.setStroke(Color.WHITE);
        cropArea.setStrokeWidth(2);
        cropArea.setCursor(Cursor.MOVE);
        preview.getChildren().add(cropArea);

        Slider cropSizeSlider = new Slider(0.25, 1.0, 0.8);
        cropSizeSlider.setShowTickMarks(true);
        cropSizeSlider.setShowTickLabels(true);
        cropSizeSlider.setMajorTickUnit(0.25);
        cropSizeSlider.setBlockIncrement(0.05);

        double smallestSide = Math.min(imageWidth, imageHeight);
        double initialSize = smallestSide * cropSizeSlider.getValue();
        cropArea.setWidth(initialSize);
        cropArea.setHeight(initialSize);
        cropArea.setX((imageWidth - initialSize) / 2);
        cropArea.setY((imageHeight - initialSize) / 2);
        cropSizeSlider.valueProperty().addListener((observable, oldValue, newValue) -> {
            double size = smallestSide * newValue.doubleValue();
            double centerX = cropArea.getX() + cropArea.getWidth() / 2;
            double centerY = cropArea.getY() + cropArea.getHeight() / 2;
            cropArea.setWidth(size);
            cropArea.setHeight(size);
            cropArea.setX(clamp(centerX - size / 2, 0, imageWidth - size));
            cropArea.setY(clamp(centerY - size / 2, 0, imageHeight - size));
        });

        double[] dragStart = new double[4];
        cropArea.setOnMousePressed(event -> {
            Point2D point = preview.sceneToLocal(event.getSceneX(), event.getSceneY());
            dragStart[0] = point.getX();
            dragStart[1] = point.getY();
            dragStart[2] = cropArea.getX();
            dragStart[3] = cropArea.getY();
            event.consume();
        });
        cropArea.setOnMouseDragged(event -> {
            Point2D point = preview.sceneToLocal(event.getSceneX(), event.getSceneY());
            cropArea.setX(clamp(dragStart[2] + point.getX() - dragStart[0],
                    0, imageWidth - cropArea.getWidth()));
            cropArea.setY(clamp(dragStart[3] + point.getY() - dragStart[1],
                    0, imageHeight - cropArea.getHeight()));
            event.consume();
        });

        VBox content = new VBox(10, new Label("Drag the square to choose an area; use the slider to resize it."),
                preview, cropSizeSlider);
        content.setPadding(new Insets(12));
        cropSizeSlider.setPrefWidth(imageWidth);

        ButtonType useCrop = new ButtonType("Use crop", ButtonBar.ButtonData.OK_DONE);
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Crop avatar");
        dialog.initOwner(owner);
        dialog.setResizable(false);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(useCrop, ButtonType.CANCEL);
        Node useButton = dialog.getDialogPane().lookupButton(useCrop);
        useButton.setStyle("-fx-cursor: hand;");
        dialog.setResultConverter(button -> {
            if (button != useCrop) {
                return null;
            }
            PixelReader pixelReader = image.getPixelReader();
            int[] pixels = new int[imageWidth * imageHeight];
            pixelReader.getPixels(0, 0, imageWidth, imageHeight,
                    PixelFormat.getIntArgbInstance(), pixels, 0, imageWidth);
            return AvatarImageCropper.encode(pixels, imageWidth, imageHeight,
                    cropArea.getX(), cropArea.getY(), cropArea.getWidth());
        });
        return dialog.showAndWait();
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(value, maximum));
    }
}