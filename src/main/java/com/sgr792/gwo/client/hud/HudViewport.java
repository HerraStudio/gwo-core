package com.sgr792.gwo.client.hud;

/** Shared screen-relative sizing for HUD panels, independent of Minecraft's GUI scale steps. */
public record HudViewport(float width, float height, float scale) {
    public static HudViewport forWindow(int width, int height, double guiScale) {
        float safeWidth = Math.max(1, width);
        float safeHeight = Math.max(1, height);
        float gui = Double.isFinite(guiScale) && guiScale > 0.0 ? (float) guiScale : 1.0F;
        // Preserve the original panel size at 1920 x 1080 with GUI scale 2.
        float scale = Math.min(safeWidth / 1920.0F, safeHeight / 1080.0F) * 2.0F / gui;
        return new HudViewport(safeWidth / gui, safeHeight / gui, scale);
    }
}
