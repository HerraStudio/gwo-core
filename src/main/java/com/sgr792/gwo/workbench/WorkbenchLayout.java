package com.sgr792.gwo.workbench;

/** Positions in the reference artwork's 1280 × 720 coordinate space. */
public record WorkbenchLayout(int width, int height, float scale) {
    public static final int LEFT = 43, RIGHT = 390, LIST_Y = 184, ROW = 30, MATERIAL_ROW = 26;
    private static final int DETAILS_GAP = 33, FOOTER_SPACE = 70;
    public static WorkbenchLayout fit(int guiWidth, int guiHeight) {
        float scale = Math.max(.01f, Math.min(guiWidth / 1280f, guiHeight / 720f));
        return new WorkbenchLayout(Math.round(guiWidth / scale), Math.round(guiHeight / scale), scale);
    }
    public int gui(int px) { return Math.round(px * scale); }
    public int at(double mouse) { return (int)Math.floor(mouse / scale); }
    public int footerY() { return height - 59; }
    public int rows(int materialCount) {
        int reserved = Math.max(3, materialCount) * MATERIAL_ROW;
        return Math.max(1, (footerY() - FOOTER_SPACE - DETAILS_GAP - reserved - LIST_Y) / ROW);
    }
    public int listBottom(int results, int materialCount) {
        return LIST_Y + Math.clamp(results, 1, rows(materialCount)) * ROW;
    }
    public int materialHeader(int results, int materialCount) { return listBottom(results, materialCount) + 24; }
    public int materialTop(int results, int materialCount) { return listBottom(results, materialCount) + DETAILS_GAP; }
    public int timeRule(int results, int materialCount) {
        return materialTop(results, materialCount) + materialCount * MATERIAL_ROW + 8;
    }
}
