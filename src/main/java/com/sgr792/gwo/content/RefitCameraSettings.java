package com.sgr792.gwo.content;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.LinkedHashMap;

/** Optional detail-camera overrides; overview remains owned by modify_screen. */
public record RefitCameraSettings(int transitionMs, Map<String, JsonObject> parts,
                                  Map<String, JsonObject> modules) {
    public static final RefitCameraSettings DEFAULT = new RefitCameraSettings(200, Map.of(), Map.of());

    public RefitCameraSettings {
        parts = copy(parts);
        modules = copy(modules);
    }

    private static Map<String, JsonObject> copy(Map<String, JsonObject> input) {
        Map<String, JsonObject> result = new LinkedHashMap<>();
        input.forEach((key, value) -> result.put(key, value.deepCopy()));
        return Map.copyOf(result);
    }

    public static RefitCameraSettings parse(JsonObject display) {
        if (!display.has("preview_camera")) return DEFAULT;
        JsonObject json = display.getAsJsonObject("preview_camera");
        int duration = json.has("transition_ms") ? json.get("transition_ms").getAsInt() : 200;
        if (duration < 0 || duration > 2000) throw new IllegalArgumentException("transition_ms must be 0..2000");
        return new RefitCameraSettings(duration, entries(json, "parts"), entries(json, "modules"));
    }

    private static Map<String, JsonObject> entries(JsonObject json, String key) {
        Map<String, JsonObject> result = new LinkedHashMap<>();
        if (json.has(key)) json.getAsJsonObject(key).entrySet().forEach(entry -> {
            JsonObject object = entry.getValue().getAsJsonObject();
            // Validate overrides at load time, not in the render loop.
            Preset.DEFAULT.overlay(object);
            result.put(entry.getKey(), object);
        });
        return result;
    }

    public Preset resolve(String category, String slot, String module) {
        Preset preset = Preset.forSlot(category, slot);
        if (parts.containsKey(slot)) preset = preset.overlay(parts.get(slot));
        if (modules.containsKey(module)) preset = preset.overlay(modules.get(module));
        return preset;
    }

    public record Preset(String anchorNode, float pitch, float yaw, float roll, float zoom,
                         float offsetX, float offsetY, float offsetZ, boolean followNodeRotation) {
        static final Preset DEFAULT = new Preset("", 0, 0, 0, 1.4F, 0, 0, 0, false);

        static Preset forSlot(String category, String slot) {
            float pitch = 0, yaw = 0, zoom = 1.4F;
            switch (slot) {
                case "stock" -> { pitch = 8; yaw = -38; zoom = 1.45F; }
                case "barrel", "muzzle" -> { pitch = -4; yaw = 35; zoom = 1.45F; }
                case "magazine", "ammo" -> { pitch = 34; zoom = 1.58F; }
                case "rear_grip" -> { pitch = 24; yaw = -18; zoom = 1.55F; }
                case "handguard", "underbarrel", "grip" -> { pitch = 20; yaw = 25; zoom = 1.5F; }
                case "sight" -> { pitch = -28; zoom = 1.55F; }
                case "laser" -> { zoom = 1.55F; }
                case "cosmetic" -> { pitch = 10; yaw = -25; zoom = 1.7F; }
                default -> { }
            }
            if ("pistol".equals(category)) zoom *= 1.1F;
            if ("light_machine_gun".equals(category) || "sniper_rifle".equals(category)) zoom *= 0.9F;
            return new Preset("", pitch, yaw, 0, zoom, 0, 0, 0, false);
        }

        Preset overlay(JsonObject json) {
            float[] rotation = vector(json, "rotation", new float[] {pitch, yaw, roll});
            float[] offset = vector(json, "offset", new float[] {offsetX, offsetY, offsetZ});
            float scale = json.has("zoom") ? number(json, "zoom", zoom) : zoom;
            if (scale < 0.1F || scale > 8) throw new IllegalArgumentException("preview camera zoom must be 0.1..8");
            return new Preset(json.has("anchor_node") ? json.get("anchor_node").getAsString() : anchorNode,
                    rotation[0], rotation[1], rotation[2], scale, offset[0], offset[1], offset[2],
                    json.has("follow_node_rotation") ? json.get("follow_node_rotation").getAsBoolean() : followNodeRotation);
        }

        private static float number(JsonObject object, String key, float fallback) {
            float value = object.has(key) ? object.get(key).getAsFloat() : fallback;
            if (!Float.isFinite(value)) throw new IllegalArgumentException("preview camera " + key + " must be finite");
            return value;
        }

        private static float[] vector(JsonObject json, String key, float[] fallback) {
            if (!json.has(key)) return fallback;
            var value = json.get(key);
            if (value.isJsonObject()) {
                JsonObject object = value.getAsJsonObject();
                return new float[] {number(object, "x", fallback[0]), number(object, "y", fallback[1]),
                        number(object, "z", fallback[2])};
            }
            var array = value.getAsJsonArray();
            if (array.size() != 3) throw new IllegalArgumentException("preview camera " + key + " requires 3 numbers");
            float[] result = new float[3];
            for (int i = 0; i < 3; i++) {
                result[i] = array.get(i).getAsFloat();
                if (!Float.isFinite(result[i])) throw new IllegalArgumentException("preview camera " + key + " must be finite");
            }
            return result;
        }
    }
}
