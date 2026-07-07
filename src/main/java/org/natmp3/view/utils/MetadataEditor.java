package org.natmp3.view.utils;

import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;

import java.util.function.Consumer;
import java.util.function.Supplier;

/*
 * InlineMetadataEditor: transforms a Label into a TextField on double-click and confirms with Enter/blur.
 */
public final class MetadataEditor {
    private MetadataEditor() {}

    /**
     * Makes a Label editable by transforming it into a TextField on double-click.
     * The new value is committed when the user presses Enter or when the TextField loses focus.
     * 
     * @param label - The Label to make editable
     * @param currentValue - Supplier providing the current value of the Label
     * @param onCommit - Consumer to handle the committed value
     */
    public static void makeEditable(Label label, Supplier<String> currentValue, Consumer<String> onCommit) {
        label.setOnMouseClicked(ev -> {
            if (ev.getClickCount() == 2 && label.getParent() instanceof Pane parent) {
                String initial = currentValue.get();
                TextField tf = new TextField(initial != null ? initial : "");
                tf.setMinWidth(label.getWidth() > 80 ? label.getWidth() : 80);
                int idx = parent.getChildren().indexOf(label);
                parent.getChildren().set(idx, tf);
                tf.requestFocus();
                tf.selectAll();

                Runnable commit = () -> {
                    String newVal = tf.getText();
                    onCommit.accept(newVal);
                    label.setText(newVal);
                    parent.getChildren().set(idx, label);
                };
                Runnable cancel = () -> parent.getChildren().set(idx, label);

                tf.setOnAction(e -> commit.run());
                tf.focusedProperty().addListener((o, oldV, newV) -> { if (!newV) commit.run(); });
                tf.setOnKeyPressed(e -> {
                    if (e.getCode() == KeyCode.ESCAPE) {
                        cancel.run();
                    }
                });
            }
        });
    }
}