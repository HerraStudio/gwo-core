package com.sgr792.gwo.content;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.sgr792.gwo.content.GunDefinition.*;
import static com.sgr792.gwo.content.GunJsonValues.*;

/** Behavior-preserving extraction of GunModuleDefinitionParser responsibilities. */
final class GunModuleDefinitionParser {
    private GunModuleDefinitionParser() {}

    static ModuleTree moduleTree(JsonObject json, float animationFps) {
        JsonObject object = object(json, "modules");
        Map<String, ModuleDefinition> modules = new HashMap<>();
        object.entrySet().forEach(entry -> {
            if (!entry.getValue().isJsonObject()) return;
            JsonObject module = entry.getValue().getAsJsonObject();
            String moduleType = string(module, "type", "attachment");
            String moduleSlot = AttachmentSlot.defaultSlot(moduleType, stringOrNull(module, "slot", null));
            String anchorNode = AttachmentSlot.defaultAnchor(moduleType, moduleSlot,
                    stringOrNull(module, "anchor_node", null));
            Map<String, String> states = moduleStates(module);
            modules.put(entry.getKey(), new ModuleDefinition(
                    entry.getKey(),
                    moduleType,
                    moduleSlot,
                    booleanValue(module, "default_installed", true),
                    booleanValue(module, "embedded", false),
                    string(module, "display_name", entry.getKey()),
                    string(module, "display_name_en", string(module, "display_name", entry.getKey())),
                    resource(module, "model"),
                    resource(module, "texture"),
                    resource(module, "normal"),
                    resource(module, "specular"),
                    resource(module, "emissive"),
                    decimal(module, "emissive_strength", 0.0F, 0.0F, 16.0F),
                    resource(module, "icon_texture"),
                    resource(module, "reticle_texture"),
                    GunVisualDefinitionParser.transparentNodes(module),
                    anchorNode,
                    stringList(module, "depends_on", List.of()),
                    stringList(module, "conflicts_with", List.of()),
                    stringList(module, "parent_slots", List.of()),
                    stringList(module, "parent_types", List.of()),
                    booleanValue(module, "exclusive_slot", true),
                    states,
                    moduleTransform(module),
                    moduleProperties(module),
                    GunAnimationDefinitionParser.parseEventActions(module, animationFps),
                    string(module, "creative_id", string(module, "id", entry.getKey())),
                    integer(module, "creative_sort", 0, -1_000_000, 1_000_000),
                    booleanValue(module, "creative_hidden", false),
                    GunOpticsDefinitionParser.parseModuleModes(module)));
        });
        return new ModuleTree(Map.copyOf(modules));
    }

    static ModulePropertyModifiers moduleProperties(JsonObject json) {
        JsonObject object = object(json, "properties");
        return new ModulePropertyModifiers(
                floatMap(object, "set"),
                floatMap(object, "add"),
                floatMap(object, "multiply"));
    }

    static Map<String, String> moduleStates(JsonObject json) {
        return GunModuleStateParser.parse(json);
    }

    static ModuleTransform moduleTransform(JsonObject json) {
        JsonObject object = object(json, "states");
        return new ModuleTransform(
                vector(object, "translation", new float[] {0.0F, 0.0F, 0.0F}),
                vector(object, "rotation", new float[] {0.0F, 0.0F, 0.0F}),
                decimal(object, "scale", 1.0F, 0.001F, 1000.0F));
    }

}
