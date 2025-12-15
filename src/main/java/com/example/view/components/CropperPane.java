package com.example.view.components;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Cursor;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.ScrollEvent;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.geometry.Point2D;
import javafx.beans.property.ObjectProperty;            
import javafx.beans.property.SimpleObjectProperty;      

/* 
 * CropperPane class to provide an interactive image cropper.
 */
public class CropperPane extends StackPane {
    private final ImageView imageView = new ImageView();
    private Image image;

    private double scale = 1.0;
    private double minScale = 1.0;
    private double maxScale = 8.0;
    private double offsetX = 0;
    private double offsetY = 0;

    private double dragStartX, dragStartY, startOffsetX, startOffsetY;

    private double cropSize;
    private final double minCropSize = 80;
    private final Rectangle cropRect = new Rectangle();
    private final Circle resizeHandle = new Circle(6, Color.WHITE);

    private Shape overlayShape;
    private Group overlayGroup;

    private double pressSceneX, pressSceneY;
    private double rectStartX, rectStartY;

    private static final double HANDLE_INSET_EXTRA = 2.0;

    private enum Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }
    private Corner handleCorner = Corner.BOTTOM_RIGHT;
    private Corner dragCorner = Corner.BOTTOM_RIGHT;
    private double anchorX, anchorY;

    private boolean isResizing = false;     

    private final ObjectProperty<Runnable> onCropChanged = new SimpleObjectProperty<>();

    public void setOnCropChanged(Runnable r) { onCropChanged.set(r); } 
    public Runnable getOnCropChanged() { return onCropChanged.get(); } 
    private void fireCropChanged() { var r = onCropChanged.get(); if (r != null) r.run(); }
    
    /**
     * Constructor for CropperPane
     * 
     * @param sizePx - The size of the cropper pane in pixels
     */
    public CropperPane(double sizePx) {
        setMinSize(sizePx, sizePx);
        setPrefSize(sizePx, sizePx);
        setMaxSize(sizePx, sizePx);
        setAlignment(Pos.CENTER);

        Rectangle clip = new Rectangle(sizePx, sizePx);
        setClip(clip);
        widthProperty().addListener((o,a,b)-> {
            clip.setWidth(getWidth());
            layoutCropInitial(true);
            fitCropToVisible(true);
            updateOverlay();
        });
        heightProperty().addListener((o,a,b)-> {
            clip.setHeight(getHeight());
            layoutCropInitial(true);
            fitCropToVisible(true);
            updateOverlay();
        });

        cropSize = sizePx * 0.70;

        imageView.setPreserveRatio(true);
        imageView.setSmooth(true);
        imageView.setCache(true);

        Group content = new Group(imageView);
        getChildren().add(content);

        cropRect.setStroke(Color.WHITE);
        cropRect.setStrokeWidth(2);
        cropRect.setFill(Color.TRANSPARENT);
        cropRect.setCursor(Cursor.MOVE);

        resizeHandle.setStroke(Color.BLACK);
        resizeHandle.setStrokeWidth(1);
        resizeHandle.setCursor(Cursor.SE_RESIZE);

        // Overlay + grupo
        overlayShape = new Rectangle(sizePx, sizePx);
        overlayShape.setFill(Color.color(0,0,0,0.45));
        overlayShape.setMouseTransparent(true);

        overlayGroup = new Group(overlayShape, cropRect, resizeHandle);
        getChildren().add(overlayGroup);

        setOnMousePressed(e -> {
            if (e.getTarget() == cropRect || e.getTarget() == resizeHandle) return;
            dragStartX = e.getX();
            dragStartY = e.getY();
            startOffsetX = offsetX;
            startOffsetY = offsetY;
        });
        setOnMouseDragged(e -> {
            if (e.getTarget() == cropRect || e.getTarget() == resizeHandle) return;
            offsetX = startOffsetX + (e.getX() - dragStartX);
            offsetY = startOffsetY + (e.getY() - dragStartY);
            applyTransforms();
            clampImageWithinPane();
            fitCropToVisible(false);
            updateOverlay();
        });

        cropRect.setOnMousePressed(e -> {
            rectStartX = cropRect.getX();
            rectStartY = cropRect.getY();
            pressSceneX = e.getSceneX();
            pressSceneY = e.getSceneY();
            e.consume();
        });
        cropRect.setOnMouseDragged(e -> {
            double dx = e.getSceneX() - pressSceneX;
            double dy = e.getSceneY() - pressSceneY;
            moveCropWithinVisible(rectStartX + dx, rectStartY + dy);
            updateOverlay();
            e.consume();
        });

        resizeHandle.setOnMousePressed(e -> {
            pressSceneX = e.getSceneX();
            pressSceneY = e.getSceneY();
            dragCorner = currentHandleCorner();
            handleCorner = dragCorner;
            isResizing = true;

            double x = cropRect.getX();
            double y = cropRect.getY();
            double w = cropRect.getWidth();
            double h = cropRect.getHeight();

            switch (dragCorner) {
                case BOTTOM_RIGHT -> { anchorX = x;       anchorY = y;       resizeHandle.setCursor(Cursor.SE_RESIZE); }
                case BOTTOM_LEFT  -> { anchorX = x + w;   anchorY = y;       resizeHandle.setCursor(Cursor.SW_RESIZE); }
                case TOP_RIGHT    -> { anchorX = x;       anchorY = y + h;   resizeHandle.setCursor(Cursor.NE_RESIZE); }
                case TOP_LEFT     -> { anchorX = x + w;   anchorY = y + h;   resizeHandle.setCursor(Cursor.NW_RESIZE); }
            }
            e.consume();
        });

        resizeHandle.setOnMouseDragged(e -> {
            Point2D p = this.sceneToLocal(e.getSceneX(), e.getSceneY());
            double mx = p.getX();
            double my = p.getY();

            double[] vb = visibleBounds();
            double vx = vb[0], vy = vb[1], vw = vb[2], vh = vb[3];
            if (vw <= 0 || vh <= 0) return;

            double distLeft   = Math.max(0, anchorX - vx);
            double distRight  = Math.max(0, (vx + vw) - anchorX);
            double distUp     = Math.max(0, anchorY - vy);
            double distDown   = Math.max(0, (vy + vh) - anchorY);

            double maxSize;
            switch (dragCorner) {
                case BOTTOM_RIGHT -> maxSize = Math.min(distRight, distDown);
                case BOTTOM_LEFT  -> maxSize = Math.min(distLeft,  distDown);
                case TOP_RIGHT    -> maxSize = Math.min(distRight, distUp);
                case TOP_LEFT     -> maxSize = Math.min(distLeft,  distUp);
                default           -> maxSize = Math.min(vw, vh);
            }

            double dx = Math.abs(mx - anchorX);
            double dy = Math.abs(my - anchorY);
            double desired = Math.min(dx, dy);

            double newSize = clamp(desired, minCropSize, Math.max(minCropSize, maxSize));
            if (Math.abs(newSize - maxSize) < 1.0) newSize = maxSize;
            if (Math.abs(newSize - minCropSize) < 1.0) newSize = minCropSize;

            double newX, newY;
            switch (dragCorner) {
                case BOTTOM_RIGHT -> { newX = anchorX;            newY = anchorY;            }
                case BOTTOM_LEFT  -> { newX = anchorX - newSize;  newY = anchorY;            }
                case TOP_RIGHT    -> { newX = anchorX;            newY = anchorY - newSize;  }
                case TOP_LEFT     -> { newX = anchorX - newSize;  newY = anchorY - newSize;  }
                default           -> { newX = cropRect.getX();    newY = cropRect.getY();    }
            }

            // Clamp to the visible area and snap to integer to eliminate sub-pixel gaps
            newX = clamp(newX, vx, vx + vw - newSize);
            newY = clamp(newY, vy, vy + vh - newSize);
            newX = Math.rint(newX);
            newY = Math.rint(newY);
            newSize = Math.rint(newSize);

            // Readjust after snapping (ensure it remains within the visible area)
            newX = clamp(newX, vx, vx + vw - newSize);
            newY = clamp(newY, vy, vy + vh - newSize);

            cropSize = newSize;
            cropRect.setX(newX);
            cropRect.setY(newY);
            cropRect.setWidth(newSize);
            cropRect.setHeight(newSize);

            layoutHandle();
            updateOverlay();
            e.consume();
        });

        resizeHandle.setOnMouseReleased(e -> {
            isResizing = false;

            // Mantém exatamente o canto usado no início do redimensionamento
            handleCorner = dragCorner;

            layoutHandle();
            e.consume();
        });

        // Zoom
        addEventFilter(ScrollEvent.SCROLL, e -> {
            if (image == null) return;
            double old = scale;
            scale = clamp(scale * Math.pow(1.0015, e.getDeltaY()), minScale, maxScale);

            double mx = e.getX(), my = e.getY();
            offsetX = mx - (scale / old) * (mx - offsetX);
            offsetY = my - (scale / old) * (my - offsetY);

            applyTransforms();
            clampImageWithinPane();
            fitCropToVisible(true);
            updateOverlay();
            e.consume();
        });

        layoutCropInitial(false);
        updateOverlay();
    }

    /**
     * Load an image into the cropper.
     * 
     * @param img - The image to load
     */
    public void loadImage(Image img) {
        if (img == null) return;
        this.image = img;
        imageView.setImage(img);

        double paneW = getWidth()>0? getWidth(): getPrefWidth();
        double paneH = getHeight()>0? getHeight(): getPrefHeight();

        // Contain
        double scaleX = paneW / img.getWidth();
        double scaleY = paneH / img.getHeight();
        minScale = Math.min(scaleX, scaleY);
        scale = minScale;

        offsetX = (paneW - img.getWidth() * scale) / 2.0;
        offsetY = (paneH - img.getHeight() * scale) / 2.0;

        applyTransforms();

        // RESET do crop ao trocar imagem
        layoutCropInitial(true);
        fitCropToVisible(true);
        updateOverlay();
    }

    /*
     * Initial layout of the crop rectangle.
     * 
     * @param reset - whether to reset the crop position and size
     */
    private void layoutCropInitial(boolean reset) {
        double w = getWidth()>0? getWidth(): getPrefWidth();
        double h = getHeight()>0? getHeight(): getPrefHeight();

        double[] vb = visibleBounds();
        double visW = vb[2], visH = vb[3];
        double base = Math.max(minCropSize, 0.7 * Math.min(visW > 0 ? visW : w, visH > 0 ? visH : h));

        if (reset || cropRect.getWidth() <= 0 || cropRect.getHeight() <= 0) {
            cropSize = base;
            double cx = (vb[2] > 0 ? vb[0] + vb[2]/2.0 : w/2.0);
            double cy = (vb[3] > 0 ? vb[1] + vb[3]/2.0 : h/2.0);
            cropRect.setWidth(cropSize);
            cropRect.setHeight(cropSize);
            cropRect.setX(cx - cropSize/2.0);
            cropRect.setY(cy - cropSize/2.0);
            layoutHandle();
        }
    }

    /**
     * Fit the crop rectangle within the visible area.
     * 
     * @param keepCenter - whether to keep the center position
     */
    private void fitCropToVisible(boolean keepCenter) {
        double[] vb = visibleBounds();
        double vx = vb[0], vy = vb[1], vw = vb[2], vh = vb[3];
        if (vw <= 0 || vh <= 0) return;

        double oldW = cropRect.getWidth();
        double oldH = cropRect.getHeight();
        double oldCX = cropRect.getX() + oldW/2.0;
        double oldCY = cropRect.getY() + oldH/2.0;

        double newSize = clamp(Math.min(oldW, oldH), minCropSize, Math.min(vw, vh));
        cropRect.setWidth(newSize);
        cropRect.setHeight(newSize);

        double nx, ny;
        if (keepCenter) {
            nx = clamp(oldCX - newSize/2.0, vx, vx + vw - newSize);
            ny = clamp(oldCY - newSize/2.0, vy, vy + vh - newSize);
        } else {
            nx = clamp(cropRect.getX(), vx, vx + vw - newSize);
            ny = clamp(cropRect.getY(), vy, vy + vh - newSize);
        }
        cropRect.setX(nx);
        cropRect.setY(ny);
        layoutHandle();
    }

    /*
     * Move the crop rectangle within the visible area.
     * 
     * @param desiredX - The desired X position
     * @param desiredY - The desired Y position
     */
    private void moveCropWithinVisible(double desiredX, double desiredY) {
        double[] vb = visibleBounds();
        double vx = vb[0], vy = vb[1], vw = vb[2], vh = vb[3];
        if (vw <= 0 || vh <= 0) return;

        if (cropRect.getWidth() > Math.min(vw, vh)) {
            fitCropToVisible(true);
        }

        double w = cropRect.getWidth();
        double h = cropRect.getHeight();

        double minX = vx;
        double maxX = vx + vw - w;
        double minY = vy;
        double maxY = vy + vh - h;

        double nx = clamp(desiredX, minX, maxX);
        double ny = clamp(desiredY, minY, maxY);
        cropRect.setX(Math.rint(nx));
        cropRect.setY(Math.rint(ny));
        layoutHandle();
    }

    /**
     * Returns the current corner of the resize handle.
     * 
     * @return - The current corner of the resize handle.
     */
    private Corner currentHandleCorner() {
        double x = cropRect.getX();
        double y = cropRect.getY();
        double w = cropRect.getWidth();
        double h = cropRect.getHeight();
        double inset = resizeHandle.getRadius() + HANDLE_INSET_EXTRA;

        double hx = resizeHandle.getCenterX();
        double hy = resizeHandle.getCenterY();

        boolean atLeft   = Math.abs(hx - (x + inset)) <= inset + 0.5;
        boolean atRight  = Math.abs(hx - (x + w - inset)) <= inset + 0.5;
        boolean atTop    = Math.abs(hy - (y + inset)) <= inset + 0.5;
        boolean atBottom = Math.abs(hy - (y + h - inset)) <= inset + 0.5;

        if (atRight && atBottom) return Corner.BOTTOM_RIGHT;
        if (atLeft  && atBottom) return Corner.BOTTOM_LEFT;
        if (atRight && atTop)    return Corner.TOP_RIGHT;
        return Corner.TOP_LEFT;
    }

    /*
     * Layout the resize handle based on the current crop rectangle and corner.
     */
    private void layoutHandle() {
        double x = cropRect.getX();
        double y = cropRect.getY();
        double w = cropRect.getWidth();
        double h = cropRect.getHeight();
        double inset = resizeHandle.getRadius() + HANDLE_INSET_EXTRA;
        if (isResizing) {
            double hx, hy;
            switch (dragCorner) {
                case BOTTOM_RIGHT -> { hx = x + w - inset; hy = y + h - inset; resizeHandle.setCursor(Cursor.SE_RESIZE); }
                case BOTTOM_LEFT  -> { hx = x + inset;     hy = y + h - inset; resizeHandle.setCursor(Cursor.SW_RESIZE); }
                case TOP_RIGHT    -> { hx = x + w - inset; hy = y + inset;     resizeHandle.setCursor(Cursor.NE_RESIZE); }
                default           -> { hx = x + inset;     hy = y + inset;     resizeHandle.setCursor(Cursor.NW_RESIZE); }
            }
            resizeHandle.setCenterX(hx);
            resizeHandle.setCenterY(hy);
            return;
        }
        double hx, hy;
        switch (handleCorner) {
            case BOTTOM_RIGHT -> { hx = x + w - inset; hy = y + h - inset; resizeHandle.setCursor(Cursor.SE_RESIZE); }
            case BOTTOM_LEFT  -> { hx = x + inset;     hy = y + h - inset; resizeHandle.setCursor(Cursor.SW_RESIZE); }
            case TOP_RIGHT    -> { hx = x + w - inset; hy = y + inset;     resizeHandle.setCursor(Cursor.NE_RESIZE); }
            default           -> { hx = x + inset;     hy = y + inset;     resizeHandle.setCursor(Cursor.NW_RESIZE); }
        }
        resizeHandle.setCenterX(hx);
        resizeHandle.setCenterY(hy);
    }

    /**
     * Calculate the visible bounds of the image within the pane.
     * 
     * @return - An array containing [x, y, width, height] of the visible bounds.
     */
    private double[] visibleBounds() {
        double w = getWidth()>0? getWidth(): getPrefWidth();
        double h = getHeight()>0? getHeight(): getPrefHeight();
        if (image == null) return new double[]{0,0,w,h};

        double imgX = offsetX;
        double imgY = offsetY;
        double imgW = image.getWidth() * scale;
        double imgH = image.getHeight() * scale;

        double vx = Math.max(0, imgX);
        double vy = Math.max(0, imgY);
        double vr = Math.min(w, imgX + imgW);
        double vb = Math.min(h, imgY + imgH);

        double vw = Math.max(0, vr - vx);
        double vh = Math.max(0, vb - vy);
        return new double[]{vx, vy, vw, vh};
    }

    /*
     * Apply the current scale and offset to the image view.
     */
    private void applyTransforms() {
        imageView.setTranslateX(offsetX);
        imageView.setTranslateY(offsetY);
        imageView.setScaleX(scale);
        imageView.setScaleY(scale);
    }

    /*
     * Clamp the image position within the pane bounds.
     */
    private void clampImageWithinPane() {
        if (image == null) return;
        double paneW = getWidth()>0? getWidth(): getPrefWidth();
        double paneH = getHeight()>0? getHeight(): getPrefHeight();
        double imgW = image.getWidth() * scale;
        double imgH = image.getHeight() * scale;

        double minX = paneW - imgW;
        double maxX = 0;
        double minY = paneH - imgH;
        double maxY = 0;

        if (imgW <= paneW) minX = maxX = (paneW - imgW)/2.0;
        if (imgH <= paneH) minY = maxY = (paneH - imgH)/2.0;

        offsetX = clamp(offsetX, minX, maxX);
        offsetY = clamp(offsetY, minY, maxY);
        applyTransforms();
    }

    /*
     * Update the overlay shape to reflect the current crop rectangle.
     */
    private void updateOverlay() {
        double w = getWidth()>0? getWidth(): getPrefWidth();
        double h = getHeight()>0? getHeight(): getPrefHeight();
        Rectangle outer = new Rectangle(w, h);
        Rectangle inner = new Rectangle(cropRect.getX(), cropRect.getY(), cropRect.getWidth(), cropRect.getHeight());
        Shape newOverlay = Shape.subtract(outer, inner);
        newOverlay.setFill(Color.color(0,0,0,0.45));
        newOverlay.setMouseTransparent(true);

        overlayGroup.getChildren().set(0, newOverlay);
        overlayShape = newOverlay;

        fireCropChanged();
    }

    /*
     * Crop the image to the current crop rectangle and return as WritableImage.
     */
    public WritableImage cropToImage() {
        if (image == null) return null;
        double imgX = (cropRect.getX() - offsetX) / scale;
        double imgY = (cropRect.getY() - offsetY) / scale;
        double imgSize = cropRect.getWidth() / scale;

        int sx = (int)Math.max(0, Math.floor(imgX));
        int sy = (int)Math.max(0, Math.floor(imgY));
        int sw = (int)Math.min(image.getWidth() - sx, Math.floor(imgSize));
        int sh = (int)Math.min(image.getHeight() - sy, Math.floor(imgSize));
        if (sw <= 0 || sh <= 0) return null;

        PixelReader pr = image.getPixelReader();
        WritableImage out = new WritableImage(sw, sh);
        out.getPixelWriter().setPixels(0, 0, sw, sh, pr, sx, sy);
        return out;
    }

    /**
     * Clamp a value between min and max.
     * 
     * @param v - The value to clamp
     * @param min - The minimum value
     * @param max - The maximum value
     * @return - The clamped value
     */
    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}