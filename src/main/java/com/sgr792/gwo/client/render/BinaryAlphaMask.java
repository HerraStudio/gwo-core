package com.sgr792.gwo.client.render;

import java.util.function.IntBinaryOperator;

/** Vanilla eyes add RGB even at zero alpha. Use that layer only for clear-black or opaque texels. */
final class BinaryAlphaMask {
    static boolean supportsAdditiveEyes(int width,int height,IntBinaryOperator rgba) {
        if(width<=0||height<=0)return false;
        for(int y=0;y<height;y++)for(int x=0;x<width;x++) {
            int value=rgba.applyAsInt(x,y);
            if(value!=0&&(value>>>24)!=255)return false;
        }
        return true;
    }
    private BinaryAlphaMask(){}
}
