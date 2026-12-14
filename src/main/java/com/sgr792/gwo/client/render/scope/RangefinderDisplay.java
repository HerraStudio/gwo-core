package com.sgr792.gwo.client.render.scope;

/** Shared fixed layout for the lens and physical instrument, independent of localization/fonts. */
public final class RangefinderDisplay {
    public static final float WIDTH = 58, HEIGHT = 24;
    private RangefinderDisplay() {}
    public static boolean locked(String text) { return text.startsWith("L "); }
    public static boolean held(String text) { return text.startsWith("~ "); }
    public static String digits(String text) { return text.length() >= 4 ? text.substring(2).replace(" m", "") : "----"; }
    public static String status(String text) {
        if (locked(text)) return "LOCK";
        if (held(text)) return "HOLD";
        return digits(text).equals("----") ? "----" : "LIVE";
    }
    public static int color(String text) {
        if (held(text)) return 0xFF777F89;
        if (locked(text)) return 0xFF7FF0B1;
        return digits(text).equals("----") ? 0xFF88919C : 0xFFFF7770;
    }

    /** Fixed four-cell number field, small unit and separate status; shared by both screen paths. */
    public static void draw(net.minecraft.client.gui.Font font, String text, org.joml.Matrix4f matrix,
                            net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        int color = color(text);
        var mode = net.minecraft.client.gui.Font.DisplayMode.NORMAL;
        font.drawInBatch(status(text), 0, 0, color, false,
                new org.joml.Matrix4f(matrix).translate(-21, -10, 0).scale(.65F), buffers, mode, 0, light);
        String digits = digits(text);
        for (int i = 0; i < digits.length(); i++) {
            String glyph = digits.substring(i, i + 1);
            float x = -21 + (4 - digits.length() + i) * 9;
            font.drawInBatch(glyph, (6 - font.width(glyph)) * .5F, 0, color, false,
                    new org.joml.Matrix4f(matrix).translate(x, -1, 0).scale(1.5F), buffers, mode, 0, light);
        }
        font.drawInBatch("m", 0, 0, color, false, new org.joml.Matrix4f(matrix).translate(18, 4, 0),
                buffers, mode, 0, light);
    }
}
