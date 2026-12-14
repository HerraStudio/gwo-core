package com.sgr792.gwo.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

/** Combines per-pack item declarations without copying textures between packs. */
final class AmmoIconModels {
    private AmmoIconModels() {}

    static void collect(ExternalContentPacks.PackFiles files, Map<Integer, String> icons) throws IOException {
        String path = "assets/gwo/models/item/ammo.json";
        if (!files.exists(path)) return;
        JsonObject model = files.json(path);
        if (model == null || !model.has("overrides")) return;
        for (var entry : model.getAsJsonArray("overrides")) {
            var override = entry.getAsJsonObject();
            var predicate = override.getAsJsonObject("predicate");
            if (predicate == null || !predicate.has("custom_model_data")) continue;
            int number = predicate.get("custom_model_data").getAsInt();
            String target = override.get("model").getAsString();
            // Legacy catch-all boundaries do not declare an ammunition icon.
            if (number <= 0 || target.equals("gwo:item/ammo_fallback")) continue;
            String previous = icons.putIfAbsent(number, target);
            if (previous != null && !previous.equals(target))
                throw new IOException("Conflicting ammunition icon number " + number + ": " + previous + " / " + target);
        }
    }

    static JsonObject model(Map<Integer, String> icons) {
        JsonObject result = new JsonObject();
        result.addProperty("parent", "minecraft:item/generated");
        JsonObject textures = new JsonObject();
        textures.addProperty("layer0", "minecraft:item/gold_nugget");
        result.add("textures", textures);
        TreeMap<Integer, String> thresholds = new TreeMap<>();
        icons.forEach((number, model) -> {
            thresholds.put(number, model);
            if (number < Integer.MAX_VALUE && !icons.containsKey(number + 1))
                thresholds.put(number + 1, "gwo:item/ammo_fallback");
        });
        JsonArray overrides = new JsonArray();
        thresholds.forEach((number, model) -> {
            JsonObject entry = new JsonObject(), predicate = new JsonObject();
            predicate.addProperty("custom_model_data", number);
            entry.add("predicate", predicate); entry.addProperty("model", model);
            overrides.add(entry);
        });
        result.add("overrides", overrides);
        return result;
    }
}
