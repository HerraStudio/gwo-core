package com.sgr792.gwo.content;

import static com.sgr792.gwo.content.GunJsonValues.*;

import com.google.gson.JsonObject;

/** Central entry point for weapon-level and module-level optical configuration. */
final class GunOpticsDefinitionParser {
    private GunOpticsDefinitionParser() {
    }

    static Settings parse(JsonObject json) {
        return new Settings(aimReferenceSettings(json), cantedAimSettings(json));
    }

    static GunDefinition.OpticModes parseModuleModes(JsonObject module) {
        return GunModuleStateParser.parseOpticModes(module);
    }

    private static GunDefinition.AimReferenceSettings aimReferenceSettings(JsonObject json) {
        JsonObject object = object(json, "aim_reference");
        return new GunDefinition.AimReferenceSettings(
                booleanValue(object, "enabled", true),
                string(object, "align_node", "tag_align_gun"),
                string(object, "focus_node", "tag_weapon_focus"),
                decimal(object, "iron_sight_depth_offset", 0.0F, -Float.MAX_VALUE, Float.MAX_VALUE));
    }

    private static GunDefinition.CantedAimSettings cantedAimSettings(JsonObject json) {
        JsonObject object = object(json, "canted_aim");
        return new GunDefinition.CantedAimSettings(
                booleanValue(object, "enabled", false),
                string(object, "pose_node", "tag_ads"),
                string(object, "pivot_node", "tag_ads"),
                vector(object, "translation", new float[] {0.0F, 0.0F, 0.0F}),
                vector(object, "rotation", new float[] {-42.0F, 0.0F, 0.0F}),
                decimal(object, "response", 18.0F, 0.1F, 100.0F),
                decimal(object, "damping", 1.0F, 0.05F, 4.0F),
                decimal(object, "fov_multiplier", 1.0F, 0.1F, 4.0F));
    }


    record Settings(
            GunDefinition.AimReferenceSettings aimReference,
            GunDefinition.CantedAimSettings cantedAim) {
    }
}
