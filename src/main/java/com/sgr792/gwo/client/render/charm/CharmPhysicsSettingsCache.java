package com.sgr792.gwo.client.render.charm;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Render-thread cache. Module states are immutable definition maps; collision edits are checked. */
final class CharmPhysicsSettingsCache {
    private static final int LIMIT = 256;
    private final IdentityHashMap<Map<String, String>, Entry> entries = new IdentityHashMap<>();

    CharmPhysicsSettings resolve(Map<String, String> module, Map<String, String> collision) {
        module = module == null ? Map.of() : module;
        collision = collision == null ? Map.of() : collision;
        Entry cached = entries.get(module);
        if (cached != null && cached.collision.equals(collision)) return cached.settings;
        Map<String, String> merged = new HashMap<>(module);
        merged.putAll(collision);
        CharmPhysicsSettings settings = CharmPhysicsSettings.fromStates(merged);
        if (entries.size() >= LIMIT) entries.clear();
        entries.put(module, new Entry(Map.copyOf(collision), settings));
        return settings;
    }

    void clear() { entries.clear(); }
    private record Entry(Map<String, String> collision, CharmPhysicsSettings settings) { }
}
