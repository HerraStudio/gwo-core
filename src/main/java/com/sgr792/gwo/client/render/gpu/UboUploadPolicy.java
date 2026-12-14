package com.sgr792.gwo.client.render.gpu;

final class UboUploadPolicy {
    private UboUploadPolicy() {
    }

    static boolean visibilityHandledByDrawRanges(boolean drawVisibleRanges, boolean hasSegmentRanges) {
        return drawVisibleRanges && hasSegmentRanges;
    }

    static boolean hideInvisibleInUbo(boolean drawVisibleRanges, boolean hasSegmentRanges) {
        return !visibilityHandledByDrawRanges(drawVisibleRanges, hasSegmentRanges);
    }

    static boolean hashVisibility(boolean drawVisibleRanges, boolean hasSegmentRanges) {
        return !visibilityHandledByDrawRanges(drawVisibleRanges, hasSegmentRanges);
    }

    static float visibleUniform(boolean drawVisibleRanges, boolean hasSegmentRanges, boolean visible) {
        return visibilityHandledByDrawRanges(drawVisibleRanges, hasSegmentRanges)
                ? 1.0F
                : (visible ? 1.0F : 0.0F);
    }
}
