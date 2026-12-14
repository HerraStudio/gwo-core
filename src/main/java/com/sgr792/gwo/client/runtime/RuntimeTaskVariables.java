package com.sgr792.gwo.client.runtime;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public final class RuntimeTaskVariables {
    private final Map<String, Object> values = new HashMap<>();
    private long structuralGeneration;
    private Map<String,String> stringSnapshot;

    public long structuralGeneration() {
        return structuralGeneration;
    }

    public void setInt(String key, int value) {
        if (validKey(key)) {
            setValue(key, value);
        }
    }

    public int getInt(String key, int fallback) {
        Object value = values.get(key);
        return value instanceof Number number ? number.intValue() : fallback;
    }

    public void setBoolean(String key, boolean value) {
        if (validKey(key)) {
            setValue(key, value);
        }
    }

    public boolean getBoolean(String key, boolean fallback) {
        Object value = values.get(key);
        return value instanceof Boolean bool ? bool : fallback;
    }

    public void setString(String key, String value) {
        if (!validKey(key)) return;
        if (value == null) {
            if (values.remove(key) != null) { stringSnapshot=null; if(structuralKey(key))structuralGeneration++; }
        } else {
            setValue(key, value);
        }
    }

    public String getString(String key, String fallback) {
        Object value = values.get(key);
        return value instanceof String string ? string : fallback;
    }

    public void copyInt(String fromKey, String toKey) {
        int value = getInt(fromKey, Integer.MIN_VALUE);
        if (value != Integer.MIN_VALUE) {
            setInt(toKey, value);
        }
    }

    public void remove(String key) {
        if (key != null) {
            if (values.remove(key) != null) { stringSnapshot=null; if(structuralKey(key))structuralGeneration++; }
        }
    }

    public void clear() {
        if (values.keySet().stream().anyMatch(RuntimeTaskVariables::structuralKey)) structuralGeneration++;
        values.clear();
        stringSnapshot=null;
    }

    public String signature() {
        if (values.isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        new TreeMap<>(values).forEach((key, value) -> builder.append(key).append('=').append(value).append(';'));
        return builder.toString();
    }

    public Map<String, String> asStringMap() {
        if(stringSnapshot!=null)return stringSnapshot;
        if (values.isEmpty()) return stringSnapshot=Map.of();
        Map<String, String> result = new HashMap<>();
        values.forEach((key, value) -> result.put(key, String.valueOf(value)));
        return stringSnapshot=Map.copyOf(result);
    }

    public List<String> debugLines() {
        if (values.isEmpty()) return List.of("vars: none");
        return new TreeMap<>(values).entrySet().stream()
                .map(entry -> "var." + entry.getKey() + "=" + entry.getValue())
                .toList();
    }

    private static boolean validKey(String key) {
        return key != null && !key.isBlank();
    }

    private void setValue(String key, Object value) {
        Object previous = values.put(key, value);
        if (!java.util.Objects.equals(previous, value)) {stringSnapshot=null; if(structuralKey(key))structuralGeneration++;}
    }
    private static boolean structuralKey(String key) {
        return !RuntimeGunTasks.ACTION_PROGRESS.equals(key)
                && !key.startsWith("timed_callback_fired_");
    }
}
