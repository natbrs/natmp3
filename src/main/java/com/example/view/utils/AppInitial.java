package com.example.view.utils;

import javafx.scene.text.Font;
import javafx.stage.Stage;
import java.io.File;

/*
 * Utility class for initializing the application.
 */
public class AppInitial {
    
    /*
     * Initializes application settings such as loading fonts,
     * 
     * @param primaryStage - The main application stage
     */
    public static void initialize(Stage primaryStage) {
        // Load font to support unicode characters
        Font.loadFont(AppInitial.class.getResourceAsStream("/fonts/NotoSansJP-VariableFont_wght.ttf"), 12);

        // Create the error_logs folder if it doesn't exist
        File errorLogDir = new File("error_logs");
        if (!errorLogDir.exists()) {
            errorLogDir.mkdirs();
        }

        // Set window title
        primaryStage.setTitle("NatMP3");
    }
    
    /**
     * Sets up a handler to perform actions before the application closes.
     * 
     * @param primaryStage - The main application stage
     * @param saveAction - The action to perform before closing
     */
    public static void setupCloseHandler(Stage primaryStage, Runnable saveAction) {
        primaryStage.setOnCloseRequest(event -> saveAction.run());
    }
}