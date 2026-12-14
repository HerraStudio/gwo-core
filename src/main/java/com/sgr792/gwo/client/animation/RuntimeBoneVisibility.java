package com.sgr792.gwo.client.animation;

import java.util.HashSet;
import java.util.Set;

public final class RuntimeBoneVisibility {
    private static final Set<String> HIDDEN_BONES = new HashSet<>();
    private static final Set<String> SHOWN_BONES = new HashSet<>();
    private static final Set<String> HIDDEN_PREFIXES = new HashSet<>();
    private static final Set<String> SHOWN_PREFIXES = new HashSet<>();

    private RuntimeBoneVisibility() {
    }

    public static void hide(String bone) {
        if (bone != null && !bone.isBlank()) {
            SHOWN_BONES.remove(bone);
            HIDDEN_BONES.add(bone);
        }
    }

    public static void show(String bone) {
        if (bone != null && !bone.isBlank()) {
            HIDDEN_BONES.remove(bone);
            SHOWN_BONES.add(bone);
        }
    }

    public static boolean shown(String bone) {
        if (bone == null) return false;
        if (SHOWN_BONES.contains(bone)) return true;
        if (SHOWN_PREFIXES.isEmpty()) return false;
        for (String prefix : SHOWN_PREFIXES) {
            if (bone.startsWith(prefix)) return true;
        }
        return false;
    }

    public static boolean hidden(String bone) {
        if (bone == null || (HIDDEN_BONES.isEmpty() && HIDDEN_PREFIXES.isEmpty())) return false;
        if (shown(bone)) return false;
        if (HIDDEN_BONES.contains(bone)) return true;
        if (HIDDEN_PREFIXES.isEmpty()) return false;
        for (String prefix : HIDDEN_PREFIXES) {
            if (bone.startsWith(prefix)) return true;
        }
        return false;
    }

    public static void hidePrefix(String prefix) {
        if (prefix != null && !prefix.isBlank()) {
            SHOWN_PREFIXES.remove(prefix);
            HIDDEN_PREFIXES.add(prefix);
        }
    }

    public static void showPrefix(String prefix) {
        if (prefix != null && !prefix.isBlank()) {
            HIDDEN_PREFIXES.remove(prefix);
            SHOWN_PREFIXES.add(prefix);
        }
    }

    public static void clear() {
        HIDDEN_BONES.clear();
        SHOWN_BONES.clear();
        HIDDEN_PREFIXES.clear();
        SHOWN_PREFIXES.clear();
    }
}
