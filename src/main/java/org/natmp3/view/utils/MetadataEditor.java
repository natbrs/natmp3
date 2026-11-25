package org.natmp3.view.utils;

import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;

import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/*
 * InlineMetadataEditor class transforms a Label into a TextField on double-click and confirms with Enter/blur.
 */
public final class MetadataEditor {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private MetadataEditor() {
    }

    /**
     * Makes a Label editable by transforming it into a TextField on double-click.
     * The new value is committed when the user presses Enter or when the TextField
     * loses focus.
     * 
     * @param label        - The Label to make editable
     * @param currentValue - Supplier providing the current value of the Label
     * @param onCommit     - Consumer to handle the committed value
     */
    public static void makeEditable(Label label, Supplier<String> currentValue, Consumer<String> onCommit) {
        makeEditableInternal(label, currentValue, onCommit, null);
    }

    /**
     * Same as makeEditable, but restricts input to numeric characters.
     */
    public static void makeEditableNumeric(Label label, Supplier<String> currentValue, Consumer<String> onCommit) {
        UnaryOperator<TextFormatter.Change> digitsOnly = change -> change.getControlNewText().matches("\\d*") ? change
                : null;
        makeEditableInternal(label, currentValue, onCommit, digitsOnly);
    }

    /**
     * Internal method to handle the editable behavior of a Label, transforming it
     * into a TextField on double-click.
     * 
     * @param label        - The Label to make editable
     * @param currentValue - Supplier providing the current value of the Label
     * @param onCommit     - Consumer to handle the committed value
     * @param filter       - Optional filter for the TextField input
     */
    private static void makeEditableInternal(
            Label label,
            Supplier<String> currentValue,
            Consumer<String> onCommit,
            UnaryOperator<TextFormatter.Change> filter) {
        label.setOnMouseClicked(ev -> {
            if (ev.getClickCount() == 2 && label.getParent() instanceof Pane parent) {
                String initial = currentValue.get();
                TextField tf = new TextField(initial != null ? initial : "");
                if (filter != null) {
                    tf.setTextFormatter(new TextFormatter<>(filter));
                }
                double locked = label.getWidth() > 1 ? label.getWidth() : label.getMaxWidth();
                if (locked <= 1 || locked == Double.MAX_VALUE) {
                    locked = 80;
                }
                tf.setMinWidth(0);
                tf.setPrefWidth(locked);
                tf.setMaxWidth(locked);
                int idx = parent.getChildren().indexOf(label);
                parent.getChildren().set(idx, tf);
                tf.requestFocus();
                tf.selectAll();
                Runnable commit = () -> {
                    if (tf.getParent() != parent)
                        return;
                    String newVal = tf.getText();
                    onCommit.accept(newVal);
                    String finalValue = currentValue.get();
                    label.setText(finalValue != null ? finalValue : "");
                    parent.getChildren().set(idx, label);
                };
                Runnable cancel = () -> {
                    if (tf.getParent() != parent)
                        return;
                    parent.getChildren().set(idx, label);
                };
                tf.setOnAction(e -> commit.run());
                tf.focusedProperty().addListener((o, oldV, newV) -> {
                    if (!newV)
                        commit.run();
                });
                tf.setOnKeyPressed(e -> {
                    if (e.getCode() == KeyCode.ESCAPE) {
                        cancel.run();
                    }
                });
            }
        });
    }
}