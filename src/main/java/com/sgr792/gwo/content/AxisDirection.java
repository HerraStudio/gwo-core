package com.sgr792.gwo.content;

import java.util.Locale;

/** Strict, normalized signed axis shared by content parsing and runtime transforms. */
public enum AxisDirection {
    POSITIVE_X("+x", 1.0F, 0.0F, 0.0F),
    NEGATIVE_X("-x", -1.0F, 0.0F, 0.0F),
    POSITIVE_Y("+y", 0.0F, 1.0F, 0.0F),
    NEGATIVE_Y("-y", 0.0F, -1.0F, 0.0F),
    POSITIVE_Z("+z", 0.0F, 0.0F, 1.0F),
    NEGATIVE_Z("-z", 0.0F, 0.0F, -1.0F);

    private final String id;
    private final float x;
    private final float y;
    private final float z;

    AxisDirection(String id, float x, float y, float z) {
        this.id = id;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public String id() {
        return id;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float z() {
        return z;
    }

    public boolean vertical() {
        return this == POSITIVE_Z || this == NEGATIVE_Z;
    }

    public static AxisDirection parse(String configured, String path) {
        String value = configured == null ? "" : configured.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "x", "+x" -> POSITIVE_X;
            case "-x" -> NEGATIVE_X;
            case "y", "+y" -> POSITIVE_Y;
            case "-y" -> NEGATIVE_Y;
            case "z", "+z" -> POSITIVE_Z;
            case "-z" -> NEGATIVE_Z;
            default -> throw new IllegalArgumentException((path == null || path.isBlank() ? "axis" : path)
                    + " must be one of +x, -x, +y, -y, +z, or -z");
        };
    }
}
