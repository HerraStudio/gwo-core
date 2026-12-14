package com.sgr792.gwo.client.hud;

/** A single bottom-right transform for the weapon icon, ammunition and mode indicators. */
record GunHudLayout(float x, float y, float scale) {
    private static final float PANEL_WIDTH = 178.0F;
    private static final float PANEL_HEIGHT = 62.0F;
    private static final float RIGHT_MARGIN = 28.0F;
    private static final float BOTTOM_MARGIN = 26.0F;

    static GunHudLayout forWindow(int width, int height, double guiScale) {
        HudViewport viewport = HudViewport.forWindow(width, height, guiScale);
        float scale = viewport.scale();
        return new GunHudLayout(viewport.width() - (PANEL_WIDTH + RIGHT_MARGIN) * scale,
                viewport.height() - (PANEL_HEIGHT + BOTTOM_MARGIN) * scale, scale);
    }
}
