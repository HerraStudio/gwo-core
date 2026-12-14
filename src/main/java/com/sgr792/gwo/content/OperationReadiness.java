package com.sgr792.gwo.content;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

/** Explicit clip-time unlock markers. Missing entries preserve full action locking. */
public final class OperationReadiness {
    private OperationReadiness() {}
    public record Window(long aimMs, long fireMs) {
        public Window {
            if (aimMs < 0 || fireMs < 0 || aimMs < fireMs)
                throw new IllegalArgumentException("operation_ready requires 0 <= fire_ms <= aim_ms; aim cancellation must not bypass fire readiness");
        }
    }
    static Map<String, Window> parse(JsonObject machine) {
        if (!machine.has("operation_ready")) return Map.of();
        Map<String, Window> result = new HashMap<>();
        machine.getAsJsonObject("operation_ready").entrySet().forEach(entry -> {
            JsonObject value = entry.getValue().getAsJsonObject();
            if (entry.getKey().isBlank()) throw new IllegalArgumentException("Blank operation_ready state");
            result.put(entry.getKey(), new Window(value.get("aim_ms").getAsLong(), value.get("fire_ms").getAsLong()));
        });
        return Map.copyOf(result);
    }
    public static long timeMs(GunDefinition definition, String state, String operation, long durationMs) {
        if (definition == null || !("aim".equals(operation) || "fire".equals(operation))) return durationMs;
        Window window = definition.animationMachine().operationReady().get(state);
        if (window == null) return durationMs;
        var channel = definition.animationController().channel(state);
        double speed = channel == null ? 1.0 : Math.max(.001, channel.speed());
        long ready = (long) Math.ceil(("aim".equals(operation) ? window.aimMs() : window.fireMs()) / speed);
        if (com.sgr792.gwo.animation.WeaponAnimationNames.isReload(state) && definition.mechanics() != null) {
            var commits = definition.mechanics().actionCommitMs();
            String key = commits.containsKey(state) ? state : com.sgr792.gwo.animation.WeaponAnimationNames.hip(state);
            if (!commits.containsKey(key)) return durationMs;
            ready = Math.max(ready, definition.mechanics().commitDelayMs(key, 0));
        }
        return Math.min(durationMs, Math.max(0L, ready));
    }
}
