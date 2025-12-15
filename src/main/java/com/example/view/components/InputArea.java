package com.example.view.components;

import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.kordamp.ikonli.javafx.FontIcon;
import java.util.ResourceBundle;
import com.example.config.LanguageConfig;

/*
 * InputArea class to create the input area for YouTube URL and format selection.
 */
public class InputArea {
    private TextField youtubeUrlField;
    // Combo agora usa itens tipados com suporte a cabeçalho
    private ComboBox<FormatItem> formatComboBox;
    private Button convertButton;
    private Button pasteUrlButton;
    // ADD: seletor de qualidade
    private ComboBox<String> qualityCombo;
    
    /*
     * Constructor for InputArea.
     */
    public InputArea() {
        createInputComponents();
    }
    
    /*
     * Creates the input components: YouTube URL field, format ComboBox, convert button, and paste URL button.
     */
    private void createInputComponents() {
        // YouTube URL field
        youtubeUrlField = new TextField();
        youtubeUrlField.setPromptText("Paste URL here");
        youtubeUrlField.getStyleClass().add("text-field");

        // i18n simples para os cabeçalhos
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        boolean isPt = "pt".equalsIgnoreCase(messages.getLocale().getLanguage());
        String audioHeader = isPt ? "Áudio" : "Audio";
        String videoHeader = isPt ? "Vídeo" : "Video";

        // Combo de formatos com cabeçalhos não selecionáveis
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
            FormatItem.value("mov")
        );
        // Seleção padrão
        formatComboBox.getSelectionModel().select(1); // mp3

        // Cell factory para exibir cabeçalhos e desabilitar clique neles
        formatComboBox.setCellFactory(cb -> new ListCell<>() {
            @Override protected void updateItem(FormatItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setDisable(false);
                    setMouseTransparent(false);
                } else if (item.isHeader()) {
                    setText(item.getLabel());
                    setStyle("-fx-font-weight: bold; -fx-opacity: 0.8;");
                    setDisable(true);
                    setMouseTransparent(true); // evita seleção do cabeçalho
                } else {
                    setText(item.getLabel());
                    setStyle("");
                    setDisable(false);
                    setMouseTransparent(false);
                }
            }
        });
        // Botão do combo mostra apenas o valor selecionado (sem cabeçalho)
        formatComboBox.setButtonCell(new ListCell<>() {
            @Override protected void updateItem(FormatItem item, boolean empty) {
                super.updateItem(item, empty);
                setText(!empty && item != null && !item.isHeader() ? item.getLabel() : "");
            }
        });

        // Seletor de qualidade (pequeno, não invade o espaço do botão)
        qualityCombo = new ComboBox<>();
        qualityCombo.getStyleClass().add("quality-combo");
        qualityCombo.setFocusTraversable(false);
        qualityCombo.setPrefWidth(120);
        qualityCombo.setMaxWidth(Region.USE_PREF_SIZE);
        qualityCombo.setMinWidth(110);
        // mesma altura do botão "Paste URL"
        qualityCombo.setMinHeight(37);
        qualityCombo.setPrefHeight(37);

        // Popular qualidades iniciais conforme formato padrão (mp3)
        updateQualityOptions("mp3");

        // Atualiza as opções de qualidade quando selecionar um formato
        formatComboBox.getSelectionModel().selectedItemProperty().addListener((obs, oldIt, newIt) -> {
            String fmt = (newIt != null && !newIt.isHeader()) ? newIt.getValue() : "mp3";
            updateQualityOptions(fmt);
        });

        // Convert Button
        convertButton = new Button("Convert");
        convertButton.getStyleClass().add("convert");

        // Paste URL Button
        pasteUrlButton = new Button("Paste URL");
        FontIcon paperclipIcon = new FontIcon("fas-paperclip");
        paperclipIcon.setIconSize(20);
        pasteUrlButton.setGraphic(paperclipIcon);
        pasteUrlButton.setContentDisplay(ContentDisplay.LEFT);
        pasteUrlButton.getStyleClass().add("paste-url");
        pasteUrlButton.setMaxWidth(Double.MAX_VALUE);
    }

    /**
     * Updates quality options based on selected format.
     * 
     * @param format - Selected format
     */
    private void updateQualityOptions(String format) {
        qualityCombo.getItems().clear();
        if (format == null) format = "mp3";
        switch (format.toLowerCase()) {
            case "mp3" -> {
                qualityCombo.getItems().addAll("Best (320 kbps)", "192 kbps", "128 kbps");
                qualityCombo.getSelectionModel().selectFirst();
            }
            case "aac" -> {
                qualityCombo.getItems().addAll("Best (256 kbps)", "192 kbps", "128 kbps");
                qualityCombo.getSelectionModel().selectFirst();
            }
            case "flac" -> {
                qualityCombo.getItems().addAll("Lossless", "Level 5", "Level 8");
                qualityCombo.getSelectionModel().selectFirst();
            }
            case "wav" -> {
                qualityCombo.getItems().addAll("PCM 16-bit", "PCM 24-bit");
                qualityCombo.getSelectionModel().selectFirst();
            }
            case "mp4", "mkv", "avi", "mov" -> {
                qualityCombo.getItems().addAll("Best (1080p+)", "720p", "480p", "360p", "144p",
                                                "1440p", "2160p");
                qualityCombo.getSelectionModel().selectFirst();
            }
            default -> {
                qualityCombo.getItems().addAll("Best");
                qualityCombo.getSelectionModel().selectFirst();
            }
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
        inputBox.setPadding(javafx.geometry.Insets.EMPTY);
        HBox.setHgrow(youtubeUrlField, Priority.ALWAYS);
        HBox.setHgrow(formatComboBox, Priority.NEVER);
        HBox.setHgrow(convertButton, Priority.NEVER);

        qualityCombo.setMinWidth(100);
        qualityCombo.setPrefWidth(100);
        qualityCombo.setMinHeight(36);
        qualityCombo.setPrefHeight(36);
        pasteUrlButton.setMinHeight(36);
        pasteUrlButton.setPrefHeight(36);

        // Largura do botão Paste URL igual à largura do campo de URL
        pasteUrlButton.prefWidthProperty().bind(youtubeUrlField.widthProperty());

        // Largura do seletor de qualidade ocupa o espaço dos combos de formato + botão convert
        qualityCombo.prefWidthProperty().bind(
            formatComboBox.widthProperty().add(convertButton.widthProperty())
        );

        // Segunda linha: Paste URL (mesma largura do input) + Qualidade (largura dos controles da direita)
        HBox secondRow = new HBox(0, pasteUrlButton, qualityCombo);
        secondRow.setSpacing(0);
        secondRow.setPadding(javafx.geometry.Insets.EMPTY);
        secondRow.setFillHeight(true);
        HBox.setHgrow(pasteUrlButton, Priority.NEVER);
        HBox.setHgrow(qualityCombo, Priority.NEVER);

        // Faz segunda linha acompanhar a largura total da primeira
        secondRow.prefWidthProperty().bind(inputBox.widthProperty());

        pasteUrlButton.setStyle("-fx-padding:5 0 5 0;");
        qualityCombo.setStyle("");

        VBox root = new VBox(0, inputBox, secondRow);
        root.setSpacing(0);
        root.setPadding(javafx.geometry.Insets.EMPTY);
        return root;
    }
    
    // Getter auxiliar para retornar apenas o formato selecionado (ignora cabeçalhos)
    public String getSelectedFormat() {
        FormatItem sel = formatComboBox.getSelectionModel().getSelectedItem();
        return sel != null && !sel.isHeader() ? sel.getValue() : "mp3";
    }

    // ADD: Getter da qualidade selecionada
    public String getSelectedQuality() {
        String q = qualityCombo.getSelectionModel().getSelectedItem();
        return q != null ? q : "Best";
    }

    // Getters
    public TextField getYoutubeUrlField() { return youtubeUrlField; }
    public ComboBox<FormatItem> getFormatComboBox() { return formatComboBox; }
    public Button getConvertButton() { return convertButton; }
    public Button getPasteUrlButton() { return pasteUrlButton; }

    // Item do combo com suporte a cabeçalho
    public static final class FormatItem {
        private final String label;
        private final String value;
        private final boolean header;
        private FormatItem(String label, String value, boolean header) {
            this.label = label; this.value = value; this.header = header;
        }
        public static FormatItem header(String label) { return new FormatItem(label, null, true); }
        public static FormatItem value(String value) { return new FormatItem(value, value, false); }
        public String getLabel() { return label; }
        public String getValue() { return value; }
        public boolean isHeader() { return header; }
    }
}