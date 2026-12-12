package org.natmp3.view.components;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.preferences.UpdateMode;
import org.natmp3.controller.services.update.UpdateService;
import org.natmp3.controller.services.update.UpdateService.Release;
import org.natmp3.view.utils.DialogUtils;

import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;

/**
 * A control for managing application updates.
 */
public final class UpdateControl extends HBox {
    private final Stage owner;
    private final PreferencesService preferences;
    private final UpdateService updates = new UpdateService();
    private final Button button = new Button();
    private final ProgressBar progress = new ProgressBar();
    private Task<?> active;
    private Release release;
    private Path downloaded;

    /**
     * Constructs an UpdateControl.
     *
     * @param owner       - The owner stage
     * @param preferences - The preferences service
     */
    public UpdateControl(Stage owner, PreferencesService preferences) {
        this.owner = owner;
        this.preferences = preferences;
        setAlignment(Pos.CENTER_RIGHT);
        setSpacing(6);
        progress.setPrefWidth(80);
        progress.setVisible(false);
        progress.setManaged(false);
        getChildren().addAll(progress, button);
        setVisible(false);
        setManaged(false);
        button.setOnAction(event -> {
            if (downloaded != null)
                openDirectory();
            else if (release != null && active == null)
                download();
        });
        LanguageConfig.getInstance().resourcesProperty().addListener((obs, previous, current) -> updateText());
        preferences.updateModeProperty().addListener((obs, previous, current) -> refresh());
        updateText();
        refresh();
    }

    /**
     * Refreshes the update control, checking for available updates.
     */
    private void refresh() {
        if (active != null)
            active.cancel(true);
        active = null;
        release = null;
        downloaded = null;
        progress.progressProperty().unbind();
        progress.setVisible(false);
        progress.setManaged(false);
        button.setDisable(false);
        setVisible(false);
        setManaged(false);
        if (preferences.getUpdateMode() == UpdateMode.DISABLED)
            return;
        Task<Optional<Release>> task = new Task<>() {
            @Override
            protected Optional<Release> call() throws Exception {
                return updates.check();
            }
        };
        active = task;
        task.setOnSucceeded(event -> {
            if (active != task)
                return;
            active = null;
            task.getValue().ifPresent(found -> {
                release = found;
                setVisible(true);
                setManaged(true);
                updateText();
                if (preferences.getUpdateMode() == UpdateMode.AUTO)
                    download();
            });
        });
        task.setOnFailed(event -> {
            if (active != task)
                return;
            active = null;
            System.err.println("[UpdateControl] Update check failed: " + task.getException());
        });
        start(task, "natmp3-update-check");
    }

    /**
     * Initiates the download of the selected update release.
     */
    private void download() {
        Release selected = release;
        Task<Path> task = new Task<>() {
            @Override
            protected Path call() throws Exception {
                return updates.download(selected, value -> updateProgress(value, 1));
            }
        };
        active = task;
        button.setDisable(true);
        progress.setVisible(true);
        progress.setManaged(true);
        progress.progressProperty().bind(task.progressProperty());
        task.setOnSucceeded(event -> {
            if (active != task)
                return;
            active = null;
            downloaded = task.getValue();
            progress.progressProperty().unbind();
            progress.setVisible(false);
            progress.setManaged(false);
            button.setDisable(false);
            updateText();
            String messageKey = selected.extension().equals("tar.gz") ? "update.ready.portable" : "update.ready.body";
            String body = LanguageConfig.getInstance().getString(messageKey) + "\n\n" + downloaded;
            try {
                if (updates.requiresWindowsUninstall(selected)) {
                    body += "\n\n" + LanguageConfig.getInstance().getString("update.windows.uninstall");
                }
            } catch (IOException e) {
                showAlert(Alert.AlertType.ERROR, "update.error", e.getMessage());
                return;
            }
            showAlert(Alert.AlertType.INFORMATION, "update.ready",
                    body);
        });
        task.setOnFailed(event -> {
            if (active != task)
                return;
            active = null;
            progress.progressProperty().unbind();
            progress.setVisible(false);
            progress.setManaged(false);
            button.setDisable(false);
            showAlert(Alert.AlertType.ERROR, "update.error", task.getException().getMessage());
        });
        start(task, "natmp3-update-download");
    }

    /**
     * Opens the directory containing the downloaded update.
     */
    private void openDirectory() {
        try {
            if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                throw new IOException("Opening folders is not supported");
            }
            Desktop.getDesktop().open(downloaded.getParent().toFile());
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            showAlert(Alert.AlertType.ERROR, "update.error", e.getMessage());
        }
    }

    /**
     * Updates the text of the update button based on the download status.
     */
    private void updateText() {
        button.setText(LanguageConfig.getInstance().getString(downloaded == null ? "update.available" : "update.open"));
    }

    /**
     * Displays an alert dialog with the specified type, title key, and body text.
     *
     * @param type - The type of the alert
     * @param key  - The key for the alert title
     * @param body - The body text of the alert
     */
    private void showAlert(Alert.AlertType type, String key, String body) {
        Alert alert = new Alert(type);
        alert.initOwner(owner);
        alert.setTitle(LanguageConfig.getInstance().getString(key));
        alert.setHeaderText(null);
        alert.setContentText(body);
        DialogUtils.applyTheme(alert);
        alert.show();
    }

    /**
     * Starts the specified task in a new daemon thread with the given name.
     *
     * @param task - The task to start
     * @param name - The name of the thread
     */
    private static void start(Task<?> task, String name) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }
}
