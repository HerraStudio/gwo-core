package com.sgr792.gwo.client.gui;

/**
 * Maps the refit screen's fixed design canvas to the current GUI-scaled window.
 * Edge controls use the window bounds in the same coordinates as the pointer.
 */
final class RefitUiTransform {
    static final int DESIGN_WIDTH = 960;
    static final int DESIGN_HEIGHT = 540;

    private final float scale;
    private final float offsetX;
    private final float offsetY;
    private final int windowLeft;
    private final int windowRight;

    private RefitUiTransform(float scale, float offsetX, float offsetY, int screenWidth) {
        this.scale = scale;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.windowLeft = (int) Math.round(toDesignX(0));
        this.windowRight = (int) Math.round(toDesignX(screenWidth));
    }

    static RefitUiTransform create(int screenWidth, int screenHeight) {
        int safeWidth = Math.max(1, screenWidth);
        int safeHeight = Math.max(1, screenHeight);
        float scale = Math.min(safeWidth / (float) DESIGN_WIDTH, safeHeight / (float) DESIGN_HEIGHT);
        float drawnWidth = DESIGN_WIDTH * scale;
        float drawnHeight = DESIGN_HEIGHT * scale;
        float offsetX = snapHalfPixel((safeWidth - drawnWidth) * 0.5F);
        float offsetY = snapHalfPixel((safeHeight - drawnHeight) * 0.5F);
        return new RefitUiTransform(scale, Math.max(0.0F, offsetX), Math.max(0.0F, offsetY), safeWidth);
    }

    private static float snapHalfPixel(float value) {
        return (float) Math.floor(value * 2.0F) * 0.5F;
    }

    int windowLeft() {
        return this.windowLeft;
    }

    int windowRight() {
        return this.windowRight;
    }

    float scale() {
        return this.scale;
    }

    float offsetX() {
        return this.offsetX;
    }

    float offsetY() {
        return this.offsetY;
    }

    double toDesignX(double screenX) {
        return (screenX - this.offsetX) / this.scale;
    }

    double toDesignY(double screenY) {
        return (screenY - this.offsetY) / this.scale;
    }

    double toScreenX(double designX) {
        return this.offsetX + designX * this.scale;
    }

    double toScreenY(double designY) {
        return this.offsetY + designY * this.scale;
    }

    boolean containsScreenPoint(double screenX, double screenY) {
        double designX = toDesignX(screenX);
        double designY = toDesignY(screenY);
        return designX >= 0.0D && designX < DESIGN_WIDTH
                && designY >= 0.0D && designY < DESIGN_HEIGHT;
    }
}
