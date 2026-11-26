package org.natmp3.view.components;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.PreferencesService;

import java.util.ResourceBundle;

/*
 * InputArea class to create the input area for YouTube URL and format selection.
 */
public class InputArea {
    private TextField youtubeUrlField;
    private ComboBox<FormatItem> formatComboBox;
    private ComboBox<Object> qualityCombo;
    private Button convertButton;
    private Button pasteUrlButton;

    private final PreferencesService preferences = new PreferencesService();
    private boolean applyingSaved;

    /*
     * Constructor for InputArea.
     */
    public InputArea() {
        createInputComponents();
    }

    /**
     * Creates input components: URL field, format ComboBox, convert and paste
     * buttons.
     */
    private void createInputComponents() {
        youtubeUrlField = new TextField();
        youtubeUrlField.setPromptText("Paste URL here");
        youtubeUrlField.getStyleClass().add("text-field");

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        boolean isPt = "pt".equalsIgnoreCase(messages.getLocale().getLanguage());
        String audioHeader = isPt ? "Áudio" : "Audio";
        String videoHeader = isPt ? "Vídeo" : "Video";

        formatComboBox = new ComboBox<>();
        formatComboBox.getStyleClass().add("combo-box");
        formatComboBox.getItems().addAll(
                FormatItem.header(audioHeader),
                FormatItem.value("mp3"),
                FormatItem.value("wav"),
                FormatItem.value("flac"),
                FormatItem.value("aac"),
                FormatItem.header(videoHeader),
                FormatItem.value("mp4"),
                FormatItem.value("mkv"),
                FormatItem.value("avi"),
                FormatItem.value("mov"));

        formatComboBox.setCellFactory(cb -> new ListCell<>() {
            @Override
            protected void updateItem(FormatItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setDisable(false);
                    setMouseTransparent(false);
                } else if (item.isHeader()) {
                    setText(item.getLabel());
                    setStyle("-fx-font-weight: bold; -fx-opacity: 0.8;");
                    setDisable(true);
                    setMouseTransparent(true);
                } else {
                    setText(item.getLabel());
                    setStyle("");
                    setDisable(false);
                    setMouseTransparent(false);
                }
            }
        });
        formatComboBox.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(FormatItem item, boolean empty) {
                super.updateItem(item, empty);
                setText(!empty && item != null && !item.isHeader() ? item.getLabel() : "");
            }
        });

        qualityCombo = new ComboBox<>();
        qualityCombo.getStyleClass().add("quality-combo");
        qualityCombo.setFocusTraversable(false);
        qualityCombo.setPrefWidth(120);
        qualityCombo.setMaxWidth(Region.USE_PREF_SIZE);
        qualityCombo.setMinWidth(110);
        qualityCombo.setMinHeight(37);
        qualityCombo.setPrefHeight(37);

        formatComboBox.getSelectionModel().selectedItemProperty().addListener((obs, oldIt, newIt) -> {
            if (newIt == null || newIt.isHeader())
                return;
            String fmt = newIt.getValue();
            updateQualityOptions(fmt, applyingSaved ? preferences.getLastQuality() : null);
            if (!applyingSaved) {
                preferences.setLastFormat(fmt);
                Object q = qualityCombo.getValue();
                if (q != null)
                    preferences.setLastQuality(q.toString());
            }
        });
        qualityCombo.valueProperty().addListener((obs, oldV, newV) -> {
            if (applyingSaved || newV == null)
                return;
            preferences.setLastQuality(newV.toString());
        });

        applyingSaved = true;
        selectFormat(preferences.getLastFormat());
        applyingSaved = false;

        convertButton = new Button("Convert");
        convertButton.getStyleClass().add("convert");
        pasteUrlButton = new Button("Paste URL");
        FontIcon paperclipIcon = new FontIcon("fas-paperclip");
        paperclipIcon.setIconSize(20);
        pasteUrlButton.setGraphic(paperclipIcon);
        pasteUrlButton.setContentDisplay(ContentDisplay.LEFT);
        pasteUrlButton.getStyleClass().add("paste-url");
        pasteUrlButton.setMaxWidth(Double.MAX_VALUE);
    }

    /**
     * Selects the given format in the format combo box.
     * 
     * @param format - The format to select in the combo box
     */
    private void selectFormat(String format) {
        String wanted = (format == null || format.isBlank()) ? "mp3" : format.trim();
        for (FormatItem item : formatComboBox.getItems()) {
            if (!item.isHeader() && wanted.equalsIgnoreCase(item.getValue())) {
                formatComboBox.getSelectionModel().select(item);
                return;
            }
        }
        formatComboBox.getSelectionModel().select(1);
    }

    /**
     * Updates quality options based on selected format.
     * 
     * @param format - Selected format
     */
    private void updateQualityOptions(String format, String preferred) {
        qualityCombo.getItems().clear();
        if (format == null)
            format = "mp3";
        switch (format.toLowerCase()) {
            case "mp3" -> qualityCombo.getItems().addAll("320 kbps", "256 kbps", "192 kbps", "128 kbps");
            case "aac" -> qualityCombo.getItems().addAll("256 kbps", "192 kbps", "128 kbps");
            case "flac" -> qualityCombo.getItems().addAll("Lossless", "Level 8", "Level 5");
            case "wav" -> qualityCombo.getItems().addAll("PCM 24-bit", "PCM 16-bit");
            case "mp4", "mkv", "avi", "mov" -> qualityCombo.getItems().addAll(
                    "2160p", "1440p", "1080p", "720p", "480p", "432p", "360p", "288p", "240p", "144p");
            default -> qualityCombo.getItems().add("Default");
        }
        if (preferred != null && qualityCombo.getItems().contains(preferred)) {
            qualityCombo.getSelectionModel().select(preferred);
        } else if ("mp4".equalsIgnoreCase(format) || "mkv".equalsIgnoreCase(format)
                || "avi".equalsIgnoreCase(format) || "mov".equalsIgnoreCase(format)) {
            qualityCombo.getSelectionModel().select("1080p");
        } else {
            qualityCombo.getSelectionModel().selectFirst();
        }
    }

    /**
     * Builds and returns the input area VBox.
     * 
     * @param pasteUrlAction - Action to paste URL from clipboard.
     */
    public VBox buildInputArea(Runnable pasteUrlAction) {
        pasteUrlButton.setOnAction(event -> pasteUrlAction.run());

        HBox inputBox = new HBox(0, youtubeUrlField, formatComboBox, convertButton);
        inputBox.setSpacing(0);
        inputBox.setPadding(Insets.EMPTY);
        HBox.setHgrow(youtubeUrlField, Priority.ALWAYS);
        HBox.setHgrow(formatComboBox, Priority.NEVER);
        HBox.setHgrow(convertButton, Priority.NEVER);

        qualityCombo.setMinWidth(100);
        qualityCombo.setPrefWidth(100);
        qualityCombo.setMinHeight(36);
        qualityCombo.setPrefHeight(36);
        pasteUrlButton.setMinHeight(36);
        pasteUrlButton.setPrefHeight(36);

        pasteUrlButton.prefWidthProperty().bind(youtubeUrlField.widthProperty());

        qualityCombo.prefWidthProperty().bind(
                formatComboBox.widthProperty().add(convertButton.widthProperty()));

        HBox secondRow = new HBox(0, pasteUrlButton, qualityCombo);
        secondRow.setSpacing(0);
        secondRow.setPadding(Insets.EMPTY);
        secondRow.setFillHeight(true);
        HBox.setHgrow(pasteUrlButton, Priority.NEVER);
        HBox.setHgrow(qualityCombo, Priority.NEVER);

        secondRow.prefWidthProperty().bind(inputBox.widthProperty());

        pasteUrlButton.setStyle("-fx-padding:5 0 5 0;");
        qualityCombo.setStyle("");

        VBox root = new VBox(0, inputBox, secondRow);
        root.setSpacing(0);
        root.setPadding(Insets.EMPTY);
        return root;
    }

    /**
     * Gets the selected format value.
     */
    public String getSelectedFormat() {
        FormatItem sel = formatComboBox.getSelectionModel().getSelectedItem();
        return sel != null && !sel.isHeader() ? sel.getValue() : "mp3";
    }

    /**
     * Getter to selected quality
     * 
     * @return the selected quality
     */
    public String getSelectedQuality() {
        Object selected = qualityCombo.getValue();
        String selectedQuality = selected != null ? selected.toString() : null;
        return selectedQuality != null ? selectedQuality : "Default";
    }

    // Getters
    public TextField getYoutubeUrlField() { return youtubeUrlField; }
    public ComboBox<FormatItem> getFormatComboBox() { return formatComboBox; }
    public Button getConvertButton() { return convertButton; }
    public Button getPasteUrlButton() { return pasteUrlButton; }

    /**
     * Inner class for format ComboBox items with headers and values.
     */
    public static final class FormatItem {
        private final String label;
        private final String value;
        private final boolean header;

        private FormatItem(String label, String value, boolean header) {
            this.label = label;
            this.value = value;
            this.header = header;
        }

        public static FormatItem header(String label) { return new FormatItem(label, null, true); }
        public static FormatItem value(String value) { return new FormatItem(value, value, false); }
        public String getLabel() { return label; }
        public String getValue() { return value; }
        public boolean isHeader() { return header; }
    }
}