package com.sgr792.gwo.client.runtime;

import java.util.Locale;

/** Explicit reference space used when one authored pose layer is composed over another. */
public enum PoseReferenceSpace {
    OVERRIDE("override"),
    BASE_ADDITIVE("additive"),
    BIND_ADDITIVE("bind_additive"),
    DELTA_ADDITIVE("delta_additive"),
    CLIP_START_ADDITIVE("clip_start_additive");

    private final String id;

    PoseReferenceSpace(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static PoseReferenceSpace require(String value, String owner) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        for (PoseReferenceSpace space : values()) {
            if (space.id.equals(normalized)) return space;
        }
        throw new IllegalArgumentException((owner == null || owner.isBlank() ? "pose layer" : owner)
                + " uses unsupported blend/reference space '" + value + "'");
    }
}
