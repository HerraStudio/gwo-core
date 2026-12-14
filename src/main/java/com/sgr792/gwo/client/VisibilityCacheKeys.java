package com.sgr792.gwo.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Interns bounded visibility-cache keys so render hot paths do not concatenate strings per bone per frame. */
final class VisibilityCacheKeys {
    private static final Map<String, String> ANIMATION = new ConcurrentHashMap<>();
    private static final Map<String, String> SLOT_STATE = new ConcurrentHashMap<>();
    private static final Map<Integer, Map<String, String>> SLOT = new ConcurrentHashMap<>();

    private VisibilityCacheKeys() { }

    static String animation(String boneName) {
        return ANIMATION.computeIfAbsent(boneName, name -> "animation:" + name);
    }

    static String slotState(String boneName) {
        return SLOT_STATE.computeIfAbsent(boneName, name -> "slot-state:" + name);
    }

    static String slot(int occupiedSlotsHash, String boneName) {
        return SLOT.computeIfAbsent(occupiedSlotsHash, ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(boneName, name -> "slot:" + occupiedSlotsHash + ":" + name);
    }
}
