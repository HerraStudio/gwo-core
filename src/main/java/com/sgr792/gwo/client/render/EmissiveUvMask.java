package com.sgr792.gwo.client.render;

import java.util.function.IntBinaryOperator;

/** Conservative alpha test, including one texel of filtering support and texture wrapping. */
final class EmissiveUvMask {
    static boolean visible(int width, int height, float u0, float v0, float u1, float v1,
                           IntBinaryOperator alpha) {
        if (width <= 0 || height <= 0 || !Float.isFinite(u0) || !Float.isFinite(v0)
                || !Float.isFinite(u1) || !Float.isFinite(v1)) return true;
        if (Math.abs(u1-u0) > 1 || Math.abs(v1-v0) > 1) return true;
        int left=(int)Math.floor(Math.min(u0,u1)*width)-1;
        int right=(int)Math.ceil(Math.max(u0,u1)*width);
        int top=(int)Math.floor(Math.min(v0,v1)*height)-1;
        int bottom=(int)Math.ceil(Math.max(v0,v1)*height);
        for (int y=top;y<=bottom;y++) for (int x=left;x<=right;x++)
            if (alpha.applyAsInt(Math.floorMod(x,width),Math.floorMod(y,height)) != 0) return true;
        return false;
    }
    private EmissiveUvMask() { }
}
