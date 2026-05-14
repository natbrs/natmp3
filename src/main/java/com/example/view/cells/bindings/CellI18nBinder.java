package com.example.view.cells.bindings;

import com.example.config.LanguageConfig;
import javafx.beans.value.ChangeListener;
import javafx.scene.Scene;
import javafx.scene.control.Cell;

import java.util.ResourceBundle;
import java.util.function.Consumer;

/**
 * Binds LanguageConfig ResourceBundle changes to a Cell without polluting the Cell class.
 *
 * - SRP: only i18n binding (does not render, does not call controller)
 * - Lifecycle: auto-unbind when the cell leaves the Scene
 */
public final class CellI18nBinder {

    /**
     * Binds a Cell to LanguageConfig resources and applies bundle changes.
     */
    private CellI18nBinder() {}

    private static final String KEY_RES_LISTENER = "i18n.resListener";
    private static final String KEY_SCENE_LISTENER = "i18n.sceneListener";

    /**
     * Binds a Cell to LanguageConfig resources, applying the provided bundle consumer on changes.
     * 
     * @param cell - The Cell to bind
     * @param applyBundle - Consumer to apply the ResourceBundle
     * @param onChanged - Runnable to execute when the bundle changes
     */
    public static void bind(Cell<?> cell,
                            Consumer<ResourceBundle> applyBundle,
                            Runnable onChanged) {
        if (cell == null || applyBundle == null) return;

        // Avoid duplicate binding (important because cells are reused)
        unbind(cell);

        LanguageConfig lang = LanguageConfig.getInstance();

        // Apply current bundle immediately
        try {
            ResourceBundle current = lang.getResources();
            if (current != null) applyBundle.accept(current);
        } catch (Exception ignored) {}

        ChangeListener<ResourceBundle> resListener = (obs, oldRes, newRes) -> {
            if (newRes == null) return;
            applyBundle.accept(newRes);
            if (onChanged != null) onChanged.run();
        };

        ChangeListener<Scene> sceneListener = (obs, oldScene, newScene) -> {
            if (newScene == null) {
                unbind(cell);
            }
        };

        cell.getProperties().put(KEY_RES_LISTENER, resListener);
        cell.getProperties().put(KEY_SCENE_LISTENER, sceneListener);

        lang.resourcesProperty().addListener(resListener);
        cell.sceneProperty().addListener(sceneListener);
    }

    /**
     * Unbinds the Cell from LanguageConfig resources and removes listeners.
     * 
     * @param cell - The Cell to unbind
     */
    public static void unbind(Cell<?> cell) {
        if (cell == null) return;

        LanguageConfig lang = LanguageConfig.getInstance();

        Object rl = cell.getProperties().remove(KEY_RES_LISTENER);
        if (rl instanceof ChangeListener<?> l) {
            @SuppressWarnings("unchecked")
            ChangeListener<ResourceBundle> cast = (ChangeListener<ResourceBundle>) l;
            try { lang.resourcesProperty().removeListener(cast); } catch (Exception ignored) {}
        }

        Object sl = cell.getProperties().remove(KEY_SCENE_LISTENER);
        if (sl instanceof ChangeListener<?> l) {
            @SuppressWarnings("unchecked")
            ChangeListener<Scene> cast = (ChangeListener<Scene>) l;
            try { cell.sceneProperty().removeListener(cast); } catch (Exception ignored) {}
        }
    }
}