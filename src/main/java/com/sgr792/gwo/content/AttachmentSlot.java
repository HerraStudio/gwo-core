package com.sgr792.gwo.content;

import java.util.Locale;

/** Shared names and defaults for content-pack attachment slots. */
public final class AttachmentSlot {
    public static final String COSMETIC = "cosmetic";
    public static final String COSMETIC_ANCHOR = "tag_cosmetic";

    private AttachmentSlot() {
    }

    public static String canonical(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "charm", "charms", "cosmetics", "weapon_charm", "weapon_charm_slot" -> COSMETIC;
            default -> normalized;
        };
    }

    public static String canonicalOrNull(String value) {
        String canonical = canonical(value);
        return canonical.isBlank() ? null : canonical;
    }

    public static String defaultSlot(String type, String configuredSlot) {
        String slot = canonicalOrNull(configuredSlot);
        if (slot != null) return slot;
        return COSMETIC.equals(canonical(type)) ? COSMETIC : null;
    }

    public static String defaultAnchor(String type, String slot, String configuredAnchor) {
        if (configuredAnchor != null && !configuredAnchor.isBlank()) return configuredAnchor.trim();
        if (COSMETIC.equals(canonical(slot)) || COSMETIC.equals(canonical(type))) {
            return COSMETIC_ANCHOR;
        }
        return null;
    }
}
