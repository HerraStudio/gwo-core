package com.sgr792.gwo.client.render.warmup;

/** Render-thread cache keyed by immutable item data, definition identity and render settings. */
final class WarmupRequestCache<T> {
    private final Object[] data;
    private final Object[] definitions;
    private final Object[] values;
    private final int[] settings;
    private int next;

    WarmupRequestCache(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be positive");
        data = new Object[capacity];
        definitions = new Object[capacity];
        values = new Object[capacity];
        settings = new int[capacity];
    }

    @SuppressWarnings("unchecked")
    T get(Object itemData, Object definition, int renderSettings) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] != null && data[i] == itemData && definitions[i] == definition
                    && settings[i] == renderSettings) return (T) values[i];
        }
        return null;
    }

    void put(Object itemData, Object definition, int renderSettings, T value) {
        data[next] = itemData;
        definitions[next] = definition;
        settings[next] = renderSettings;
        values[next] = value;
        next = (next + 1) % values.length;
    }

    void invalidate(T value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                data[i] = definitions[i] = values[i] = null;
            }
        }
    }

    void clear() {
        java.util.Arrays.fill(data, null);
        java.util.Arrays.fill(definitions, null);
        java.util.Arrays.fill(values, null);
        next = 0;
    }
}
