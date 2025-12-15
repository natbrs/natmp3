package com.example.view.build;

import com.example.view.components.InputArea;
import com.example.view.orchestrators.ViewComponent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

/*
 * LayoutBuilder class to build the main layout of the application.
 */
public class LayoutBuilder {
    private final InputArea inputArea;
    private final ViewComponent viewComponent;
    private final MenuBarBuilder menuBarBuilder;
    
    /**
     * Constructor for LayoutBuilder.
     * 
     * @param inputArea - The input area component.
     * @param viewComponent - The main view component orchestrator.
     * @param menuBarBuilder - The menu bar builder.
     */
    public LayoutBuilder(InputArea inputArea, ViewComponent viewComponent, MenuBarBuilder menuBarBuilder) {
        this.inputArea = inputArea;
        this.viewComponent = viewComponent;
        this.menuBarBuilder = menuBarBuilder;
    }
    
    /**
     * Builds and returns the main layout BorderPane.
     * 
     * @param handlePasteUrlFromClipboard - Action to handle pasting URL from clipboard.
     * @return BorderPane - The constructed main layout.
     */
    public BorderPane buildMainLayout(Runnable handlePasteUrlFromClipboard) {
        BorderPane root = new BorderPane();
        VBox topBox = inputArea.buildInputArea(handlePasteUrlFromClipboard);
        
        root.setTop(menuBarBuilder.build());
        root.setCenter(new VBox(0, topBox, 
            viewComponent.getFilterBar().getFilterBar(), 
            viewComponent.getHistoryListView()));
        root.setBottom(viewComponent.getFooterBar().getFooter());
        
        return root;
    }
}