package org.natmp3.view.cells.actions;

import javafx.scene.control.Dialog;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import org.natmp3.config.AppConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.view.dialogs.ConfirmationDialog;
import org.natmp3.view.dialogs.FileLockedDialog;
import org.natmp3.view.utils.OsActions;

/**
 * CellActions encapsulates all actions that can be performed on conversion entries from the UI.
 */
public final class CellActions {
    private final ConverterController controller;
    private final Supplier<Stage> ownerSupplier;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;

    /**
     * Constructs a CellActions instance with the provided dependencies.
     * 
     * @param controller - Main controller for handling actions
     * @param ownerSupplier - Supplier to get the current window owner for dialogs
     * @param centerDialogFunction - Function to center dialogs on the owner stage
     */
    public CellActions(ConverterController controller,
        Supplier<Stage> ownerSupplier,
        BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        this.controller = controller;
        this.ownerSupplier = ownerSupplier;
        this.centerDialogFunction = centerDialogFunction;
    }

    /**
     * Cancels an ongoing conversion for the given entry.
     * 
     * @param entry - The conversion entry to cancel
     */
    public void cancelConversion(ConversionEntry entry) {
        if (controller == null || entry == null) return;
        controller.cancelConversion(entry);
    }

    /**
     * Plays the converted file using the system's default media player.
     * 
     * @param entry - The conversion entry whose file should be played
     */
    public void playFile(ConversionEntry entry) {
        if (entry == null || entry.getFilePath() == null) return;
        
        File file = new File(entry.getFilePath());
        
        // FALLBACK FOR ENCODING/SPECIAL CHARACTERS BUG
        if (!file.exists()) {
            try {
                File parentDir = file.getParentFile();
                if (parentDir != null && parentDir.exists()) {
                    String fileName = file.getName();
                    String baseName = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
                    String cleanTarget = baseName.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();

                    if (!cleanTarget.isBlank()) {
                        File[] filesInDir = parentDir.listFiles();
                        if (filesInDir != null) {
                            for (File f : filesInDir) {
                                String cleanFileInDir = f.getName().replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
                                if (cleanFileInDir.contains(cleanTarget) && f.getName().endsWith(".mp3")) {
                                    file = f; // Found the real mapped file on disk!
                                    break;
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        if (!file.exists() || file.isDirectory()) return;

        try { 
            OsActions.openFile(file); 
        } catch (Exception ignored) {}
    }

    /**
     * Reveals the converted file in the system's file manager.
     * 
     * @param entry - The conversion entry whose file should be revealed
     */
    public void openFolder(ConversionEntry entry) {
        if (entry == null || entry.getFilePath() == null || entry.getFilePath().isBlank()) {
            System.out.println("[CellActions Warning] Path is null or empty.");
            return;
        }
        String filePath = entry.getFilePath();
        File file = new File(filePath);

        // IF THE FILE IS NOT FOUND (Possible Encoding/Special Characters Bug)
        if (!file.exists()) {
            try {
            // Get the parent directory of the file
            File parentDir = file.getParentFile();
            if (parentDir != null && parentDir.exists()) {
                String fileName = file.getName();
                // Remove the extension to compare only the title
                String baseName = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
                String cleanTarget = baseName.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();

                if (!cleanTarget.isBlank()) {
                    // List the actual files saved in the NatMP3 folder
                    File[] filesInDir = parentDir.listFiles();
                    if (filesInDir != null) {
                        for (File f : filesInDir) {
                            String cleanFileInDir = f.getName().replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
                            // If the file on disk contains the name of the converted song, use it!
                            if (cleanFileInDir.contains(cleanTarget) && f.getName().endsWith(".mp3")) {
                                file = f;
                                System.out.println("[CellActions Debug] Mapped real file from disk: " + file.getAbsolutePath());
                                break;
                            }
                        }
                    }
                }
                
                // If the file still doesn't exist, fallback to the parent directory
                if (!file.exists()) {
                    file = parentDir;
                }
            }
        } catch (Exception e) {
            System.err.println("[CellActions Error] Failed to scan directory: " + e.getMessage());
            file = file.getParentFile();
        }
    }

    if (file == null || !file.exists()) {
        System.err.println("[CellActions Error] The specified path does not exist.");
        return;
    }

    try {
        OsActions.revealInFileManager(file);
    } catch (Exception e) {
        System.err.println("[CellActions Error] Error to reveal in file manager: " + e.getMessage());
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                File targetDir = file.isDirectory() ? file : file.getParentFile();
                java.awt.Desktop.getDesktop().open(targetDir);
            }
        } catch (Exception ignored) {}
    }
}

    /**
     * Copies the YouTube URL of the given entry to the system clipboard.
     * 
     * @param entry - The conversion entry whose URL should be copied
     */
    public void copyUrl(ConversionEntry entry) {
        if (entry == null) return;
        String url = entry.getYoutubeUrl();
        if (url == null || url.isBlank()) return;

        Clipboard clipboard = Clipboard.getSystemClipboard();
        ClipboardContent content = new ClipboardContent();
        content.putString(url);
        clipboard.setContent(content);
    }

    /**
     * Removes the given entry from the conversion history.
     * 
     * @param entry - The conversion entry to be removed from history
     */
    public void removeFromHistory(ConversionEntry entry) {
        if (controller == null || entry == null) return;
        controller.removeFromHistory(Collections.singletonList(entry));
    }

    /**
     * Removes multiple entries from the conversion history.
     * 
     * @param entries - The list of conversion entries to be removed from history
     */
    public void removeFromHistory(List<ConversionEntry> entries) {
        if (controller == null || entries == null || entries.isEmpty()) return;
        controller.removeFromHistory(new ArrayList<>(entries));
    }

    /**
     * Deletes the converted files associated with the given entries after user confirmation.
     * 
     * @param selectedItems - The list of conversion entries whose files should be deleted
     * @param count - The number of files to be deleted
     */
    public void deleteFiles(List<ConversionEntry> selectedItems, int count) {
        if (controller == null || selectedItems == null || selectedItems.isEmpty()) return;

        Stage owner = resolveOwner();
        
        // Check for file locks before confirmation (Windows Exclusive)
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            List<String> lockedFilesNames = new ArrayList<>();
            
            // Clear JVM handles before test to avoid false-positives
            System.gc();
            
            for (ConversionEntry entry : selectedItems) {
                if (entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
                    File f = new File(entry.getFilePath());
                    
                    // FALLBACK FOR ENCODING/SPECIAL CHARACTERS BUG 
                    if (!f.exists()) {
                        try {
                            File parentDir = f.getParentFile();
                            if (parentDir != null && parentDir.exists()) {
                                String fileName = f.getName();
                                String baseName = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
                                String cleanTarget = baseName.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();

                                if (!cleanTarget.isBlank()) {
                                    File[] filesInDir = parentDir.listFiles();
                                    if (filesInDir != null) {
                                        for (File fileOnDisk : filesInDir) {
                                            String cleanFileInDir = fileOnDisk.getName().replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
                                            if (cleanFileInDir.contains(cleanTarget) && fileOnDisk.getName().endsWith(".mp3")) {
                                                f = fileOnDisk;
                                                break;
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (Exception ignored) {}
                    }
                    
                    // Now check if the actual resolved file exists and is locked
                    if (f.exists() && f.isFile()) {
                        boolean lockDetected = false;
                        
                        // Request exclusive OS-level Channel Lock using rw mode
                        try (RandomAccessFile raf = new RandomAccessFile(f, "rw");
                             FileChannel channel = raf.getChannel()) {
                            
                            try (FileLock lock = channel.tryLock()) {
                                if (lock == null) {
                                    lockDetected = true;
                                }
                            }
                        } catch (java.io.IOException ioEx) {
                            lockDetected = true;
                        } catch (Exception ex) {
                            lockDetected = true;
                        }
                        
                        // Rename test (NTFS strict rule validation)
                        if (!lockDetected) {
                            File testBak = new File(f.getParentFile(), "locktest_" + System.currentTimeMillis() + "_" + f.getName());
                            if (f.renameTo(testBak)) {
                                testBak.renameTo(f);
                            } else {
                                lockDetected = true;
                            }
                        }
                        
                        if (lockDetected) {
                            lockedFilesNames.add(f.getName());
                        }
                    }
                }
            }

            // If any active file is locked, abort flow and show warning dialog
            if (!lockedFilesNames.isEmpty()) {
                FileLockedDialog.showLockedWarning(owner, lockedFilesNames, centerDialogFunction);
                return; 
            }
        }

        // Standard flow for Linux/Mac (or Windows if files are unlocked)
        int safeCount = count > 0 ? count : selectedItems.size();
        if (ConfirmationDialog.confirmDelete(owner, safeCount, centerDialogFunction)) {
            controller.deleteEntries(new ArrayList<>(selectedItems));
        }
    }

    /**
     * Resolves the owner stage for dialogs, using the ownerSupplier if available.
     * 
     * @return The resolved owner stage, or null if it cannot be determined
     */
    private Stage resolveOwner() {
        try {
            Stage s = ownerSupplier != null ? ownerSupplier.get() : null;
            if (s != null) return s;
        } catch (Exception ignored) {}
        return null;
    }

    /**
     * Provides a fallback download directory for the given conversion entry.
     * 
     * @param entry - The conversion entry for which to determine the fallback directory
     * @return The fallback download directory path
     */
    @SuppressWarnings("unused")
    private String fallbackDownloadDirectory(ConversionEntry entry) {
        // Kept as utility in case you move "retry" later.
        if (entry != null && entry.getFilePath() != null) {
            File parent = new File(entry.getFilePath()).getParentFile();
            if (parent != null) return parent.getAbsolutePath();
        }
        return AppConfig.DEFAULT_DOWNLOAD_DIR;
    }

    /**
     * Resolves the directory to be used for retrying a conversion.
     * 
     * @param entry - The conversion entry for which to determine the retry directory
     * @param defaultDir - The default directory to use if the entry's directory is not available
     * @return The resolved retry directory path
     */
    public String resolveRetryDirectory(ConversionEntry entry, String defaultDir) {
        String dir = (defaultDir != null && !defaultDir.isBlank()) ? defaultDir : "downloads";
        if (entry == null) return dir;

        try {
            String path = entry.getFilePath();
            if (path == null || path.isBlank()) return dir;

            File f = new File(path);
            File parent = f.getParentFile();
            if (parent != null && parent.exists()) return parent.getAbsolutePath();
        } catch (Exception ignored) {}

        return dir;
    }

    /**
     * Prepares a conversion entry for retry by resetting its state and metadata.
     * 
     * @param entry - The conversion entry to be prepared for retry
     * @param loadingTitle - The title to display while loading, or null to use the default
     */
    public void prepareEntryForRetry(ConversionEntry entry, String loadingTitle) {
        if (entry == null) return;

        entry.setProgress(0.0);
        entry.setCompleted(false);
        entry.setTitle(loadingTitle != null ? loadingTitle : "Loading...");
        entry.setFilePath(null);
        entry.setThumbnail(null);
    }

    /**
     * Retries the conversion for the given entry using the specified download directory.
     * 
     * @param entry - The conversion entry to retry
     * @param downloadDirectory - The directory to use for the retry operation
     */
    public void retryConversion(ConversionEntry entry, String downloadDirectory) {
        if (controller == null || entry == null) return;
        controller.retryConversion(entry, downloadDirectory);
    }
}