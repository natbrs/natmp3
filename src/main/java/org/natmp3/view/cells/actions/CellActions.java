package org.natmp3.view.cells.actions;

import javafx.scene.control.Dialog;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.Stage;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import java.awt.Desktop;

import org.natmp3.config.AppConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.view.dialogs.ConfirmationDialog;
import org.natmp3.view.dialogs.FileLockedDialog;
import org.natmp3.view.dialogs.FileNotFoundDialog;
import org.natmp3.view.utils.OsActions;

/**
 * CellActions encapsulates all actions that can be performed on conversion
 * entries from the UI.
 */
public final class CellActions {
    private final ConverterController controller;
    private final Supplier<Stage> ownerSupplier;
    private final BiConsumer<Stage, Dialog<?>> centerDialogFunction;

    /**
     * Constructs a CellActions instance with the provided dependencies.
     * 
     * @param controller           - Main controller for handling actions
     * @param ownerSupplier        - Supplier to get the current window owner for
     *                             dialogs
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
        if (controller == null || entry == null)
            return;
        controller.cancelConversion(entry);
    }

    /**
     * Plays the converted file using the system's default media player.
     * 
     * @param entry - The conversion entry whose file should be played
     */
    public void playFile(ConversionEntry entry) {
        if (entry == null || entry.getFilePath() == null)
            return;

        File file = new File(entry.getFilePath());

        // FALLBACK FOR ENCODING/SPECIAL CHARACTERS BUG (Windows Exclusive)
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            if (!file.exists() && controller != null) {
                file = controller.resolveRealFileFallback(file, entry.getTitle());
            }
        }

        // Abort execution if the file still does not exist or points to a directory
        if (!file.exists() || file.isDirectory())
            return;

        try {
            synchronized (MediaFileHelper.getMediaMutationLock(file.getAbsolutePath())) {
                OsActions.openFile(file);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Reveals the converted file in the system's file manager.
     * 
     * @param entry - The conversion entry whose file should be revealed
     */
    public void openFolder(ConversionEntry entry) {
        if (entry == null || entry.getFilePath() == null || entry.getFilePath().isBlank()) {
            return;
        }

        File file = new File(entry.getFilePath());
        File parentDir = file.getParentFile();

        // FALLBACK FOR ENCODING/SPECIAL CHARACTERS BUG (Windows Exclusive)
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            if (!file.exists() && controller != null) {
                file = controller.resolveRealFileFallback(file, entry.getTitle());
            }
        }

        // If the file cannot be resolved even after fallback
        if (!file.exists()) {
            if (parentDir != null && parentDir.exists()) {
                file = parentDir;
            } else {
                return;
            }
        }

        try {
            OsActions.revealInFileManager(file);
        } catch (Exception e) {
            // AWT Desktop integration fallback in case native platform action fails
            try {
                if (Desktop.isDesktopSupported()) {
                    File targetDir = file.isDirectory() ? file : file.getParentFile();
                    if (targetDir != null && targetDir.exists()) {
                        Desktop.getDesktop().open(targetDir);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Copies the YouTube URL of the given entry to the system clipboard.
     * 
     * @param entry - The conversion entry whose URL should be copied
     */
    public void copyUrl(ConversionEntry entry) {
        if (entry == null)
            return;
        String url = entry.getYoutubeUrl();
        if (url == null || url.isBlank())
            return;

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
        if (controller == null || entry == null)
            return;
        controller.removeFromHistory(Collections.singletonList(entry));
    }

    /**
     * Removes multiple entries from the conversion history.
     * 
     * @param entries - The list of conversion entries to be removed from history
     */
    public void removeFromHistory(List<ConversionEntry> entries) {
        if (controller == null || entries == null || entries.isEmpty())
            return;
        controller.removeFromHistory(new ArrayList<>(entries));
    }

    /**
     * Deletes the converted files associated with the given entries after user
     * confirmation.
     * 
     * @param selectedItems - The list of conversion entries whose files should be
     *                      deleted
     * @param count         - The number of files to be deleted
     */
    public void deleteFiles(List<ConversionEntry> selectedItems, int count) {
        if (controller == null || selectedItems == null || selectedItems.isEmpty())
            return;

        Stage owner = resolveOwner();

        // if the file no longer exists, inform the user and remove from history
        if (selectedItems.size() == 1) {
            ConversionEntry single = selectedItems.get(0);
            String singlePath = single.getFilePath();
            if (singlePath != null && !singlePath.isBlank() && !isFilePresent(single)) {
                FileNotFoundDialog.showForDelete(owner,
                        () -> removeFromHistory(Collections.singletonList(single)),
                        centerDialogFunction);
                return;
            }
        }

        List<ConversionEntry> safeItemsToDelete = new ArrayList<>();

        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            List<String> lockedFilesNames = new ArrayList<>();

            // Clear JVM handles before test to avoid false-positives
            System.gc();

            for (ConversionEntry entry : selectedItems) {
                if (entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
                    File f = new File(entry.getFilePath());

                    // FALLBACK FOR ENCODING/SPECIAL CHARACTERS BUG based on the title
                    if (!f.exists()) {
                        f = controller.resolveRealFileFallback(f, entry.getTitle());
                    }

                    if (f.exists() && f.isFile()) {
                        boolean lockDetected = false;

                        // Request exclusive OS-level Channel Lock using 'rw' mode
                        try (RandomAccessFile raf = new RandomAccessFile(f, "rw");
                                FileChannel channel = raf.getChannel()) {

                            try (FileLock lock = channel.tryLock()) {
                                if (lock == null) {
                                    lockDetected = true;
                                }
                            }
                        } catch (Exception ex) {
                            lockDetected = true;
                        }

                        // Rename test (NTFS strict rule validation)
                        if (!lockDetected) {
                            File testBak = new File(f.getParentFile(),
                                    "locktest_" + System.currentTimeMillis() + "_" + f.getName());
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
                safeItemsToDelete.add(entry);
            }

            // If any active file is locked, abort flow and show warning dialog
            if (!lockedFilesNames.isEmpty()) {

                FileLockedDialog.showLockedWarning(owner, lockedFilesNames, centerDialogFunction);
                return;
            }
        } else {
            safeItemsToDelete.addAll(selectedItems);
        }

        // Standard sequence
        int safeCount = count > 0 ? count : safeItemsToDelete.size();
        if (ConfirmationDialog.confirmDelete(owner, safeCount, centerDialogFunction)) {
            controller.deleteEntries(new ArrayList<>(safeItemsToDelete));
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
            if (s != null)
                return s;
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Provides a fallback download directory for the given conversion entry.
     * 
     * @param entry - The conversion entry for which to determine the fallback
     *              directory
     * @return The fallback download directory path
     */
    @SuppressWarnings("unused")
    private String fallbackDownloadDirectory(ConversionEntry entry) {
        // Kept as utility in case you move "retry" later.
        if (entry != null && entry.getFilePath() != null) {
            File parent = new File(entry.getFilePath()).getParentFile();
            if (parent != null)
                return parent.getAbsolutePath();
        }
        return AppConfig.DEFAULT_DOWNLOAD_DIR;
    }

    /**
     * Resolves the directory to be used for retrying a conversion.
     * 
     * @param entry      - The conversion entry for which to determine the retry
     *                   directory
     * @param defaultDir - The default directory to use if the entry's directory is
     *                   not available
     * @return The resolved retry directory path
     */
    public String resolveRetryDirectory(ConversionEntry entry, String defaultDir) {
        String dir = (defaultDir != null && !defaultDir.isBlank()) ? defaultDir : "downloads";
        if (entry == null)
            return dir;

        try {
            String path = entry.getFilePath();
            if (path == null || path.isBlank())
                return dir;

            File f = new File(path);
            File parent = f.getParentFile();
            if (parent != null && parent.exists())
                return parent.getAbsolutePath();
        } catch (Exception ignored) {
        }

        return dir;
    }

    /**
     * Prepares a conversion entry for retry by resetting its state and metadata.
     * 
     * @param entry        - The conversion entry to be prepared for retry
     * @param loadingTitle - The title to display while loading, or null to use the
     *                     default
     */
    public void prepareEntryForRetry(ConversionEntry entry, String loadingTitle) {
        if (entry == null)
            return;

        entry.setProgress(0.0);
        entry.setCompleted(false);
        entry.setTitle(loadingTitle != null ? loadingTitle : "Loading...");
        entry.setThumbnail(null);
    }

    /**
     * Validates if retry can proceed or if target file is currently locked by
     * another process.
     * 
     * @param entry - The conversion entry to check for retry eligibility
     * @return true if retry can proceed, false if the file is locked or entry is
     *         invalid
     */
    public boolean canRetryConversion(ConversionEntry entry) {
        if (entry == null)
            return false;
        if (!System.getProperty("os.name").toLowerCase().contains("win"))
            return true;

        String path = entry.getFilePath();
        if (path == null || path.isBlank())
            return true;

        File f = new File(path);
        if (!f.exists() && controller != null) {
            f = controller.resolveRealFileFallback(f, entry.getTitle());
        }
        if (!f.exists() || !f.isFile())
            return true;

        boolean lockDetected = false;
        try (RandomAccessFile raf = new RandomAccessFile(f, "rw");
                FileChannel channel = raf.getChannel()) {
            try (FileLock lock = channel.tryLock()) {
                if (lock == null) {
                    lockDetected = true;
                }
            }
        } catch (Exception ex) {
            lockDetected = true;
        }

        if (!lockDetected) {
            File testBak = new File(f.getParentFile(), "locktest_" + System.currentTimeMillis() + "_" + f.getName());
            if (f.renameTo(testBak)) {
                testBak.renameTo(f);
            } else {
                lockDetected = true;
            }
        }

        if (lockDetected) {
            Stage owner = resolveOwner();
            FileLockedDialog.showLockedWarning(owner, List.of(f.getName()), centerDialogFunction);
            return false;
        }
        return true;
    }

    /**
     * Retries the conversion for the given entry using the specified download
     * directory.
     * 
     * @param entry             - The conversion entry to retry
     * @param downloadDirectory - The directory to use for the retry operation
     */
    public void retryConversion(ConversionEntry entry, String downloadDirectory) {
        if (controller == null || entry == null)
            return;
        controller.retryConversion(entry, downloadDirectory);
    }

    /**
     * Checks whether the physical file of a conversion entry exists on disk.
     *
     * @param entry - The conversion entry to check
     * @return true if the file exists and is a regular file
     */
    private boolean isFilePresent(ConversionEntry entry) {
        if (entry == null)
            return false;
        String path = entry.getFilePath();
        if (path == null || path.isBlank())
            return false;
        File f = new File(path);
        if (!f.exists() && System.getProperty("os.name").toLowerCase().contains("win") && controller != null) {
            File fallback = controller.resolveRealFileFallback(f, entry.getTitle());
            if (fallback != null && fallback.exists() && fallback.isFile())
                return true;
        }
        return f.exists() && f.isFile();
    }

    /**
     * Verifies that the file for an entry is present on disk.
     * If not, shows a {@link FileNotFoundDialog} with remove/retry options and
     * returns false.
     *
     * @param entry    - The conversion entry to check
     * @param onRemove - Callback to execute when the user chooses "Remove from
     *                 history"
     * @param onRetry  - Callback to execute when the user chooses "Retry
     *                 conversion"
     * @return true if the file exists, false if it is missing (dialog shown)
     */
    public boolean checkFilePresence(ConversionEntry entry, Runnable onRemove, Runnable onRetry) {
        if (entry == null)
            return false;
        String path = entry.getFilePath();
        if (path == null || path.isBlank())
            return false;
        if (isFilePresent(entry))
            return true;
        Stage owner = resolveOwner();
        FileNotFoundDialog.showForAction(owner, onRemove, onRetry, centerDialogFunction);
        return false;
    }

    /**
     * Checks whether metadata editing can start. On Windows and macOS, warns if the
     * media file is in use.
     *
     * @param entry - The conversion entry to check for metadata editing eligibility
     * @return true if metadata editing can proceed, false if the file is locked or
     *         entry is invalid
     */
    public boolean canEditMetadata(ConversionEntry entry) {
        if (entry == null)
            return false;
        String os = System.getProperty("os.name").toLowerCase();
        if (!os.contains("win") && !os.contains("mac"))
            return true;

        String path = entry.getFilePath();
        if (path == null || path.isBlank())
            return true;

        File f = new File(path);
        if (!f.exists() && controller != null) {
            f = controller.resolveRealFileFallback(f, entry.getTitle());
            if (f != null && f.exists()) {
                entry.setFilePath(f.getAbsolutePath());
            }
        }
        if (!f.exists() || !f.isFile())
            return true;

        if (MediaFileHelper.isLockedOnWindowsMac(f)) {
            Stage owner = resolveOwner();
            FileLockedDialog.showLockedWarning(owner, List.of(f.getName()), centerDialogFunction);
            return false;
        }
        return true;
    }
}