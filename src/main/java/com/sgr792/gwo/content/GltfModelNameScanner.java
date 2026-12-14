package com.sgr792.gwo.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

final class GltfModelNameScanner {
    private static final int GLB_MAGIC = 0x46546C67;
    private static final int GLB_JSON_CHUNK = 0x4E4F534A;

    private GltfModelNameScanner() {
    }

    static Set<String> names(byte[] data, String fileName) {
        if (data == null || data.length == 0) return Set.of();
        String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        try {
            String json = lowerName.endsWith(".glb") ? glbJson(data) : new String(data, StandardCharsets.UTF_8);
            if (json == null || json.isBlank()) return Set.of();
            JsonElement parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return Set.of();
            return names(parsed.getAsJsonObject());
        } catch (RuntimeException exception) {
            return Set.of();
        }
    }

    private static String glbJson(byte[] data) {
        if (data.length < 20) return null;
        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (buffer.getInt() != GLB_MAGIC) return null;
        buffer.getInt(); // version
        int totalLength = buffer.getInt();
        if (totalLength > data.length) return null;
        while (buffer.remaining() >= 8) {
            int chunkLength = buffer.getInt();
            int chunkType = buffer.getInt();
            if (chunkLength < 0 || chunkLength > buffer.remaining()) return null;
            int start = buffer.position();
            if (chunkType == GLB_JSON_CHUNK) {
                return new String(data, start, chunkLength, StandardCharsets.UTF_8).trim();
            }
            buffer.position(start + chunkLength);
        }
        return null;
    }

    private static Set<String> names(JsonObject gltf) {
        Set<String> names = new HashSet<>();
        collectNames(gltf.getAsJsonArray("nodes"), names);
        collectNames(gltf.getAsJsonArray("meshes"), names);
        return Set.copyOf(names);
    }

    private static void collectNames(JsonArray array, Set<String> names) {
        if (array == null) return;
        for (JsonElement element : array) {
            if (!element.isJsonObject()) continue;
            JsonObject object = element.getAsJsonObject();
            if (object.has("name") && object.get("name").isJsonPrimitive()) {
                String name = object.get("name").getAsString();
                if (name != null && !name.isBlank()) {
                    names.add(name);
                }
            }
        }
    }
}
