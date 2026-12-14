package com.sgr792.gwo.client.hud;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Render-thread icon ownership and generation scheduling, independent of the GPU API. */
final class HudWeaponIconCache<V> {
    static final int MAX_ENTRIES = 8;
    static final long STABLE_WINDOW_NANOS = 100_000_000L;
    static final long RETRY_DELAY_NANOS = 500_000_000L;

    private final Map<Key, V> entries = new LinkedHashMap<>(16, 0.75F, true);
    private final Consumer<V> release;
    private Key pendingKey;
    private long pendingSinceNanos;
    private Key failedKey;
    private long failedAtNanos;

    HudWeaponIconCache(Consumer<V> release) {
        this.release = release;
    }

    V get(Key key) {
        V cached = entries.get(key);
        if (cached != null) pendingKey = null;
        return cached;
    }

    /** Returns null while unavailable; an icon for another weapon is never used as a fallback. */
    V resolve(Key key, long now, BooleanSupplier generationAllowed, Supplier<V> generate) {
        return resolve(key, now, generationAllowed, generate, () -> false);
    }

    V resolve(Key key, long now, BooleanSupplier generationAllowed, Supplier<V> generate, BooleanSupplier pending) {
        V cached = get(key);
        if (cached != null) return cached;
        if (!generationAllowed.getAsBoolean()) return null;
        if (!key.equals(pendingKey)) {
            pendingKey = key;
            pendingSinceNanos = now;
            return null;
        }
        if (now - pendingSinceNanos < STABLE_WINDOW_NANOS) return null;
        if (key.equals(failedKey) && now - failedAtNanos < RETRY_DELAY_NANOS) return null;

        V generated = generate.get();
        if (generated == null) {
            if (pending.getAsBoolean()) return null;
            failedKey = key;
            failedAtNanos = now;
            return null;
        }
        failedKey = null;
        pendingKey = null;
        entries.put(key, generated);
        while (entries.size() > MAX_ENTRIES) {
            var eldest = entries.entrySet().iterator();
            V evicted = eldest.next().getValue();
            eldest.remove();
            release.accept(evicted);
        }
        return generated;
    }

    /** Reset first so a failed GPU disposal cannot leave a stale entry available for reuse. */
    void clear() {
        var owned = new ArrayList<>(entries.values());
        entries.clear();
        pendingKey = null;
        pendingSinceNanos = 0L;
        failedKey = null;
        failedAtNanos = 0L;
        RuntimeException failure = null;
        for (V value : owned) {
            try {
                release.accept(value);
            } catch (RuntimeException exception) {
                if (failure == null) failure = exception;
                else if (failure != exception) failure.addSuppressed(exception);
            }
        }
        if (failure != null) throw failure;
    }

    record Key(String contentId, String moduleSignature) {}
}
