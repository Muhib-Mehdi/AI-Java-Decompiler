package com.aidecompiler.ui;
import com.aidecompiler.ai.FeedbackManager;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
public class FeedbackDialog {
    private final FeedbackManager feedbackManager;
    private final String currentBytecodeSnippet; // In a real app, pass the actual bytecode
    private final String originalOutput;
    public FeedbackDialog(FeedbackManager feedbackManager, String currentBytecodeSnippet, String originalOutput) {
        this.feedbackManager = feedbackManager;
        this.currentBytecodeSnippet = currentBytecodeSnippet;
        this.originalOutput = originalOutput;
    }
    public void show(Stage owner) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.initOwner(owner);
        dialog.setTitle("Rate & Correct Decompilation");
        VBox root = new VBox(10);
        root.setPadding(new Insets(15));
        Label ratingLabel = new Label("Rate the accuracy (1-5):");
        Slider ratingSlider = new Slider(1, 5, 3);
        ratingSlider.setShowTickLabels(true);
        ratingSlider.setShowTickMarks(true);
        ratingSlider.setMajorTickUnit(1);
        ratingSlider.setMinorTickCount(0);
        ratingSlider.setSnapToTicks(true);
        Label correctionLabel = new Label("Correct the code below:");
        TextArea correctionArea = new TextArea(originalOutput);
        correctionArea.setPrefHeight(300);
        correctionArea.setStyle("-fx-font-family: 'Consolas', 'Monospace';");
        Button saveBtn = new Button("Save & Learn");
        saveBtn.setOnAction(e -> {
            int rating = (int) ratingSlider.getValue();
            String correction = correctionArea.getText();
            feedbackManager.saveFeedback(currentBytecodeSnippet, originalOutput, correction, rating);
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Feedback Saved");
            alert.setHeaderText(null);
            alert.setContentText("Thank you! Your feedback has been saved.");
            alert.showAndWait();
            dialog.close();
        });
        root.getChildren().addAll(ratingLabel, ratingSlider, correctionLabel, correctionArea, saveBtn);
        Scene scene = new Scene(root, 600, 500);
        dialog.setScene(scene);
        dialog.show();
    }
}
