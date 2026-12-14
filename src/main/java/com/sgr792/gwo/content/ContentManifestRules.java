package com.sgr792.gwo.content;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;

/** Canonical network identity. Unknown fields stay authoritative, including in render files. */
final class ContentManifestRules {
    private static final Set<String> DISPLAY_TRANSFORMS = Set.of(
            "first_person", "ground", "fixed", "modify_screen", "sprinting", "offhand_stowed",
            "third_person_pose.gun.lowered", "third_person_pose.gun.raised");
    private ContentManifestRules() {}

    static boolean participates(String path, Set<String> extensions) {
        if (path.startsWith("META-INF/") || path.startsWith("blob/")) return false;
        if (path.endsWith(".lua")) return true; // Animation scripts contain gameplay timing too.
        return (!path.startsWith("assets/") || path.matches("assets/[^/]+/sounds\\.json"))
                && extensions.stream().anyMatch(path::endsWith);
    }

    static byte[] canonicalBytes(String path, byte[] bytes) throws IOException {
        if (!path.endsWith(".json") && !path.endsWith(".mcmeta")) return bytes;
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
            JsonReader reader = new JsonReader(new StringReader(text));
            reader.setLenient(false);
            JsonElement root = read(reader, 0);
            if (reader.peek() != JsonToken.END_DOCUMENT)
                throw new IOException("Expected one JSON value");
            // Minecraft's data codecs also accept arrays and scalar registry values.
            // Their schema belongs to the data loader; GWO definitions require objects.
            boolean data = path.startsWith("data/") && path.endsWith(".json");
            if (!data && !root.isJsonObject()) throw new IOException("Expected one JSON object");
            boolean weapon = path.startsWith("weapons/") || path.startsWith("attachments/");
            return canonical(root, "", weapon).toString().getBytes(StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException failure) {
            throw new InvalidConfiguration("Invalid content configuration: " + path, failure);
        }
    }

    private static JsonElement read(JsonReader reader, int depth) throws IOException {
        if (depth > 64) throw new IOException("JSON nesting exceeds limit");
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                JsonObject object = new JsonObject(); reader.beginObject();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if (object.has(name)) throw new IOException("Duplicate JSON field: " + name);
                    object.add(name, read(reader, depth + 1));
                }
                reader.endObject(); yield object;
            }
            case BEGIN_ARRAY -> {
                JsonArray array = new JsonArray(); reader.beginArray();
                while (reader.hasNext()) array.add(read(reader, depth + 1));
                reader.endArray(); yield array;
            }
            case STRING -> new JsonPrimitive(reader.nextString());
            case NUMBER -> new JsonPrimitive(new BigDecimal(reader.nextString()).stripTrailingZeros());
            case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
            case NULL -> { reader.nextNull(); yield JsonNull.INSTANCE; }
            default -> throw new IOException("Invalid JSON token");
        };
    }

    private static JsonElement canonical(JsonElement value, String path, boolean weapon) throws IOException {
        if (value.isJsonObject()) {
            JsonObject result = new JsonObject();
            JsonObject object = value.getAsJsonObject();
            for (String name : new TreeSet<>(object.keySet())) {
                String childPath = path.isEmpty() ? name : path + "." + name;
                JsonElement child = object.get(name);
                if (weapon && presentation(childPath, child)) continue;
                JsonElement normalized = canonical(child, childPath, weapon);
                if (weapon && normalized.isJsonObject() && normalized.getAsJsonObject().isEmpty()
                        && presentationContainer(childPath)) continue;
                result.add(name, normalized);
            }
            return result;
        }
        if (value.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement item : value.getAsJsonArray()) result.add(canonical(item, path + "[]", weapon));
            return result;
        }
        return value;
    }

    private static boolean presentationContainer(String path) {
        return path.equals("camera") || DISPLAY_TRANSFORMS.contains(path)
                || path.equals("third_person_pose.gun") || path.equals("third_person_pose");
    }

    private static boolean presentation(String path, JsonElement value) throws IOException {
        if (path.equals("camera.model_fov")) { number(value, 1, 179); return true; }
        int dot = path.lastIndexOf('.');
        if (dot < 0 || !DISPLAY_TRANSFORMS.contains(path.substring(0, dot))) return false;
        return switch (path.substring(dot + 1)) {
            case "scale" -> { number(value, .001, path.startsWith("offhand_stowed.") ? 16 : 1000); yield true; }
            case "translation", "rotation" -> { vector(value); yield true; }
            default -> false;
        };
    }

    private static void vector(JsonElement value) throws IOException {
        if (value.isJsonArray() && value.getAsJsonArray().size() == 3) {
            for (JsonElement coordinate : value.getAsJsonArray()) number(coordinate, -Float.MAX_VALUE, Float.MAX_VALUE);
        } else if (value.isJsonObject() && value.getAsJsonObject().keySet().stream().allMatch(Set.of("x", "y", "z")::contains)) {
            for (var coordinate : value.getAsJsonObject().entrySet()) number(coordinate.getValue(), -Float.MAX_VALUE, Float.MAX_VALUE);
        } else throw new IOException("Expected a three-component display vector");
    }

    private static void number(JsonElement value, double minimum, double maximum) throws IOException {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new IOException("Expected a display number");
        double number = value.getAsDouble();
        if (!Double.isFinite(number) || number < minimum || number > maximum) throw new IOException("Display number out of range");
    }

    static final class InvalidConfiguration extends IOException {
        InvalidConfiguration(String message, Throwable cause) { super(message, cause); }
    }
}
