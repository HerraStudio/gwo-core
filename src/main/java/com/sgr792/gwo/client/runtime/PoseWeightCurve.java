package com.sgr792.gwo.client.runtime;

import java.util.Locale;

/** Authored, deterministic layer hand-off curve. */
public enum PoseWeightCurve {
    LINEAR("linear") {
        @Override public float apply(float value) { return clamp(value); }
    },
    SMOOTHSTEP("smoothstep") {
        @Override public float apply(float value) {
            float t = clamp(value);
            return t * t * (3.0F - 2.0F * t);
        }
    },
    SMOOTHERSTEP("smootherstep") {
        @Override public float apply(float value) {
            float t = clamp(value);
            return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
        }
    };

    private final String id;

    PoseWeightCurve(String id) { this.id = id; }
    public String id() { return id; }
    public abstract float apply(float value);

    public static PoseWeightCurve require(String value, String owner) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        for (PoseWeightCurve curve : values()) if (curve.id.equals(normalized)) return curve;
        throw new IllegalArgumentException((owner == null || owner.isBlank() ? "pose layer" : owner)
                + " uses unsupported weight_curve '" + value + "'");
    }

    private static float clamp(float value) { return Math.clamp(value, 0.0F, 1.0F); }
}
