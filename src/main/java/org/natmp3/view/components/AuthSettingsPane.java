package org.natmp3.view.components;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.function.Consumer;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.AuthSetupController;
import org.natmp3.controller.services.preferences.BrowserPickerController;
import org.natmp3.controller.services.preferences.AuthSetupController.LinkOutcome;
import org.natmp3.model.BrowserSpec;
import org.natmp3.view.dialogs.AuthDialog;
import org.natmp3.view.dialogs.BrowserPickerDialog;
import org.natmp3.view.dialogs.ChromiumWarningDialog;
import org.natmp3.view.dialogs.ManualCookieDialog;

import javafx.application.Platform;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Authentication tab of the preferences dialog. It renders one row per platform
 * (label, button
 * showing the linked browser and status icon) and forwards the user's actions
 * to the
 * {@link AuthSetupController}.
 */
public class AuthSettingsPane {

    private enum AuthStatus {
        NONE, LOADING, AUTHENTICATED, UNKNOWN
    }

    /**
     * The widgets of a platform row and the status currently shown.
     */
    private static final class Row {
        final Label platformLabel = new Label();
        final Button trigger = new Button();
        final Label triggerText = new Label();
        final StackPane statusIcon;
        final FontIcon checkIcon = new FontIcon("fas-check-circle");
        final ProgressIndicator loadingIndicator = new ProgressIndicator();
        final Tooltip statusTooltip = new Tooltip();
        AuthStatus status = AuthStatus.NONE;
        String statusDetail;

        Row() {
            statusIcon = new StackPane(checkIcon, loadingIndicator);
            Tooltip.install(statusIcon, statusTooltip);
        }
    }

    private final Stage parentStage;
    private final AuthSetupController controller;
    private final Map<String, Row> rows = new LinkedHashMap<>();

    private Label titleLabel;
    private Label descriptionLabel;
    private int busyCount;
    private Consumer<Boolean> busyListener = busy -> {
    };
    private Timeline sessionChecks;
    private boolean active;

    /**
     * Creates the pane.
     * 
     * @param parentStage - The stage used as owner of the dialogs when the pane is
     *                    not yet attached
     * @param controller  - Controller holding the authentication state
     */
    public AuthSettingsPane(Stage parentStage, AuthSetupController controller) {
        this.parentStage = parentStage;
        this.controller = controller;
    }

    /**
     * Registers a listener notified when a verification starts (true) or all
     * verifications finish (false).
     * 
     * @param listener - The busy-state listener
     */
    public void setBusyListener(Consumer<Boolean> listener) {
        this.busyListener = listener != null ? listener : busy -> {
        };
    }

    /**
     * Builds the pane and starts checking the sessions of the platforms already
     * linked.
     * 
     * @return The scrollable authentication tab content
     */
    public ScrollPane build() {
        active = true;
        ResourceBundle msg = messages();
        titleLabel = new Label(msg.getString("preferences.tab.auth"));
        descriptionLabel = new Label(msg.getString("preferences.auth.description"));
        descriptionLabel.setWrapText(true);

        VBox rowsBox = new VBox(8);
        for (String key : controller.platformKeys()) {
            Row row = buildRow(key);
            rows.put(key, row);
            rowsBox.getChildren().add(rowLayout(row));
        }

        VBox box = new VBox(10, descriptionLabel, rowsBox);
        box.getStyleClass().add("settings-box");
        box.setPadding(new Insets(24, 24, 24, 24));
        var css = AuthSettingsPane.class.getResource("/styles/auth-picker.css");
        if (css != null) {
            box.getStylesheets().add(css.toExternalForm());
        }

        ScrollPane scroll = new ScrollPane(box);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPannable(true);

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            titleLabel.setText(newRes.getString("preferences.tab.auth"));
            descriptionLabel.setText(newRes.getString("preferences.auth.description"));
            refresh();
        });

        refresh();
        validateLinkedSessions();
        sessionChecks = new Timeline(new KeyFrame(Duration.seconds(60), event -> checkLinkedSessions()));
        sessionChecks.setCycleCount(Timeline.INDEFINITE);
        sessionChecks.play();
        return scroll;
    }

    /**
     * Stops the session checks and marks the pane as inactive.
     */
    public void stop() {
        active = false;
        if (sessionChecks != null)
            sessionChecks.stop();
    }

    /**
     * Re-renders every row from the controller state (button texts and status
     * icons).
     */
    public void refresh() {
        ResourceBundle msg = messages();
        rows.forEach((key, row) -> {
            row.platformLabel.setText(AuthDialog.platformLabelFor(key, msg));
            updateTrigger(key, row, msg);
            if (!controller.isLinked(key) && !controller.isLinking(key)) {
                setStatus(row, AuthStatus.NONE);
            } else {
                updateStatusTooltip(row);
            }
        });
    }

    /**
     * Moves the keyboard focus to the button of a platform.
     * 
     * @param platformKey - The platform key
     */
    public void focusPlatform(String platformKey) {
        Row row = rows.get(platformKey);
        if (row != null) {
            row.trigger.requestFocus();
        }
    }

    /**
     * Builds a new row for the specified platform key.
     * 
     * @param key - The platform key
     * @return The newly created Row instance
     */
    private Row buildRow(String key) {
        Row row = new Row();
        row.platformLabel.setMinWidth(110);

        row.triggerText.setTextOverrun(OverrunStyle.ELLIPSIS);
        row.triggerText.setMaxWidth(Double.MAX_VALUE);
        row.triggerText.getStyleClass().add("auth-browser-trigger-text");
        HBox.setHgrow(row.triggerText, Priority.ALWAYS);
        HBox graphic = new HBox(6, row.triggerText, new FontIcon("fas-chevron-down"));
        graphic.setAlignment(Pos.CENTER_LEFT);
        graphic.setPrefWidth(178);
        row.trigger.setGraphic(graphic);
        row.trigger.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        row.trigger.getStyleClass().add("auth-browser-trigger");
        row.trigger.setOnAction(e -> openPicker(key));

        row.statusIcon.setMinSize(16, 16);
        row.statusIcon.setPrefSize(16, 16);
        row.statusIcon.setMaxSize(16, 16);
        row.statusIcon.getStyleClass().add("preferences-status-icon");
        setStatus(row, AuthStatus.NONE);
        return row;
    }

    /**
     * Creates a horizontal layout container for the given row, arranging the
     * platform label, trigger button, and status icon.
     * 
     * @param row - The row to be laid out
     * @return The HBox layout containing the row elements
     */
    private HBox rowLayout(Row row) {
        HBox layout = new HBox(10, row.platformLabel, row.trigger, row.statusIcon);
        layout.getStyleClass().add("setup-status-row");
        layout.setAlignment(Pos.CENTER_LEFT);
        return layout;
    }

    /**
     * Updates the trigger button text and tooltip for the specified row based on
     * the current authentication status.
     * 
     * @param key - The platform key
     * @param row - The row to be updated
     * @param msg - The resource bundle containing localized messages
     */
    private void updateTrigger(String key, Row row, ResourceBundle msg) {
        String value = controller.browserFor(key);
        boolean linked = controller.isLinked(key);
        row.triggerText.setText(linked
                ? AuthDialog.browserLabelFromValue(value, msg)
                : msg.getString("preferences.auth.picker.placeholder"));
        row.triggerText.getStyleClass().remove("placeholder");
        if (!linked) {
            row.triggerText.getStyleClass().add("placeholder");
        }
        String customPath = linked && BrowserSpec.isCustom(value)
                ? BrowserSpec.profilePath(value).map(Path::toString).orElse(value)
                : null;
        row.trigger.setTooltip(customPath != null ? new Tooltip(customPath) : null);
    }

    /**
     * Opens the browser picker dialog for the specified platform key.
     * 
     * @param key - The platform key for which to open the browser picker dialog
     */
    private void openPicker(String key) {
        Row row = rows.get(key);
        BrowserPickerController picker = controller.newPicker(key);
        new BrowserPickerDialog(ownerStage(row), AuthDialog.platformLabelFor(key, messages()), picker).showAndWait();

        BrowserPickerController.Decision decision = picker.decision();
        switch (decision.action()) {
            case UNLINK -> controller.unlink(key);
            case SAVE -> startLink(key, decision.browserValue());
            case CANCEL -> {
            }
        }
        // Removing a custom browser may have unlinked other platforms too
        refresh();
    }

    /**
     * Initiates the linking process for the specified platform key and browser
     * value.
     * 
     * @param key          - The platform key to link
     * @param browserValue - The browser value to link with the platform
     */
    private void startLink(String key, String browserValue) {
        Row row = rows.get(key);
        AuthStatus before = row.status == AuthStatus.LOADING
                ? (controller.isLinked(key) ? AuthStatus.UNKNOWN : AuthStatus.NONE)
                : row.status;
        beginBusy(row);
        controller.link(key, browserValue).whenComplete((outcome, error) -> Platform
                .runLater(() -> onLinkFinished(key, browserValue, before, outcome, error)));
    }

    /**
     * Handles the completion of the linking process for a platform key and browser
     * value.
     * 
     * @param key          - The platform key that was linked
     * @param browserValue - The browser value that was linked
     * @param before       - The authentication status before the linking attempt
     * @param outcome      - The outcome of the linking attempt
     * @param error        - Any error that occurred during the linking attempt
     */
    private void onLinkFinished(String key, String browserValue, AuthStatus before, LinkOutcome outcome,
            Throwable error) {
        Row row = rows.get(key);
        endBusy(row);

        LinkOutcome result = error != null || outcome == null
                ? new LinkOutcome(AuthSetupController.LinkStatus.FAILED, error != null ? error.getMessage() : null)
                : outcome;
        ResourceBundle msg = messages();
        String platformLabel = AuthDialog.platformLabelFor(key, msg);
        String browserLabel = AuthDialog.browserLabelFromValue(browserValue, msg);

        switch (result.status()) {
            case AUTHENTICATED -> {
                updateTrigger(key, row, msg);
                setStatus(row, AuthStatus.AUTHENTICATED);
                AuthDialog.showAuthSuccessDialog(platformLabel, browserValue);
            }
            case CANCELLED -> restoreStatus(key, row, before);
            case MANUAL_COOKIES_REQUIRED -> promptManualCookies(key, browserValue, browserLabel, before);
            case INVALID_COOKIES -> {
                restoreStatus(key, row, before);
                AuthDialog.showAuthFailedDialog(platformLabel, browserLabel,
                        result.message() != null ? result.message()
                                : msg.getString("dialog.auth_failed.no_session").replace("{0}", platformLabel));
            }
            case FAILED -> {
                restoreStatus(key, row, before);
                String details = result.message() != null && !result.message().isBlank()
                        ? result.message()
                        : msg.getString("dialog.auth_failed.details");
                AuthDialog.showAuthFailedDialog(platformLabel, browserLabel, details);
            }
        }
    }

    /**
     * Chromium browsers on Windows protect their cookies, so the user may paste
     * them manually.
     */
    private void promptManualCookies(String key, String browserValue, String browserLabel, AuthStatus before) {
        Row row = rows.get(key);
        setStatus(row, AuthStatus.LOADING);
        Stage owner = ownerStage(row);

        Optional<String> cookies = Optional.empty();
        if (ChromiumWarningDialog.show(owner, browserLabel, null) == ChromiumWarningDialog.Choice.INSERT_COOKIES) {
            cookies = ManualCookieDialog.show(owner).filter(content -> !content.isBlank());
        }
        if (cookies.isEmpty()) {
            restoreStatus(key, row, before);
            return;
        }

        beginBusy(row);
        controller.submitManualCookies(key, browserValue, cookies.get()).whenComplete((outcome, error) -> Platform
                .runLater(() -> onLinkFinished(key, browserValue, before, outcome, error)));
    }

    /**
     * Validates all currently linked platform sessions and updates the UI
     * accordingly.
     */
    private void validateLinkedSessions() {
        rows.forEach((key, row) -> {
            if (controller.isLinked(key)) {
                setStatus(row, AuthStatus.LOADING);
            }
        });
        checkLinkedSessions();
    }

    /**
     * Checks the validity of all linked sessions and updates the UI accordingly.
     */
    private void checkLinkedSessions() {
        controller.validateLinkedSessions(validation -> Platform.runLater(() -> {
            if (!active)
                return;
            Row row = rows.get(validation.platformKey());
            if (row != null && controller.isCurrentSessionValidation(validation)) {
                setStatus(row, validation.result().authenticated() ? AuthStatus.AUTHENTICATED : AuthStatus.UNKNOWN);
                if (!validation.result().authenticated()) {
                    row.statusDetail = validation.result().message();
                    updateStatusTooltip(row);
                }
            }
        }), loggedOut -> Platform.runLater(() -> {
            if (!active)
                return;
            if (controller.isLinked(loggedOut.platformKey()) || controller.isLinking(loggedOut.platformKey())) {
                return;
            }
            refresh();
            ResourceBundle msg = messages();
            AuthDialog.showAuthFailedDialog(AuthDialog.platformLabelFor(loggedOut.platformKey(), msg),
                    AuthDialog.browserLabelFromValue(loggedOut.browser(), msg), loggedOut.message());
        }));
    }

    /**
     * Restores the authentication status of a platform row to its previous state.
     * 
     * @param key    - The platform key whose authentication status is being
     *               restored
     * @param row    - The UI row corresponding to the platform key
     * @param before - The authentication status before the change
     */
    private void restoreStatus(String key, Row row, AuthStatus before) {
        setStatus(row, controller.isLinked(key) ? before : AuthStatus.NONE);
    }

    /**
     * Begins a busy state for the given row, disabling its trigger and showing a
     * loading indicator.
     * 
     * @param row - The UI row to set as busy
     */
    private void beginBusy(Row row) {
        row.trigger.setDisable(true);
        setStatus(row, AuthStatus.LOADING);
        if (busyCount++ == 0) {
            busyListener.accept(true);
        }
    }

    /**
     * Ends the busy state for the given row, re-enabling its trigger and hiding the
     * loading indicator.
     * 
     * @param row - The UI row to set as not busy
     */
    private void endBusy(Row row) {
        row.trigger.setDisable(false);
        if (--busyCount == 0) {
            busyListener.accept(false);
        }
    }

    /**
     * Returns the owner stage for the given row, or the parent stage if the row's
     * stage is not available.
     * 
     * @param row - The UI row whose owner stage is being determined
     * @return The owner stage for the given row, or the parent stage if not
     *         available
     */
    private Stage ownerStage(Row row) {
        if (row != null && row.trigger.getScene() != null
                && row.trigger.getScene().getWindow() instanceof Stage stage) {
            return stage;
        }
        return parentStage;
    }

    /**
     * Retrieves the resource bundle containing localized messages.
     * 
     * @return The resource bundle for localized messages
     */
    private ResourceBundle messages() {
        return LanguageConfig.getInstance().getResources();
    }

    /**
     * Sets the authentication status for the given row, updating its UI elements
     * accordingly.
     * 
     * @param row    - The UI row whose status is being updated
     * @param status - The new authentication status to set
     */
    private void setStatus(Row row, AuthStatus status) {
        row.status = status;
        row.statusDetail = null;
        updateStatusTooltip(row);
        boolean visible = status != AuthStatus.NONE;
        row.statusIcon.setVisible(visible);
        row.statusIcon.setManaged(visible);
        row.checkIcon.getStyleClass().removeIf(style -> style.startsWith("status-"));
        boolean authenticated = status == AuthStatus.AUTHENTICATED;
        boolean unknown = status == AuthStatus.UNKNOWN;
        boolean loading = status == AuthStatus.LOADING;
        row.checkIcon.setVisible(authenticated || unknown);
        row.checkIcon.setManaged(authenticated || unknown);
        row.loadingIndicator.setVisible(loading);
        row.loadingIndicator.setManaged(loading);
        if (authenticated || unknown) {
            row.checkIcon.setIconLiteral(authenticated ? "fas-check-circle" : "fas-question-circle");
            row.checkIcon.setIconColor(Color.web(authenticated ? "#69c779" : "#c99b45"));
            row.checkIcon.getStyleClass().add(authenticated ? "status-ok-icon" : "status-warn-icon");
        }
    }

    /**
     * Updates the tooltip text for the given row based on its current
     * authentication status.
     * 
     * @param row - The UI row whose tooltip is being updated
     */
    private void updateStatusTooltip(Row row) {
        String text = switch (row.status) {
            case NONE -> "";
            case LOADING -> messages().getString("status.loading");
            case AUTHENTICATED -> messages().getString("preferences.auth.status_authenticated");
            case UNKNOWN -> row.statusDetail != null && !row.statusDetail.isBlank()
                    ? row.statusDetail
                    : messages().getString("preferences.auth.status_unknown");
        };
        row.statusTooltip.setText(text);
    }
}