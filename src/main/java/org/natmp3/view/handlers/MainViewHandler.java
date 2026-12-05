package org.natmp3.view.handlers;

import org.natmp3.view.components.InputArea;
import org.natmp3.view.orchestrators.ViewComponent;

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
            String youtubeUrl = inputArea.getYoutubeUrlField().getText();
            String audioFormat = inputArea.getSelectedFormat();
            String quality = inputArea.getSelectedQuality();

            viewComponent.getConversionHandler().handleConvert(
                youtubeUrl, audioFormat, quality, primaryStage
            );
        });
    }
}