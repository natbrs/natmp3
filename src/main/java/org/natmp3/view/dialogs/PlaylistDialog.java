package org.natmp3.view.dialogs;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;

import java.util.ResourceBundle;

import org.natmp3.config.LanguageConfig;

/*
 * PlaylistDialog asks whether to convert all items from a playlist or just the current one.
 */
public final class PlaylistDialog {

        /**
         * Private constructor to prevent instantiation.
         */
        private PlaylistDialog() {
        }

        /**
         * Result enum for the playlist dialog choices.
         */
        public enum Result {
                ALL,
                ONE,
                CANCEL
        }

        /**
         * Shows the playlist dialog.
         *
         * @param owner         - Parent stage (can be null)
         * @param isVideoFormat - true for video, false for audio
         * @return Result.ALL, Result.ONE or Result.CANCEL
         */
        public static Result show(Stage owner, boolean isVideoFormat) {
                ResourceBundle msg = LanguageConfig.getInstance().getResources();
                String title = msg.containsKey("playlist.dialog.title")
                                ? msg.getString("playlist.dialog.title")
                                : msg.getString("playlist.dialog.fallback.title");
                String header = msg.containsKey("playlist.dialog.header")
                                ? msg.getString("playlist.dialog.header")
                                : msg.getString("playlist.dialog.fallback.header");
                String content = msg.containsKey(
                                isVideoFormat ? "playlist.dialog.content.video"
                                                : "playlist.dialog.content.audio")
                                                                ? msg.getString(isVideoFormat
                                                                                ? "playlist.dialog.content.video"
                                                                                : "playlist.dialog.content.audio")
                                                                : (isVideoFormat
                                                                                ? msg.getString("playlist.dialog.fallback.content.video")
                                                                                : msg.getString("playlist.dialog.fallback.content.audio"));

                String allText = msg.containsKey(
                                isVideoFormat ? "playlist.dialog.all_videos"
                                                : "playlist.dialog.all_tracks")
                                                                ? msg.getString(isVideoFormat
                                                                                ? "playlist.dialog.all_videos"
                                                                                : "playlist.dialog.all_tracks")
                                                                : (isVideoFormat
                                                                                ? msg.getString("playlist.dialog.fallback.all_videos")
                                                                                : msg.getString("playlist.dialog.fallback.all_tracks"));

                String oneText = msg.containsKey(
                                isVideoFormat ? "playlist.dialog.one_video"
                                                : "playlist.dialog.one_track")
                                                                ? msg.getString(isVideoFormat
                                                                                ? "playlist.dialog.one_video"
                                                                                : "playlist.dialog.one_track")
                                                                : (isVideoFormat
                                                                                ? msg.getString("playlist.dialog.fallback.one_video")
                                                                                : msg.getString("playlist.dialog.fallback.one_track"));

                String cancelText = msg.containsKey("playlist.dialog.cancel")
                                ? msg.getString("playlist.dialog.cancel")
                                : msg.getString("playlist.dialog.fallback.cancel");

                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                confirm.setTitle(title);
                confirm.setHeaderText(header);
                confirm.setContentText(content);

                ButtonType allBtn = new ButtonType(allText, ButtonBar.ButtonData.YES);
                ButtonType oneBtn = new ButtonType(oneText, ButtonBar.ButtonData.NO);
                ButtonType cancelBtn = new ButtonType(cancelText, ButtonBar.ButtonData.CANCEL_CLOSE);
                confirm.getButtonTypes().setAll(allBtn, oneBtn, cancelBtn);

                if (owner != null) {
                        confirm.initOwner(owner);
                }

                ButtonType result = confirm.showAndWait().orElse(cancelBtn);
                if (result == allBtn)
                        return Result.ALL;
                if (result == oneBtn)
                        return Result.ONE;
                return Result.CANCEL;
        }
}