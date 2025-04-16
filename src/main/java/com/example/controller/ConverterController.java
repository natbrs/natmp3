package com.example.controller;

import com.example.model.ConversionTask;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.FileWriter;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

public class ConverterController {
    private ObservableList<ConversionEntry> conversionHistory = FXCollections.observableArrayList();
    private static final Pattern PROGRESS_PATTERN = Pattern.compile("\\[download\\]\\s+(\\d+\\.\\d+)%");
    private static final Pattern EXTRACT_AUDIO_PATTERN = Pattern.compile("\\[ExtractAudio\\] Destination: (.+\\.mp3)");
    private static final String HISTORY_FILE = "conversion_history.json";
    private final ListView<ConversionEntry> historyListView;

    public ConverterController(ListView<ConversionEntry> historyListView) {
        this.historyListView = historyListView;
        loadConversionHistory(); // Carrega o histórico ao iniciar
    }

    public void convertToMp3(String url, String downloadDirectory) {
        ConversionEntry entry = new ConversionEntry(url);
        conversionHistory.add(0, entry);

        ConversionTask task = new ConversionTask(url, downloadDirectory, line -> {
            Platform.runLater(() -> {
                System.out.println("Processing line: " + line);
                Matcher progressMatcher = PROGRESS_PATTERN.matcher(line);
                if (progressMatcher.find()) {
                    double progress = Double.parseDouble(progressMatcher.group(1));
                    entry.setProgress(progress);
                    System.out.println("Progress updated to: " + progress + "%");
                    if (historyListView != null) {
                        historyListView.refresh();
                    }
                } 
                else if (EXTRACT_AUDIO_PATTERN.matcher(line).find()) {
                    Matcher extractMatcher = EXTRACT_AUDIO_PATTERN.matcher(line);
                    if (extractMatcher.find()) {
                        String mp3Path = extractMatcher.group(1);
                        entry.setFilePath(mp3Path);
                        String jsonPath = mp3Path.replace(".mp3", ".info.json");
                        try {
                            File jsonFile = new File(jsonPath);
                            if (jsonFile.exists()) {
                                String jsonContent = new String(Files.readAllBytes(jsonFile.toPath()));
                                JSONObject json = new JSONObject(jsonContent);
                                entry.setTitle(json.optString("title", "Unknown"));
                                entry.setArtist(json.optString("uploader", "Unknown"));
                                entry.setAlbum(json.optString("album", "Unknown"));
                                String thumbnailUrl = json.optString("thumbnail");
                                if (thumbnailUrl != null && !thumbnailUrl.isEmpty()) {
                                    String jpgThumbnailUrl = thumbnailUrl.replace("vi_webp", "vi").replace(".webp", ".jpg");
                                    entry.setThumbnail(jpgThumbnailUrl);
                                }
                                entry.setProgress(100.0);
                                entry.setCompleted(true);
                                Files.deleteIfExists(jsonFile.toPath());
                                if (historyListView != null) {
                                    historyListView.refresh();
                                }
                            } else {
                                entry.setTitle("JSON file not found");
                                entry.setCompleted(true);
                            }
                        } catch (IOException e) {
                            entry.setTitle("Error loading metadata: " + e.getMessage());
                            entry.setCompleted(true);
                        }
                    }
                }
            });
        });
        new Thread(task::startConversion).start();
    }

    public void saveConversionHistory() {
        JSONArray jsonArray = new JSONArray();
        for (ConversionEntry entry : conversionHistory) {
            JSONObject jsonObject = new JSONObject();
            jsonObject.put("youtubeUrl", entry.getYoutubeUrl());
            jsonObject.put("title", entry.getTitle());
            jsonObject.put("artist", entry.getArtist());
            jsonObject.put("album", entry.getAlbum());
            jsonObject.put("thumbnail", entry.getThumbnail());
            jsonObject.put("progress", entry.getProgress());
            jsonObject.put("isCompleted", entry.isCompleted());
            jsonObject.put("filePath", entry.getFilePath());
            jsonArray.put(jsonObject);
        }

        try (FileWriter writer = new FileWriter(HISTORY_FILE)) {
            writer.write(jsonArray.toString());
        } catch (Exception e) {
            System.out.println("Erro ao salvar o histórico: " + e.getMessage());
        }
    }

    private void loadConversionHistory() {
        try (FileReader reader = new FileReader(HISTORY_FILE)) {
            char[] buffer = new char[1024];
            int length = reader.read(buffer);
            String content = new String(buffer, 0, length);

            JSONArray jsonArray = new JSONArray(content);
            List<ConversionEntry> loadedHistory = new ArrayList<>();
            for (int i = 0; i < jsonArray.length(); i++) {
                JSONObject jsonObject = jsonArray.getJSONObject(i);
                ConversionEntry entry = new ConversionEntry(jsonObject.getString("youtubeUrl"));
                entry.setTitle(jsonObject.optString("title", null));
                entry.setArtist(jsonObject.optString("artist", null));
                entry.setAlbum(jsonObject.optString("album", null));
                entry.setThumbnail(jsonObject.optString("thumbnail", null));
                entry.setProgress(jsonObject.optDouble("progress", 0.0));
                entry.setCompleted(jsonObject.optBoolean("isCompleted", false));
                entry.setFilePath(jsonObject.optString("filePath", null));
                loadedHistory.add(entry);
            }
            conversionHistory.setAll(loadedHistory);
        } catch (Exception e) {
            System.out.println("Nenhum histórico encontrado ou erro ao carregar: " + e.getMessage());
        }
    }

    public ObservableList<ConversionEntry> getConversionHistory() {
        return conversionHistory;
    }
}