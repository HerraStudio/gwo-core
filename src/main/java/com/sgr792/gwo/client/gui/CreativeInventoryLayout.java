package com.sgr792.gwo.client.gui;

/** Added GWO controls attach to the unchanged 195×136 vanilla creative window. */
public final class CreativeInventoryLayout {
    public static final Rect FILTER = new Rect(458, 64, 26, 26);
    public final double scale = .5, originX, originY;
    public final int screenHeight, left, top;
    public CreativeInventoryLayout(int width, int height) {
        this((width - 195) / 2, (height - 136) / 2, height);
    }
    public CreativeInventoryLayout(int left, int top, int height) {
        this.left = left; this.top = top; this.screenHeight = height;
        originX = left - 52; originY = top - 29;
    }
    public int x(double x) { return (int) Math.round(originX + x * scale); }
    public int y(double y) { return (int) Math.round(originY + y * scale); }
    public int size(double value) { return (int) Math.round(value * scale); }
    public double localX(double x) { return (x - originX) / scale; }
    public double localY(double y) { return (y - originY) / scale; }
    public int childRows(int count) { return Math.clamp((int) ((screenHeight - 8 - top - 131 - 5.5) / 11), 1, count); }
    public boolean hit(Rect rect, double x, double y) { return rect.contains(localX(x), localY(y)); }
    public record Rect(double x, double y, double width, double height) {
        public boolean contains(double px, double py) { return px >= x && py >= y && px < x + width && py < y + height; }
    }
}
