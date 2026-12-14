package com.sgr792.gwo.client.runtime;

import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/** Immutable animation conditions. A lookup usually needs only a few of the installed module's keys. */
public final class PoseStateMap extends AbstractMap<String, String> {
    private final Map<String, String> base;
    private final Map<String, String> overrides;
    private volatile Map<String, String> entries;
    private volatile List<String> animationOverrideKeys;

    private PoseStateMap(Map<String, String> base, Map<String, String> overrides) {
        this.base = base;
        this.overrides = overrides;
    }

    public static Map<String, String> snapshot(Map<String, String> states) {
        return states instanceof PoseStateMap ? states : Map.copyOf(states);
    }

    static Map<String, String> installedModuleStates(Map<String, String> states) {
        return states.isEmpty() ? Map.of() : new PoseStateMap(Map.of(), snapshot(states));
    }

    List<String> animationOverrideKeys() {
        var keys = animationOverrideKeys;
        if (keys == null) {
            keys = appendAnimationOverrideKeys(List.of(), base);
            animationOverrideKeys = keys = appendAnimationOverrideKeys(keys, overrides);
        }
        return keys;
    }

    private static List<String> appendAnimationOverrideKeys(List<String> inherited, Map<String, String> states) {
        if (states instanceof PoseStateMap poseStates && inherited.isEmpty()) {
            return poseStates.animationOverrideKeys();
        }
        var keys = states instanceof PoseStateMap poseStates ? poseStates.animationOverrideKeys() : states.keySet();
        ArrayList<String> combined = null;
        for (String key : keys) {
            if (!ModuleAnimationOverrides.isOverrideKey(key) || inherited.contains(key)) continue;
            if (combined == null) combined = new ArrayList<>(inherited);
            combined.add(key);
        }
        return combined == null ? inherited : List.copyOf(combined);
    }

    public static Map<String, String> overlay(Map<String, String> base, Map<String, String> overrides) {
        if (overrides.isEmpty()) return snapshot(base);
        if (base.isEmpty()) return snapshot(overrides);
        return new PoseStateMap(snapshot(base), snapshot(overrides));
    }

    @Override public boolean isEmpty() { return false; }

    @Override public String get(Object key) {
        String value = overrides.get(key);
        return value == null ? base.get(key) : value;
    }

    @Override public boolean containsKey(Object key) {
        return overrides.containsKey(key) || base.containsKey(key);
    }

    @Override public void forEach(BiConsumer<? super String, ? super String> consumer) {
        base.forEach((key, value) -> {
            if (!overrides.containsKey(key)) consumer.accept(key, value);
        });
        overrides.forEach(consumer);
    }

    @Override public Set<Entry<String, String>> entrySet() {
        var result = entries;
        if (result == null) {
            Map<String, String> values = new HashMap<>();
            forEach(values::put);
            entries = result = Map.copyOf(values);
        }
        return result.entrySet();
    }
}
