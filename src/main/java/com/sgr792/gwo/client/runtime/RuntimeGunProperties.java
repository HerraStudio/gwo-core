package com.sgr792.gwo.client.runtime;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

public final class RuntimeGunProperties {
    private final Map<String, Float> floats = new HashMap<>();
    private final Map<String, Integer> ints = new HashMap<>();
    private final Map<String, Boolean> booleans = new HashMap<>();
    private long structuralGeneration;

    public long structuralGeneration() {
        return structuralGeneration;
    }

    public int intValue(String key, int fallback) {
        return ints.getOrDefault(key, fallback);
    }

    public boolean booleanValue(String key, boolean fallback) {
        return booleans.getOrDefault(key, fallback);
    }

    public RuntimeGunProperties set(String key, float value) {
        if (key != null && !key.isBlank() && !java.util.Objects.equals(floats.put(key, value), value)) structuralGeneration++;
        return this;
    }

    public RuntimeGunProperties set(String key, int value) {
        if (key != null && !key.isBlank() && !java.util.Objects.equals(ints.put(key, value), value)) structuralGeneration++;
        return this;
    }

    public RuntimeGunProperties set(String key, boolean value) {
        if (key != null && !key.isBlank() && !java.util.Objects.equals(booleans.put(key, value), value)) structuralGeneration++;
        return this;
    }

    public RuntimeGunProperties merge(RuntimeGunProperties other) {
        if (other == null) return this;
        other.floats.forEach(this::set);
        other.ints.forEach(this::set);
        other.booleans.forEach(this::set);
        return this;
    }

    public Map<String, String> asStringMap() {
        Map<String, String> values = new TreeMap<>();
        floats.forEach((key, value) -> values.put("prop." + key, Float.toString(value)));
        ints.forEach((key, value) -> values.put("prop." + key, Integer.toString(value)));
        booleans.forEach((key, value) -> values.put("prop." + key, Boolean.toString(value)));
        return Map.copyOf(values);
    }

    public void clear() {
        if (!floats.isEmpty() || !ints.isEmpty() || !booleans.isEmpty()) structuralGeneration++;
        floats.clear();
        ints.clear();
        booleans.clear();
    }
}
