package com.example.view.utils;

import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;

import java.util.function.Consumer;
import java.util.function.Supplier;

/*
 * InlineMetadataEditor: transforma um Label em TextField no duplo clique e confirma com Enter/blur.
 */
public final class MetadataEditor {
    private MetadataEditor() {}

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

                tf.setOnAction(e -> commit.run());     // Enter
                tf.focusedProperty().addListener((o, oldV, newV) -> { if (!newV) commit.run(); });
                tf.setOnKeyPressed(e -> {
                    switch (e.getCode()) {
                        case ESCAPE -> cancel.run();
                        default -> {}
                    }
                });
            }
        });
    }
}