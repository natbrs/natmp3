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
import java.util.ArrayList;
import java.util.List;
import java.io.BufferedReader;
import java.io.InputStreamReader;

import org.json.JSONArray;
import org.json.JSONObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.net.URL;

public class ConverterController {
    private ObservableList<ConversionEntry> conversionHistory=FXCollections.observableArrayList();
    private static final Pattern PROGRESS_PATTERN=Pattern.compile("\\[download\\]\\s+(\\d+\\.\\d+)%");
    private static final Pattern EXTRACT_AUDIO_PATTERN=Pattern.compile("\\[ExtractAudio\\] Destination: (.+\\.(mp3|wav|flac|aac|m4a))");
    private static final String HISTORY_FILE="conversion_history.json";
    private final ListView<ConversionEntry> historyListView;

    public ConverterController(ListView<ConversionEntry> historyListView){
        this.historyListView=historyListView;
        loadConversionHistory();
    }

    public void convertToAudio(String url, String downloadDirectory, String audioFormat){
        if (isPlaylistUrl(url)) {
            try {
                ProcessBuilder pb = new ProcessBuilder(
                    "yt-dlp", "--flat-playlist", "--dump-json", url
                );
                pb.redirectErrorStream(true);
                Process process = pb.start();
                BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
                String line;
                List<String> videoUrls = new ArrayList<>();
                while ((line = reader.readLine()) != null) {
                    if (!line.trim().startsWith("{")) {
                        System.out.println("Ignorando linha não-JSON: " + line);
                        continue;
                    }
                    JSONObject json = new JSONObject(line);
                    String id = json.optString("id");
                    String extractor = json.optString("extractor_key");
                    String entryUrl;
                    if ("Youtube".equalsIgnoreCase(extractor)) {
                        entryUrl = "https://www.youtube.com/watch?v=" + id;
                    } else if ("Soundcloud".equalsIgnoreCase(extractor)) {
                        entryUrl = json.optString("url");
                    } else {
                        entryUrl = json.optString("url");
                    }
                    videoUrls.add(entryUrl);
                }
                process.waitFor();

                if (videoUrls.isEmpty()) {
                    System.out.println("Nenhum vídeo encontrado na playlist!");
                    Platform.runLater(() -> {
                        // Adicione uma célula de erro se quiser
                    });
                    return;
                }

                for (String entryUrl : videoUrls) {
                    convertToAudioSingle(entryUrl, downloadDirectory, audioFormat);
                }
                return;
            } catch (Exception e) {
                System.out.println("Erro ao processar playlist: " + e.getMessage());
                // Não chame convertToAudioSingle(url, ...) aqui!
                Platform.runLater(() -> {
                    // Adicione uma célula de erro se quiser
                });
                return;
            }
        }
        convertToAudioSingle(url, downloadDirectory, audioFormat);
    }

    private void convertToAudioSingle(String url, String downloadDirectory, String audioFormat){
        ConversionEntry entry = new ConversionEntry(url);

        Platform.runLater(() -> {
            conversionHistory.add(0, entry);
            System.out.println("Adicionado entry: " + entry.getYoutubeUrl());
            if (historyListView != null) historyListView.refresh();
        });

        final String[] croppedThumbPath={null};

        ConversionTask task=new ConversionTask(url, downloadDirectory, audioFormat, line ->{
            if(line.contains("[download]")){
                Matcher progressMatcher=PROGRESS_PATTERN.matcher(line);
                if(progressMatcher.find()){
                    double progress=Double.parseDouble(progressMatcher.group(1));
                    Platform.runLater(()->{
                        entry.setProgress(progress);
                        int idx = conversionHistory.indexOf(entry);
                        if (idx >= 0) {
                            conversionHistory.set(idx, entry); // força notificação de mudança
                        }
                        if(historyListView != null) historyListView.refresh();
                        saveConversionHistory();
                    });
                }
            } else if(EXTRACT_AUDIO_PATTERN.matcher(line).find()){
                Matcher extractMatcher=EXTRACT_AUDIO_PATTERN.matcher(line);
                if(extractMatcher.find()){
                    String mp3Path=extractMatcher.group(1);
                    entry.setFilePath(mp3Path);
                    new Thread(()->{
                        try{
                            File mp3File=new File(mp3Path);
                            int attempts=0;
                            while((!mp3File.exists() || mp3File.length() < 20 * 1024) && attempts < 40){
                                try { Thread.sleep(500); } catch (InterruptedException ignored) {}
                                attempts++;
                            }
                            if(!mp3File.exists() || mp3File.length() < 20 * 1024){
                                System.out.println("Arquivo MP3 não está pronto ou está corrompido: " + mp3Path);
                                Platform.runLater(() -> {
                                    entry.setTitle("Erro: MP3 não pronto");
                                    entry.setCompleted(true);
                                    if (historyListView != null) historyListView.refresh();
                                });
                                return;
                            }
                            String ext = audioFormat;
                            if(ext.equals("aac")){
                                ext="m4a";
                            }
                            final String[] audioPath = { mp3Path.substring(0, mp3Path.lastIndexOf('.')+1) + ext };
                            File audioFile = new File(audioPath[0]);
                            if((ext.equals("aac") || ext.equals("m4a")) && !audioFile.exists()){
                                String base = audioPath[0].substring(0, audioPath[0].lastIndexOf('.'));
                                String[] tryExts={".m4a", ".aac"};
                                for (String tryExt : tryExts) {
                                    File f=new File(base + tryExt);
                                    if(f.exists()){
                                        audioPath[0]=f.getAbsolutePath();
                                        ext=tryExt.substring(1);
                                        audioFile=f;
                                        break;
                                    }
                                }
                            }
                            int lastDot=audioPath[0].lastIndexOf('.');
                            String jsonPath = audioPath[0].substring(0, audioPath[0].lastIndexOf('.')) + ".info.json";
                            File jsonFile=new File(jsonPath);
                            if(jsonFile.exists()){
                                String jsonContent=new String(Files.readAllBytes(jsonFile.toPath()));
                                JSONObject json=new JSONObject(jsonContent);
                                final String title = sanitizeMetadata(json.optString("title", "Unknown"));
                                final String artist = sanitizeMetadata(
                                    json.has("artist") ? json.optString("artist", null) :
                                    json.has("uploader") ? json.optString("uploader", null) : "Unknown"
                                );
                                final String album = sanitizeMetadata(json.optString("album", "Unknown"));
                                final String thumbnailUrl = json.optString("thumbnail", null);
                                final String year =
                                    json.has("release_year") ? json.optString("release_year", "") :
                                    (json.has("upload_date") ? json.optString("upload_date", "").substring(0, 4) : "");
                                final String genre = json.optString("genre", "");

                                System.out.println("Extracted title: "+title);
                                System.out.println("Extracted artist: "+artist);
                                System.out.println("Extracted album: "+album);
                                System.out.println("Extracted thumbnailUrl: "+thumbnailUrl);
                                System.out.println("Extracted year: "+year);
                                System.out.println("Extracted genre: "+genre);

                                final String jpgThumbnailUrl;
                                if(thumbnailUrl!=null && !thumbnailUrl.isEmpty()){
                                    jpgThumbnailUrl = thumbnailUrl.replace("vi_webp", "vi").replace(".webp", ".jpg");
                                    try{
                                        croppedThumbPath[0]=cropAndSaveThumbnail(jpgThumbnailUrl, downloadDirectory, title);
                                    } catch(Exception ex){
                                        System.out.println("Erro ao recortar thumbnail: "+ex.getMessage());
                                    }
                                } else {
                                    jpgThumbnailUrl=null;
                                }
                                if(croppedThumbPath[0]==null || !new File(croppedThumbPath[0]).exists()){
                                    croppedThumbPath[0]="src/main/resources/default_cover.jpg";
                                    System.out.println("Usando capa padrão para: " + title);
                                }
                                String noCoverAudio=audioPath[0].replace("." + ext, "_no_cover." + ext);
                                String withThumbAudio=audioPath[0].replace("." + ext, "_with_thumb." + ext);
                                String audioCodec;
                                switch(ext){
                                    case "mp3":
                                        audioCodec="libmp3lame";
                                        break;
                                    case "flac":
                                        audioCodec="flac";
                                        break;
                                    case "wav":
                                        audioCodec="pcm_s16le";
                                        break;
                                    case "m4a":
                                        audioCodec="aac";
                                        break;
                                    default:
                                        audioCodec="copy";
                                }
                                ProcessBuilder removeCover=new ProcessBuilder(
                                    "ffmpeg", "-y",
                                    "-i", audioPath[0],
                                    "-vn",
                                    "-acodec", audioCodec,
                                    "-ar", "44100",
                                    "-ab", "192k",
                                    "-ac", "2",
                                    noCoverAudio
                                );
                                removeCover.redirectErrorStream(true);
                                Process removeProc=removeCover.start();
                                try (BufferedReader removeReader=new BufferedReader(new InputStreamReader(removeProc.getInputStream()))) {
                                    String removeLine;
                                    while ((removeLine=removeReader.readLine())!=null){
                                        System.out.println("ffmpeg remove cover: "+removeLine);
                                    }
                                }
                                int removeExitCode=removeProc.waitFor();
                                if(removeExitCode!=0){
                                    System.out.println("Erro ao remover capa antiga, exit code: " + removeExitCode);
                                }
                                boolean thumbExists=croppedThumbPath[0]!=null && new File(croppedThumbPath[0]).exists();
                                boolean supportsCover=ext.equals("mp3") || ext.equals("flac") || ext.equals("aac");
                                List<String> ffmpegCmd=new ArrayList<>();
                                ffmpegCmd.add("ffmpeg");
                                ffmpegCmd.add("-y");
                                ffmpegCmd.add("-i");
                                ffmpegCmd.add(noCoverAudio);
                                if (thumbExists && supportsCover){
                                    ffmpegCmd.add("-i");
                                    ffmpegCmd.add(croppedThumbPath[0]);
                                    ffmpegCmd.add("-map");
                                    ffmpegCmd.add("0:a");
                                    ffmpegCmd.add("-map");
                                    ffmpegCmd.add("1:v");
                                    ffmpegCmd.add("-c:v");
                                    ffmpegCmd.add("mjpeg");
                                }

                                List<String> extraArgs=new ArrayList<>();
                                switch(ext){
                                    case "mp3":
                                        extraArgs.add("-id3v2_version");
                                        extraArgs.add("3");
                                        break;
                                    case "aac":
                                        break;
                                    case "flac":
                                        break;
                                    case "wav":
                                        break;
                                    default:
                                }
                                ffmpegCmd.add("-c:a");
                                ffmpegCmd.add(audioCodec);
                                ffmpegCmd.addAll(extraArgs);
                                ffmpegCmd.add("-metadata");
                                ffmpegCmd.add("title=" + escapeMetadata(title));
                                ffmpegCmd.add("-metadata");
                                ffmpegCmd.add("artist=" + escapeMetadata(artist));
                                ffmpegCmd.add("-metadata");
                                ffmpegCmd.add("album=" + escapeMetadata(album));
                                if (thumbExists && supportsCover) {
                                    ffmpegCmd.add("-metadata:s:v");
                                    ffmpegCmd.add("title=Album cover");
                                    ffmpegCmd.add("-metadata:s:v");
                                    ffmpegCmd.add("comment=Cover (front)");
                                    ffmpegCmd.add("-disposition:v:0");
                                    ffmpegCmd.add("attached_pic");
                                } ffmpegCmd.add(withThumbAudio);
                                System.out.println("FFmpeg command: " + String.join(" ", ffmpegCmd));
                                ProcessBuilder pb=new ProcessBuilder(ffmpegCmd);
                                pb.redirectErrorStream(true);
                                Process proc=pb.start();
                                StringBuilder ffmpegOutput=new StringBuilder();
                                try(BufferedReader ffmpegReader=new BufferedReader(new InputStreamReader(proc.getInputStream()))){
                                    String ffmpegLine;
                                    while((ffmpegLine=ffmpegReader.readLine())!=null){
                                        ffmpegOutput.append(ffmpegLine).append("\n");
                                        System.out.println("ffmpeg: " + ffmpegLine);
                                    }
                                }
                                int exitCode=proc.waitFor();
                                System.out.println("FFmpeg exit code: "+exitCode);
                                if(exitCode!=0){
                                    System.out.println("FFmpeg error output:\n"+ffmpegOutput.toString());
                                }
                                File orig=new File(audioPath[0]);
                                File withThumb=new File(withThumbAudio);
                                File noCover=new File(noCoverAudio);
                                if(withThumb.exists() && exitCode==0){
                                    orig.delete();
                                    withThumb.renameTo(orig);
                                }else{
                                    System.out.println("Erro ao gerar arquivo de áudio com metadados, mantendo original.");
                                }
                                if(noCover.exists()){
                                    noCover.delete();
                                }
                                try{
                                    Files.deleteIfExists(jsonFile.toPath());
                                } catch (IOException ex){
                                    System.out.println("Não foi possível apagar o arquivo .info.json: " + ex.getMessage());
                                }

                                String extractor = json.optString("extractor_key", "");
                                boolean isMatch = false;

                                if ("Youtube".equalsIgnoreCase(extractor)) {
                                    String videoIdFromUrl = extractVideoId(entry.getYoutubeUrl());
                                    String videoIdFromJson = json.optString("id", null);
                                    isMatch = videoIdFromUrl != null && videoIdFromUrl.equals(videoIdFromJson);
                                } else if ("Soundcloud".equalsIgnoreCase(extractor)) {
                                    String urlFromEntry = entry.getYoutubeUrl();
                                    String urlFromJson = json.optString("webpage_url", "");
                                    isMatch = urlFromEntry != null && urlFromEntry.equals(urlFromJson);
                                } else {
                                    // fallback: aceita sempre
                                    isMatch = true;
                                }

                                if (isMatch) {
                                    Platform.runLater(() -> {
                                        entry.setTitle(title);
                                        entry.setArtist(artist);
                                        entry.setAlbum(album);
                                        entry.setThumbnail(jpgThumbnailUrl);
                                        entry.setYear(year);
                                        entry.setGenre(genre);
                                        entry.setFilePath(audioPath[0]);
                                        entry.setProgress(100.0);
                                        entry.setCompleted(true);
                                        int idx = conversionHistory.indexOf(entry);
                                        if (idx >= 0) {
                                            conversionHistory.set(idx, entry);
                                        }
                                        if (historyListView != null)
                                            historyListView.refresh();
                                        saveConversionHistory();
                                    });
                                } else {
                                    System.out.println("Ignorando update: id/url não bate com o entry.");
                                }
                            }else{
                                Platform.runLater(()->{
                                    entry.setTitle("JSON file not found");
                                    entry.setCompleted(true);
                                });
                            }
                        } catch(Exception e){
                            System.out.println("Erro no processamento: " + e.getMessage());
                            Platform.runLater(()->{
                                entry.setTitle("Erro: " + e.getMessage());
                                entry.setCompleted(true);
                            });
                        }
                    }).start();
                }
            }
        }, croppedThumbPath[0]);
        new Thread(task::startConversion).start();
    }

    // Detecta se é uma playlist (simples, pode melhorar)
    private boolean isPlaylistUrl(String url) {
        return url.contains("list=") || url.contains("/sets/") || url.contains("/playlist");
    }

    public void saveConversionHistory(){
        JSONArray jsonArray=new JSONArray();
        for (ConversionEntry entry : conversionHistory){
            JSONObject jsonObject = new JSONObject();
            jsonObject.put("youtubeUrl", entry.getYoutubeUrl() != null ? entry.getYoutubeUrl() : "");
            jsonObject.put("title", entry.getTitle() != null ? entry.getTitle() : "");
            jsonObject.put("artist", entry.getArtist() != null ? entry.getArtist() : "");
            jsonObject.put("album", entry.getAlbum() != null ? entry.getAlbum() : "");
            jsonObject.put("thumbnail", entry.getThumbnail() != null ? entry.getThumbnail() : "");
            jsonObject.put("progress", entry.getProgress());
            jsonObject.put("isCompleted", entry.isCompleted());
            jsonObject.put("filePath", entry.getFilePath() != null ? entry.getFilePath() : "");
            jsonObject.put("year", entry.getYear() != null ? entry.getYear() : "");
            jsonObject.put("genre", entry.getGenre() != null ? entry.getGenre() : "");
            jsonArray.put(jsonObject);
        }
        try (FileWriter writer=new FileWriter(HISTORY_FILE)) {
            writer.write(jsonArray.toString(2));
        } catch (Exception e) {
            System.out.println("Erro ao salvar o histórico: " + e.getMessage());
        }
    }

    private void loadConversionHistory(){
        File historyFile=new File(HISTORY_FILE);
        if(!historyFile.exists()){
            System.out.println("Nenhum histórico encontrado, criando novo arquivo.");
            saveConversionHistory();
            return;
        }
        try {
            String content=new String(Files.readAllBytes(new File(HISTORY_FILE).toPath()));
            if(content.trim().isEmpty()){
                System.out.println("Histórico vazio, inicializando com lista vazia.");
                conversionHistory.setAll(new ArrayList<>());
                return;
            }
            JSONArray jsonArray=new JSONArray(content);
            List<ConversionEntry> loadedHistory = new ArrayList<>();
            for(int i=0;i<jsonArray.length();i++){
                JSONObject jsonObject = jsonArray.getJSONObject(i);
                ConversionEntry entry = new ConversionEntry(jsonObject.getString("youtubeUrl"));
                entry.setTitle(jsonObject.optString("title", null));
                entry.setArtist(jsonObject.optString("artist", null));
                entry.setAlbum(jsonObject.optString("album", null));
                entry.setThumbnail(jsonObject.optString("thumbnail", null));
                entry.setProgress(jsonObject.optDouble("progress", 0.0));
                entry.setCompleted(jsonObject.optBoolean("isCompleted", false));
                entry.setFilePath(jsonObject.optString("filePath", null));
                entry.setYear(jsonObject.optString("year", null));
                entry.setGenre(jsonObject.optString("genre", null));
                loadedHistory.add(entry);
            }
            conversionHistory.setAll(loadedHistory);
        } catch (Exception e) {
            System.out.println("Erro ao carregar o histórico: " + e.getMessage() + ". Inicializando com lista vazia.");
            conversionHistory.setAll(new ArrayList<>());
            saveConversionHistory();
        }
    }

    public ObservableList<ConversionEntry> getConversionHistory(){
        return conversionHistory;
    }

    public static String cropAndSaveThumbnail(String imageUrl, String outputDir, String title) throws IOException{
        System.out.println("Tentando baixar thumbnail: " + imageUrl);
        File tempFile = File.createTempFile("ytthumb", ".jpg");
        try(java.io.InputStream in = new URL(imageUrl).openStream()){
            Files.copy(in, tempFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch(Exception e){
            System.out.println("Falha ao baixar a thumbnail: " + e.getMessage());
            tempFile.delete();
            return null;}
        BufferedImage originalImage=ImageIO.read(tempFile);
        if(originalImage==null){
            System.out.println("Falha ao ler a imagem da thumbnail!");
            tempFile.delete();
            return null;}
        int size=Math.min(originalImage.getWidth(), originalImage.getHeight());
        int x=(originalImage.getWidth()-size)/2;
        int y=(originalImage.getHeight()-size)/2;
        BufferedImage cropped = originalImage.getSubimage(x, y, size, size);

        File thumbsDir=new File(outputDir, "thumbs");
        if(!thumbsDir.exists()) thumbsDir.mkdirs();
        String sanitizedTitle=title.replaceAll("[^a-zA-Z0-9]", "_");
        File outputFile=new File(thumbsDir, sanitizedTitle + "_thumb.jpg");
        ImageIO.write(cropped, "jpg", outputFile);
        System.out.println("Thumbnail recortada salva em: " + outputFile.getAbsolutePath() + " (" + outputFile.length() + " bytes)");
        tempFile.delete();
        return outputFile.getAbsolutePath();
    }

    private static String sanitizeMetadata(String input){
        if(input==null || input.trim().isEmpty()){
            return "Unknown";
        } return input.trim().replaceAll("[\\n\\r\\t]", "");
    }

    private static String escapeMetadata(String input){
        if(input==null || input.equals("Unknown")){
            return input;
        } return input.replace("\"", "\\\"").replace("'", "\\'");
    }

    private String extractVideoId(String url) {
        // Para YouTube: https://www.youtube.com/watch?v=ID
        int idx = url.indexOf("v=");
        if (idx != -1) {
            String id = url.substring(idx + 2);
            int amp = id.indexOf('&');
            if (amp != -1) id = id.substring(0, amp);
            return id;
        }
        // Para SoundCloud ou outros, adapte conforme necessário
        return null;
    }
}