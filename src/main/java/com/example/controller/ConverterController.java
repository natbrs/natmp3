package com.example.controller;

import com.example.model.ConversionTask;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;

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
import java.util.concurrent.*;

import org.json.JSONArray;
import org.json.JSONObject;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.net.URL;
import java.util.function.Consumer;

public class ConverterController{
    private ObservableList<ConversionEntry> conversionHistory=FXCollections.observableArrayList();
    private static final Pattern PROGRESS_PATTERN=Pattern.compile("\\[download\\]\\s+(\\d+\\.\\d+)%");
    private static final Pattern EXTRACT_AUDIO_PATTERN=Pattern.compile("\\[ExtractAudio\\] Destination: (.+\\.(mp3|wav|flac|aac|m4a))");
    private static final String HISTORY_FILE="conversion_history.json";
    private final ListView<ConversionEntry> historyListView;
    private final ExecutorService conversionExecutor=Executors.newFixedThreadPool(3); // max 3 concurrent conversions
    private final Consumer<String> statusCallback;
    private final ConcurrentHashMap<ConversionEntry, ConversionTask> runningTasks = new ConcurrentHashMap<>();

    private int pendingBatchConversions=0;
    private boolean isBatch=false;

    /**
     * Constructor for ConverterController
     * 
     * @param historyListView - ListView to display conversion history
     * @param statusCallback - Callback to update status messages
     */
    public ConverterController(ListView<ConversionEntry> historyListView, Consumer<String> statusCallback){
        this.historyListView=historyListView;
        this.statusCallback=statusCallback;
        loadConversionHistory();
        historyListView.setOnKeyPressed(event->{
            if(event.isControlDown() && event.getCode()==javafx.scene.input.KeyCode.A){
                historyListView.getSelectionModel().selectAll();
                event.consume(); }
        });
    }
    
    /**
     * Convert video/playlist to audio
     * 
     * @param url - Source URL
     * @param downloadDir - Output directory
     * @param audioFormat - Format (mp3|wav|flac|aac)
     */
    public void convertToAudio(String url, String downloadDirectory, String audioFormat){
        if(isPlaylistUrl(url)){
            isBatch=true;
            try{
                ProcessBuilder pb=new ProcessBuilder(
                    "yt-dlp", "--flat-playlist", "--dump-json", url
                );
                pb.redirectErrorStream(true);
                Process process=pb.start();
                BufferedReader reader=new BufferedReader(new InputStreamReader(process.getInputStream()));
                String line;
                List<String> videoUrls=new ArrayList<>();
                while((line=reader.readLine())!=null){
                    if(!line.trim().startsWith("{")){
                        System.out.println("Ignore non-JSON: "+line);
                        continue;
                    }
                    JSONObject json=new JSONObject(line);
                    String id=json.optString("id");
                    String extractor=json.optString("extractor_key");
                    String entryUrl;
                    if("Youtube".equalsIgnoreCase(extractor)){
                        entryUrl="https://www.youtube.com/watch?v="+id;
                    }else if("Soundcloud".equalsIgnoreCase(extractor)){
                        entryUrl=json.optString("url");
                    } else{
                        entryUrl=json.optString("url");}
                    videoUrls.add(entryUrl);
                }
                process.waitFor();
                if(videoUrls.isEmpty()){
                    System.out.println("Nenhum vídeo encontrado na playlist!");
                    Platform.runLater(() -> {
                        // Adicione uma célula de erro se quiser
                    });
                    return;
                }
                pendingBatchConversions = videoUrls.size();
                for(String entryUrl : videoUrls){
                    convertToAudioSingle(entryUrl, downloadDirectory, audioFormat);
                }
                return;
            }catch(Exception e){
                System.out.println("Failed to process playlist: "+e.getMessage());
                Platform.runLater(() -> {
                    // Adicione uma célula de erro se quiser
                });
                return;
            }
        }
        isBatch = false;
        convertToAudioSingle(url, downloadDirectory, audioFormat);
    }

    /**
     * Convert a single video to audio
     * 
     * @param url - Source URL
     * @param downloadDirectory - Output directory
     * @param audioFormat - Format (mp3|wav|flac|aac)
     */
    private void convertToAudioSingle(String url, String downloadDirectory, String audioFormat){
        ConversionEntry entry=new ConversionEntry(url);
        Platform.runLater(()->{
            conversionHistory.add(0, entry);
            if(historyListView!=null) historyListView.refresh();
        });
        final String[] croppedThumbPath={null};
        final String[] lastError = {null};
        ConversionTask[] taskRef = new ConversionTask[1];
        taskRef[0] = new ConversionTask(url, downloadDirectory, audioFormat, line -> {
            // use taskRef[0].getLog() aqui
            if(line.startsWith("Error:")){
                lastError[0]=line;
                Platform.runLater(()->{
                    entry.setTitle(line);
                    entry.setCompleted(true);
                    entry.setErrorLog(taskRef[0].getLog());
                    if(historyListView!=null) historyListView.refresh();
                    saveConversionHistory();
                    if (statusCallback!=null && isBatch){
                        pendingBatchConversions--;
                        if(pendingBatchConversions<=0){
                            statusCallback.accept("Conversions completed!");
                            isBatch=false;
                        }
                    }
                });
            } else if(line.startsWith("Status: Failed")){
                Platform.runLater(() -> {
                    String errorMsg=lastError[0]!=null ? lastError[0] : "Error: Download/conversion failed. Unknown reason.";
                    entry.setTitle(errorMsg);
                    entry.setCompleted(true);
                    String logText=taskRef[0].getLog();
                    String logFileName="error_logs/" + System.currentTimeMillis() + "_" + Math.abs(entry.getYoutubeUrl().hashCode()) + ".log";
                    try(FileWriter fw=new FileWriter(logFileName)){
                        fw.write(logText!=null ? logText : "Log vazio.");
                        entry.setErrorLogPath(logFileName);
                    } catch(IOException ex){
                        System.out.println("Erro ao salvar log de erro: " + ex.getMessage());
                        entry.setErrorLogPath(null);
                    }

                    if (historyListView!=null) historyListView.refresh();
                    saveConversionHistory();
                    if (statusCallback != null && isBatch) {
                        pendingBatchConversions--;
                        if (pendingBatchConversions<=0){
                            statusCallback.accept("Conversions completed!");
                            isBatch = false;
                        }
                    }
                });
            } else if (line.contains("[download]")){
                Matcher progressMatcher = PROGRESS_PATTERN.matcher(line);
                if (progressMatcher.find()){
                    double progress = Double.parseDouble(progressMatcher.group(1));
                    double lastProgress = entry.getProgress();
                    if (Math.abs(progress - lastProgress) > 1.0) {
                        Platform.runLater(() -> {
                            entry.setProgress(progress);
                            int idx = conversionHistory.indexOf(entry);
                            if(idx>=0){
                                conversionHistory.set(idx, entry);
                            }
                            if(historyListView != null) historyListView.refresh();
                            saveConversionHistory();
                        });
                    }
                } 
            } else if (EXTRACT_AUDIO_PATTERN.matcher(line).find() || line.contains("[Metadata] Adding metadata to")) {
                Matcher extractMatcher = EXTRACT_AUDIO_PATTERN.matcher(line);
                final String[] mp3Path = {null};
                if (extractMatcher.find()) {
                    mp3Path[0] = extractMatcher.group(1);
                } else if (line.contains("[Metadata] Adding metadata to")) {
                    int idx1 = line.indexOf('"');
                    int idx2 = line.lastIndexOf('"');
                    if (idx1 != -1 && idx2 > idx1) {
                        mp3Path[0] = line.substring(idx1 + 1, idx2);
                    }
                }
                if (mp3Path[0] != null) {
                    entry.setFilePath(mp3Path[0]);
                    Thread t = new Thread(() -> {
                        try {
                            File mp3File=new File(mp3Path[0]);
                            int attempts=0;
                            while ((!mp3File.exists() || mp3File.length() < 20 * 1024) && attempts < 40) {
                                try {
                                    Thread.sleep(500);
                                } catch (InterruptedException ignored){
                                }
                                attempts++;
                            }
                            // Quando o arquivo MP3 não está pronto ou está corrompido
                            if (!mp3File.exists() || mp3File.length() < 20 * 1024) {
                                Platform.runLater(() -> {
                                    entry.setTitle("Error: MP3 file is not ready or is corrupted. File: " + mp3Path);
                                    entry.setCompleted(true);

                                    String logText = taskRef[0].getLog();
                                    String logFileName = "error_logs/" + System.currentTimeMillis() + "_" + Math.abs(entry.getYoutubeUrl().hashCode()) + ".log";
                                    try (FileWriter fw = new FileWriter(logFileName)) {
                                        fw.write(logText != null ? logText : "Log vazio.");
                                        entry.setErrorLogPath(logFileName);
                                    } catch (IOException ex) {
                                        System.out.println("Erro ao salvar log de erro: " + ex.getMessage());
                                        entry.setErrorLogPath(null);
                                    }

                                    if (historyListView != null) historyListView.refresh();
                                    saveConversionHistory();
                                });
                                return;
                            }
                            String ext = audioFormat;
                            if (ext.equals("aac")) {
                                ext = "m4a";
                            }
                            final String[] audioPath = {mp3Path[0].substring(0, mp3Path[0].lastIndexOf('.') + 1) + ext};
                            File audioFile = new File(audioPath[0]);
                            if ((ext.equals("aac") || ext.equals("m4a")) && !audioFile.exists()) {
                                String base = audioPath[0].substring(0, audioPath[0].lastIndexOf('.'));
                                String[] tryExts = {".m4a", ".aac"};
                                for (String tryExt : tryExts) {
                                    File f = new File(base + tryExt);
                                    if (f.exists()) {
                                        audioPath[0] = f.getAbsolutePath();
                                        ext = tryExt.substring(1);
                                        audioFile = f;
                                        break;
                                    }
                                }
                            }
                            int lastDot=audioPath[0].lastIndexOf('.');
                            String jsonPath=audioPath[0].substring(0, audioPath[0].lastIndexOf('.')) + ".info.json";
                            File jsonFile=new File(jsonPath);
                            // Quando o arquivo JSON não é encontrado
                            if (!jsonFile.exists()) {
                                Platform.runLater(() -> {
                                    entry.setTitle("Error: Metadata (.info.json) file not found for this download.");
                                    entry.setCompleted(true);

                                    String logText = taskRef[0].getLog();
                                    String logFileName = "error_logs/" + System.currentTimeMillis() + "_" + Math.abs(entry.getYoutubeUrl().hashCode()) + ".log";
                                    try (FileWriter fw = new FileWriter(logFileName)) {
                                        fw.write(logText != null ? logText : "Log vazio.");
                                        entry.setErrorLogPath(logFileName);
                                    } catch (IOException ex) {
                                        System.out.println("Erro ao salvar log de erro: " + ex.getMessage());
                                        entry.setErrorLogPath(null);
                                    }
                                });
                                return;
                            }
                            String jsonContent=new String(Files.readAllBytes(jsonFile.toPath()));
                            JSONObject json=new JSONObject(jsonContent);
                            final String title=sanitizeMetadata(json.optString("title", "Unknown"));
                            final String artist=sanitizeMetadata(
                                json.has("artist")?json.optString("artist", null) :
                                json.has("uploader")?json.optString("uploader", null) : "Unknown"
                            );
                            final String album=sanitizeMetadata(json.optString("album", "Unknown"));
                            final String thumbnailUrl=json.optString("thumbnail", null);
                            final String year=
                                json.has("release_year") ? json.optString("release_year", "") :
                                (json.has("upload_date") ? json.optString("upload_date", "").substring(0, 4) : "");
                            final String genre=json.optString("genre", "");
                            final int durationSeconds = json.optInt("duration", 0);
                            final String durationStr = formatDuration(durationSeconds);
                            entry.setDuration(durationStr);
                            System.out.println("Extracted title: "+title);
                            System.out.println("Extracted artist: "+artist);
                            System.out.println("Extracted album: "+album);
                            System.out.println("Extracted thumbnailUrl: "+thumbnailUrl);
                            System.out.println("Extracted year: "+year);
                            System.out.println("Extracted genre: "+genre);
                            final String jpgThumbnailUrl;
                            if(thumbnailUrl!=null && !thumbnailUrl.isEmpty()){
                                jpgThumbnailUrl=thumbnailUrl.replace("vi_webp", "vi").replace(".webp", ".jpg");
                                try{
                                    croppedThumbPath[0]=cropAndSaveThumbnail(jpgThumbnailUrl, downloadDirectory, title);
                                } catch (Exception ex){
                                    System.out.println("Error cropping thumbnail: "+ex.getMessage());
                                }
                            } else{
                                jpgThumbnailUrl=null;}
                            if(croppedThumbPath[0]==null || !new File(croppedThumbPath[0]).exists()){
                                croppedThumbPath[0]="src/main/resources/default_cover.jpg";
                                System.out.println("Using default thumb for: "+title); }
                            String noCoverAudio=audioPath[0].replace("."+ext, "_no_cover."+ext);
                            String withThumbAudio=audioPath[0].replace("."+ext, "_with_thumb."+ext);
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
                            taskRef[0].addFfmpegProcess(removeProc);

                            Thread cancelMonitor=new Thread(()->{
                                while(removeProc.isAlive()){
                                    if(taskRef[0].isCancelled()){
                                        removeProc.destroyForcibly();
                                        break; 
                                    }
                                    try {
                                        Thread.sleep(200);
                                    } catch (InterruptedException ignored){}
                                }
                            });
                            cancelMonitor.setDaemon(true);
                            cancelMonitor.start();

                            try(BufferedReader removeReader=new BufferedReader(new InputStreamReader(removeProc.getInputStream()))){
                                String removeLine;
                                while((removeLine=removeReader.readLine())!=null){
                                    System.out.println("ffmpeg remove thumb: "+removeLine);
                                }
                            }
                            int removeExitCode=removeProc.waitFor();
                            cancelMonitor.interrupt();
                            if(taskRef[0].isCancelled()){
                                if(new File(noCoverAudio).exists()) new File(noCoverAudio).delete();
                                return;}
                            if(removeExitCode!=0){
                                System.out.println("Error removing old thumb: " + removeExitCode);}
                            if(taskRef[0].isCancelled()) {
                            return;}    
                            boolean thumbExists=croppedThumbPath[0]!=null && new File(croppedThumbPath[0]).exists();
                            boolean supportsCover=ext.equals("mp3") || ext.equals("flac") || ext.equals("aac");
                            List<String> ffmpegCmd=new ArrayList<>();
                            ffmpegCmd.add("ffmpeg");
                            ffmpegCmd.add("-y");
                            ffmpegCmd.add("-i");
                            ffmpegCmd.add(noCoverAudio);
                            if(thumbExists && supportsCover){
                                ffmpegCmd.add("-i");
                                ffmpegCmd.add(croppedThumbPath[0]);
                                ffmpegCmd.add("-map");
                                ffmpegCmd.add("0:a");
                                ffmpegCmd.add("-map");
                                ffmpegCmd.add("1:v");
                                ffmpegCmd.add("-c:v");
                                ffmpegCmd.add("mjpeg");}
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
                                default:}
                            ffmpegCmd.add("-c:a");
                            ffmpegCmd.add(audioCodec);
                            ffmpegCmd.addAll(extraArgs);
                            ffmpegCmd.add("-metadata");
                            ffmpegCmd.add("title="+escapeMetadata(title));
                            ffmpegCmd.add("-metadata");
                            ffmpegCmd.add("artist="+escapeMetadata(artist));
                            ffmpegCmd.add("-metadata");
                            ffmpegCmd.add("album="+escapeMetadata(album));
                            if(thumbExists && supportsCover){
                                ffmpegCmd.add("-metadata:s:v");
                                ffmpegCmd.add("title=Album cover");
                                ffmpegCmd.add("-metadata:s:v");
                                ffmpegCmd.add("comment=Cover (front)");
                                ffmpegCmd.add("-disposition:v:0");
                                ffmpegCmd.add("attached_pic");}
                            ffmpegCmd.add(withThumbAudio);
                            System.out.println("FFmpeg command: "+String.join(" ",ffmpegCmd));
                            ProcessBuilder pb=new ProcessBuilder(ffmpegCmd);
                            pb.redirectErrorStream(true);
                            if (taskRef[0].isCancelled()) {
                            System.out.println("Cancelamento detectado antes de iniciar o segundo FFmpeg.");
                            if (new File(noCoverAudio).exists()) new File(noCoverAudio).delete();
                            return;
                            }
                            Process proc=pb.start();
                            taskRef[0].addFfmpegProcess(proc);
                            StringBuilder ffmpegOutput=new StringBuilder();
                            try(BufferedReader ffmpegReader=new BufferedReader(new InputStreamReader(proc.getInputStream()))) {
                                String ffmpegLine;
                                while((ffmpegLine=ffmpegReader.readLine())!=null){
                                    ffmpegOutput.append(ffmpegLine).append("\n");
                                    System.out.println("ffmpeg: "+ffmpegLine);
                                    if(taskRef[0].isCancelled()){ // check if task is cancelled
                                        proc.destroyForcibly();
                                        if (new File(withThumbAudio).exists()) new File(withThumbAudio).delete();
                                        if (new File(noCoverAudio).exists()) new File(noCoverAudio).delete();
                                        return; }
                                }
                            }
                            int exitCode=proc.waitFor();
                            if (taskRef[0].isCancelled()){
                                if (new File(withThumbAudio).exists()) new File(withThumbAudio).delete();
                                if (new File(noCoverAudio).exists()) new File(noCoverAudio).delete();
                                return;
                            } if (taskRef[0].isCancelled()) return;
                            System.out.println("FFmpeg exit code: "+exitCode);
                            if(exitCode!=0){
                                System.out.println("FFmpeg error output:\n"+ffmpegOutput.toString());}
                            File orig=new File(audioPath[0]);
                            File withThumb=new File(withThumbAudio);
                            File noCover=new File(noCoverAudio);
                            if(withThumb.exists() && exitCode==0){
                                orig.delete();
                                withThumb.renameTo(orig);
                            } else{
                                System.out.println("Error generating audio with metadata (original kept)");
                            }
                            if(noCover.exists()){
                                noCover.delete(); }
                            String extractor=json.optString("extractor_key", "");
                            boolean isMatch=false;
                            if("Youtube".equalsIgnoreCase(extractor)){
                                String videoIdFromUrl=extractVideoId(entry.getYoutubeUrl());
                                String videoIdFromJson=json.optString("id", null);
                                isMatch=videoIdFromUrl!=null && videoIdFromUrl.equals(videoIdFromJson);
                            } else if("Soundcloud".equalsIgnoreCase(extractor)){
                                String urlFromEntry=entry.getYoutubeUrl();
                                String urlFromJson=json.optString("webpage_url", "");
                                String idFromJson=json.optString("id", "");
                                boolean idMatch=false;
                                if(urlFromEntry!=null && urlFromEntry.contains("/tracks/")){
                                    String entryId=urlFromEntry.substring(urlFromEntry.lastIndexOf('/')+1);
                                    idMatch=entryId.equals(idFromJson);
                                }
                                isMatch=idMatch || (urlFromEntry!=null && urlFromEntry.equals(urlFromJson));
                            }else{
                                isMatch=true;
                            }
                            if(isMatch){
                                Platform.runLater(()->{
                                    if (taskRef[0].isCancelled()) {
                                        return;
                                    }
                                    entry.setTitle(title);
                                    entry.setArtist(artist);
                                    entry.setAlbum(album);
                                    entry.setThumbnail(croppedThumbPath[0]);
                                    entry.setYear(year);
                                    entry.setGenre(genre);
                                    entry.setFilePath(audioPath[0]);
                                    entry.setProgress(100.0);
                                    entry.setCompleted(true);
                                    int idx=conversionHistory.indexOf(entry);
                                    if(idx>=0){
                                        conversionHistory.set(idx, entry);}
                                    if(historyListView != null)
                                        historyListView.refresh();
                                    saveConversionHistory();
                                    if (statusCallback != null) {
                                        if (isBatch) {
                                            pendingBatchConversions--;
                                            if (pendingBatchConversions <= 0) {
                                                statusCallback.accept("Conversions completed!");
                                                isBatch = false;
                                            }
                                        } else {
                                            statusCallback.accept("Conversion completed!");
                                        }
                                    }
                                    try{  //  del .info.json only after saving history
                                        Files.deleteIfExists(jsonFile.toPath());
                                    }catch (IOException ex){
                                        System.out.println("Failed to delete .info.json: " + ex.getMessage());
                                    }
                                });
                            } else {
                                System.out.println("Update skipped: ID/URL mismatch.");
                            }
                        } catch (Exception e){
                            // Quando ocorre exceção no processamento
                            Platform.runLater(() -> {
                                entry.setTitle("Error: Processing failed - " + (e.getMessage() != null ? e.getMessage() : "Unknown reason"));
                                entry.setCompleted(true);

                                String logText = taskRef[0].getLog();
                                String logFileName = "error_logs/" + System.currentTimeMillis() + "_" + Math.abs(entry.getYoutubeUrl().hashCode()) + ".log";
                                try (FileWriter fw = new FileWriter(logFileName)) {
                                    fw.write(logText != null ? logText : "Log vazio.");
                                    entry.setErrorLogPath(logFileName);
                                } catch (IOException ex2) {
                                    System.out.println("Erro ao salvar log de erro: " + ex2.getMessage());
                                    entry.setErrorLogPath(null);
                                }
                            });
                        }
                        taskRef[0].clearFfmpegProcesses();
                    });
                    t.start();
                } else if(line.startsWith("Error:")){
                    // Quando recebe linha de erro do yt-dlp
                    Platform.runLater(() -> {
                        entry.setTitle(line);
                        entry.setCompleted(true);

                        String logText = taskRef[0].getLog();
                        String logFileName = "error_logs/" + System.currentTimeMillis() + "_" + Math.abs(entry.getYoutubeUrl().hashCode()) + ".log";
                        try (FileWriter fw = new FileWriter(logFileName)) {
                            fw.write(logText != null ? logText : "Log vazio.");
                            entry.setErrorLogPath(logFileName);
                        } catch (IOException ex) {
                            System.out.println("Erro ao salvar log de erro: " + ex.getMessage());
                            entry.setErrorLogPath(null);
                        }

                        if(historyListView!=null) historyListView.refresh();
                        saveConversionHistory();
                        if (statusCallback != null && isBatch) {
                            pendingBatchConversions--;
                            if (pendingBatchConversions <= 0) {
                                statusCallback.accept("Conversions completed!");
                                isBatch = false;
                            }
                        }
                    });
                } else if(line.startsWith("Status: Failed")){
                    // Quando status é "Failed"
                    Platform.runLater(() -> {
                        entry.setTitle("Error: Download/conversion failed. Unknown reason.");
                        entry.setCompleted(true);
                        entry.setErrorLog(taskRef[0].getLog());
                        if (historyListView!=null) historyListView.refresh();
                        saveConversionHistory();
                        if (statusCallback != null && isBatch) {
                            pendingBatchConversions--;
                            if (pendingBatchConversions <= 0) {
                                statusCallback.accept("Conversions completed!");
                                isBatch = false;
                            }
                        }
                    });
                    }
                }
            }, croppedThumbPath[0]);
        runningTasks.put(entry, taskRef[0]);

        conversionExecutor.submit(() -> {
    try {
        taskRef[0].startConversion();
    } finally {
        runningTasks.remove(entry.getYoutubeUrl());
    }
});
    }
    /**
     * Check if the URL is a playlist or set
     * 
     * @param url - Source URL
     * @return true if it's a playlist, false otherwise
     */
    public boolean isPlaylistUrl(String url){
        return url.contains("list=") || url.contains("/sets/") || url.contains("/playlist");
    }

    public void saveConversionHistory(){
        JSONArray jsonArray=new JSONArray();
        for(ConversionEntry entry : conversionHistory){
            JSONObject jsonObject=new JSONObject();
            jsonObject.put("youtubeUrl", entry.getYoutubeUrl() != null ? entry.getYoutubeUrl() : "");
            jsonObject.put("title", entry.getTitle()!=null ? entry.getTitle() : "");
            jsonObject.put("artist", entry.getArtist()!=null ? entry.getArtist() : "");
            jsonObject.put("album", entry.getAlbum()!=null ? entry.getAlbum() : "");
            jsonObject.put("thumbnail", entry.getThumbnail()!=null ? entry.getThumbnail() : "");
            jsonObject.put("progress", entry.getProgress());
            jsonObject.put("isCompleted", entry.isCompleted());
            jsonObject.put("filePath", entry.getFilePath()!=null ? entry.getFilePath() : "");
            jsonObject.put("year", entry.getYear()!=null ? entry.getYear() : "");
            jsonObject.put("genre", entry.getGenre()!=null ? entry.getGenre() : "");
            jsonObject.put("errorLogPath", entry.getErrorLogPath() != null ? entry.getErrorLogPath() : "");
            jsonObject.put("duration", entry.getDuration() != null ? entry.getDuration() : "");
            jsonArray.put(jsonObject);
        }
        try(FileWriter writer=new FileWriter(HISTORY_FILE)){
            writer.write(jsonArray.toString(2));
        } catch (Exception e) {
            System.out.println("History save error: " + e.getMessage());
        }
    }
    private void loadConversionHistory(){
        File historyFile=new File(HISTORY_FILE);
        if(!historyFile.exists()){
            saveConversionHistory();
            return;}
        try{
            String content=new String(Files.readAllBytes(historyFile.toPath()));
            if(content.trim().isEmpty()){
                conversionHistory.setAll(new ArrayList<>());
                return;}
            JSONArray jsonArray=new JSONArray(content);
            List<ConversionEntry> loadedHistory=new ArrayList<>();
            for(int i=0;i<jsonArray.length();i++){
                JSONObject jsonObject=jsonArray.getJSONObject(i);
                ConversionEntry entry=new ConversionEntry(jsonObject.getString("youtubeUrl"));
                entry.setTitle(jsonObject.optString("title", null));
                entry.setArtist(jsonObject.optString("artist", null));
                entry.setAlbum(jsonObject.optString("album", null));
                entry.setThumbnail(jsonObject.optString("thumbnail", null));
                entry.setProgress(jsonObject.optDouble("progress", 0.0));
                entry.setCompleted(jsonObject.optBoolean("isCompleted", false));
                entry.setFilePath(jsonObject.optString("filePath", null));
                entry.setYear(jsonObject.optString("year", null));
                entry.setGenre(jsonObject.optString("genre", null));
                entry.setErrorLogPath(jsonObject.optString("errorLogPath", null));
                entry.setDuration(jsonObject.optString("duration", null));
                if (!entry.isCompleted() && entry.getFilePath()!=null && !entry.getFilePath().isEmpty()){ // fallback to disk if incomplete
                    File audioFile = new File(entry.getFilePath());
                    if (audioFile.exists() && audioFile.length() > 20 * 1024) {
                        File infoJson=new File(entry.getFilePath().replaceAll("\\.[^.]+$", ".info.json"));
                        if(infoJson.exists()){
                            String infoContent=new String(Files.readAllBytes(infoJson.toPath()));
                            JSONObject info=new JSONObject(infoContent);
                            entry.setTitle(info.optString("title", entry.getTitle()));
                            entry.setArtist(info.optString("artist", entry.getArtist()));
                            entry.setAlbum(info.optString("album", entry.getAlbum()));
                            entry.setThumbnail(info.optString("thumbnail", entry.getThumbnail()));
                            entry.setYear(info.optString("release_year", entry.getYear()));
                            entry.setGenre(info.optString("genre", entry.getGenre()));
                            entry.setProgress(100.0);
                            entry.setCompleted(true);
                        }else{
                            entry.setTitle("Erro: Metadados ausentes");
                            entry.setCompleted(true); }
                    }else{
                        entry.setTitle("Erro: Arquivo ausente ou corrompido");
                        entry.setCompleted(true); }
                }
                String loadedThumb=jsonObject.optString("thumbnail", null);
                if(loadedThumb!=null && loadedThumb.contains("_thumb.jpg")){
                    entry.setThumbnail(loadedThumb);
                } else{
                    entry.setThumbnail(null); }
                loadedHistory.add(entry);
            }
            conversionHistory.setAll(loadedHistory);
        } catch (Exception e) {
            conversionHistory.setAll(new ArrayList<>());
            saveConversionHistory();
        }
    }
    public ObservableList<ConversionEntry> getConversionHistory(){
        return conversionHistory;
    }

    /**
     * Crop and save thumbnail from a given URL
     * 
     * @param imageUrl - URL of the thumbnail image
     * @param outputDir - Directory to save the cropped thumbnail
     * @param title - Title for naming the thumbnail file
     * @return Path to the saved thumbnail or null if failed
     */
    public static String cropAndSaveThumbnail(String imageUrl, String outputDir, String title) throws IOException{
        File tempFile=File.createTempFile("ytthumb", ".jpg");
        try(java.io.InputStream in=new URL(imageUrl).openStream()) {
            Files.copy(in, tempFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }catch (Exception e){
            System.out.println("Thumbnail error: "+e.getMessage());
            tempFile.delete();
            return null; }
        BufferedImage originalImg=ImageIO.read(tempFile);
        if(originalImg==null){
            System.out.println("Thumb load error!");
            tempFile.delete();
            return null;}
        int size=Math.min(originalImg.getWidth(), originalImg.getHeight());
        int x=(originalImg.getWidth()-size)/2;
        int y=(originalImg.getHeight()-size)/2;
        BufferedImage cropped=originalImg.getSubimage(x, y, size, size);
        File thumbsDir=new File("thumbs");
        if(!thumbsDir.exists()) thumbsDir.mkdirs();
        String sanitizedTitle=title.replaceAll("[^a-zA-Z0-9]", "_");
        File outputFile=new File(thumbsDir, sanitizedTitle + "_thumb.jpg");
        ImageIO.write(cropped, "jpg", outputFile);
        System.out.println("Cropped thumb saved: "+outputFile.getAbsolutePath()+" (" + outputFile.length() + " bytes)");
        tempFile.delete();
        return outputFile.getAbsolutePath();
    }
    /**
     * Sanitize metadata to remove unwanted characters
     * 
     * @param input - Metadata string
     * @return Sanitized string
     */
    private static String sanitizeMetadata(String input){
        if(input==null || input.trim().isEmpty()){
            return "Unknown"; }
        return input.trim().replaceAll("[\\n\\r\\t]", "");
    }
    /**
     * Escape metadata for FFmpeg command
     * 
     * @param input - Metadata string
     * @return Escaped string
     */
    private static String escapeMetadata(String input){
        if(input==null || input.equals("Unknown")){
            return input; }
        return input.replace("\"", "\\\"").replace("'", "\\'");
    }
    /**
     * Extract video ID from a YouTube URL or other services
     * 
     * @param url - YouTube URL
     * @return Video ID or null if not found
     */
    private String extractVideoId(String url){
        // to youtube
        int idx=url.indexOf("v=");
        if(idx!=-1){
            String id=url.substring(idx+2);
            int amp=id.indexOf('&');
            if(amp!=-1) id=id.substring(0, amp);
            return id; } 
        return null; // to other services
    }
    public void shutdown() {
        conversionExecutor.shutdown();
    }
    /**
     * Format total seconds into a human-readable duration string
     * 
     * @param totalSeconds - Total seconds to format
     * @return Formatted duration string in "mm:ss" or "hh:mm:ss" format
     */
    private static String formatDuration(int totalSeconds) {
        if (totalSeconds <= 0) return "";
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        int seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format("%d:%02d:%02d", hours, minutes, seconds);
        } else {
            return String.format("%d:%02d", minutes, seconds);
        }
    }

    public void cancelConversion(ConversionEntry entry) {
    ConversionTask task = runningTasks.get(entry);
    if (task != null) {
        task.cancel();
        entry.setTitle("Error: Conversion cancelled by user.");
        entry.setCompleted(true);
        Platform.runLater(() -> {
            if (historyListView != null) historyListView.refresh();
            saveConversionHistory();
        });
    }
}
}
