package com.example.view.dialogs;

import com.example.config.LanguageConfig;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;

import java.util.ResourceBundle;

/*
 * PlaylistDialog asks whether to convert all items from a playlist or just the current one.
 */
public final class PlaylistDialog {

        /**
         * Private constructor to prevent instantiation.
         */
        private PlaylistDialog() {}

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
         * @param owner - Parent stage (can be null)
         * @param isVideoFormat - true for video, false for audio
         * @return Result.ALL, Result.ONE or Result.CANCEL
        */
        public static Result show(Stage owner, boolean isVideoFormat) {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();
                String title   = msg.containsKey("playlist.dialog.title")
                        ? msg.getString("playlist.dialog.title")
                        : "Playlist detected";
                String header  = msg.containsKey("playlist.dialog.header")
                        ? msg.getString("playlist.dialog.header")
                        : "This is a playlist.";
                String content = msg.containsKey(
                        isVideoFormat ? "playlist.dialog.content.video"
                                : "playlist.dialog.content.audio")
                ? msg.getString(isVideoFormat
                        ? "playlist.dialog.content.video"
                        : "playlist.dialog.content.audio")
                : (isVideoFormat
                        ? "Do you want to convert ALL videos in the playlist or just the current one?"
                        : "Do you want to convert ALL tracks in the playlist or just the current one?");

                String allText = msg.containsKey(
                        isVideoFormat ? "playlist.dialog.all_videos"
                                : "playlist.dialog.all_tracks")
                ? msg.getString(isVideoFormat
                        ? "playlist.dialog.all_videos"
                        : "playlist.dialog.all_tracks")
                : (isVideoFormat ? "All videos" : "All tracks");

                String oneText = msg.containsKey(
                        isVideoFormat ? "playlist.dialog.one_video"
                                : "playlist.dialog.one_track")
                ? msg.getString(isVideoFormat
                        ? "playlist.dialog.one_video"
                        : "playlist.dialog.one_track")
                : (isVideoFormat ? "Just this video" : "Just this track");

                String cancelText = msg.containsKey("playlist.dialog.cancel")
                        ? msg.getString("playlist.dialog.cancel")
                        : "Cancel";

                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                confirm.setTitle(title);
                confirm.setHeaderText(header);
                confirm.setContentText(content);

                ButtonType allBtn    = new ButtonType(allText, ButtonBar.ButtonData.YES);
                ButtonType oneBtn    = new ButtonType(oneText, ButtonBar.ButtonData.NO);
                ButtonType cancelBtn = new ButtonType(cancelText, ButtonBar.ButtonData.CANCEL_CLOSE);
                confirm.getButtonTypes().setAll(allBtn, oneBtn, cancelBtn);

                if (owner != null) {
                confirm.initOwner(owner);
                }

                ButtonType result = confirm.showAndWait().orElse(cancelBtn);
                if (result == allBtn) return Result.ALL;
                if (result == oneBtn) return Result.ONE;
                return Result.CANCEL;
        }
}