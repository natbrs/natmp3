package org.natmp3.view.utils;

import javafx.scene.control.Dialog;
import javafx.stage.Stage;

/**
 * Utility class for reusable user notifications.
 */
public final class DialogUtils {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private DialogUtils() {}

    /**
     * Centers child window.
     * 
     * @param owner - Owner stage
     * @param child - Child stage
     */
    public static void centerDialog(Stage parent, Stage child) {
        if (parent == null || child == null) return;

        double childWidth = child.getWidth() > 0 ? child.getWidth() : child.getScene().getWidth();
        double childHeight = child.getHeight() > 0 ? child.getHeight() : child.getScene().getHeight();

        double x = parent.getX() + (parent.getWidth() - childWidth) / 2;
        double y = parent.getY() + (parent.getHeight() - childHeight) / 2;

        child.setX(x);
        child.setY(y);
    }

    /**
     * Utility methods to handle null/empty strings
     * 
     * @param v - Input string
     * @return Non-null string (empty if input was null)
     */
    public static String s(String v){ return v==null? "" : v; }
    public static String n(String v){ v = v==null? "" : v.trim(); return v.isEmpty()? null : v; }
}