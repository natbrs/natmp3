package com.example.view.handlers;

import com.example.config.AppConfig;
import com.example.view.components.InputArea;
import com.example.view.orchestrators.ViewComponent;
import javafx.application.Platform;
import javafx.stage.Stage;

/*
 * Handler for the main view interactions, particularly the convert button.
 */
public class MainViewHandler {
    private final InputArea inputArea;
    private final ViewComponent viewComponent;
    
    /**
     * Constructor for MainViewHandler.
     * 
     * @param inputArea - The input area component containing user inputs.
     * @param viewComponent - The main view component orchestrator.
     */
    public MainViewHandler(InputArea inputArea, ViewComponent viewComponent) {
        this.inputArea = inputArea;
        this.viewComponent = viewComponent;
    }
    
    /**
     * Sets up the convert button action to handle YouTube URL conversion.
     * 
     * @param primaryStage - The primary stage of the application.
     */
    public void setupConvertButton(Stage primaryStage) {
        inputArea.getConvertButton().setOnAction(event -> {
            inputArea.getConvertButton().setDisable(true);

            String youtubeUrl = inputArea.getYoutubeUrlField().getText();
            String audioFormat = inputArea.getSelectedFormat();
            String quality = inputArea.getSelectedQuality();

            viewComponent.getConversionHandler().handleConvert(
                youtubeUrl, audioFormat, quality, primaryStage
            );

            scheduleButtonReEnable();
        });
    }
    
    /*
     * Schedules re-enabling of the convert button after a configured delay.
     */
    private void scheduleButtonReEnable() {
        new Thread(() -> {
            try { 
                Thread.sleep(AppConfig.CONVERT_BUTTON_DELAY_MS); 
            } catch (InterruptedException ignored) {}
            Platform.runLater(() -> inputArea.getConvertButton().setDisable(false));
        }).start();
    }
}