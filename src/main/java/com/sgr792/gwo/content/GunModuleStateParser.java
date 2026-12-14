package com.sgr792.gwo.content;

import static com.sgr792.gwo.content.GunJsonValues.*;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;

final class GunModuleStateParser {
    private static final java.util.Set<String> OPTIC_MODE_FIELDS = java.util.Set.of(
            "reticle_node", "reticle_plane_node", "reticle_depth_node", "rear_lens_node",
            "lens_node", "lens_normal_node", "lens_ads_node", "lens_far_node", "lens_hide_node",
            "lens_ads_blend_start", "lens_ads_blend_end", "lens_specular_strength", "lens_roughness",
            "reticle_texture", "reticle_mesh_prefix", "reticle_scale", "reticle_virtual_depth",
            "reticle_fixed_screen_size", "thermal",
            "reticle_emissive_strength", "reticle_glow_strength", "reticle_glow_scale",
            "parallax_strength", "reticle_stabilization", "reticle_response", "reticle_edge_fade",
            "reticle_ads_threshold", "scope_optical_mesh_prefix", "scope_stencil_node",
            "scope_relief_node", "scope_reflection_node", "scope_front_lens_node",
            "scope_rear_lens_node", "scope_reflection_texture", "scope_reflection_alpha",
            "scope_reflection_grazing_strength", "scope_eye_relief_strength", "scope_eye_relief_start",
            "scope_eye_box_scale", "scope_blackout_alpha", "scope_ads_blend_start",
            "scope_ads_blend_end", "scope_reticle_fade_start", "scope_reticle_fade_end",
            "scope_reticle_rotation_follow", "scope_reticle_focal_plane", "scope_distortion",
            "scope_chromatic_aberration", "scope_edge_blur", "scope_edge_darkening",
            "scope_brightness", "scope_contrast", "scope_saturation", "scope_tint_red",
            "scope_tint_green", "scope_tint_blue", "scope_muzzle_flash_bloom");

    private GunModuleStateParser() {
    }

    static Map<String, String> parse(JsonObject json) {
        JsonObject object = object(json, "states");
        Map<String, String> states = new HashMap<>();
        object.entrySet().forEach(entry -> {
            if (entry.getValue().isJsonPrimitive()) {
                states.put(entry.getKey(), entry.getValue().getAsString());
            }
        });
        parseSight(json, states);
        parseLaser(json, states);
        parseFlashlight(json, states);
        parseMuzzleFlash(json, states);
        parseMuzzleSmoke(json, states);
        parseSoundEvents(json, states);
        parseAmmo(json, states);
        parseAmmoSlots(json, states);
        parseCharmPhysics(json, states);
        parsePlayerAvatar(json, states);
        return Map.copyOf(states);
    }

    private static void parsePlayerAvatar(JsonObject json, Map<String, String> states) {
        JsonObject avatar = object(json, "player_avatar");
        if (avatar.entrySet().isEmpty()) return;
        states.put("player_avatar_enabled", Boolean.toString(booleanValue(avatar, "enabled", true)));
        copyString(avatar, states, "player_name", "player_avatar_name");
        copyString(avatar, states, "player_uuid", "player_avatar_uuid");
        copyStringArray(avatar, states, "head_nodes", "player_avatar_head_nodes");
        copyStringArray(avatar, states, "name_nodes", "player_avatar_name_nodes");
        if (avatar.has("name_scale")) {
            states.put("player_avatar_name_scale",
                    Float.toString(decimal(avatar, "name_scale", 1.0F, 0.1F, 4.0F)));
        }
        states.put("player_avatar_name_emissive",
                Boolean.toString(booleanValue(avatar, "name_emissive", true)));
    }

    static GunDefinition.OpticModes parseOpticModes(JsonObject json) {
        JsonObject sight = object(json, "sight");
        JsonObject optic = object(sight, "optic");
        if (optic.entrySet().isEmpty()) return null;
        JsonObject modes = object(optic, "modes");
        JsonObject holo = object(modes, "holo");
        JsonObject scope = object(modes, "scope");
        JsonObject switching = object(optic, "switch");
        if (holo.entrySet().isEmpty() || scope.entrySet().isEmpty()) {
            throw new IllegalArgumentException("sight.optic.modes must define complete holo and scope modes");
        }
        if (switching.entrySet().isEmpty()) {
            throw new IllegalArgumentException("sight.optic.switch is required");
        }
        String defaultMode = stringValue(optic, "default_mode", "holo").trim().toLowerCase(java.util.Locale.ROOT);
        if (!"holo".equals(defaultMode) && !"scope".equals(defaultMode)) {
            throw new IllegalArgumentException("sight.optic.default_mode must be holo or scope");
        }
        GunDefinition.OpticModeDefinition holoMode = parseOpticMode(holo, "holo");
        GunDefinition.OpticModeDefinition scopeMode = parseOpticMode(scope, "scope");
        GunDefinition.OpticLayout layout = GunDefinition.OpticLayout.parse(
                stringValue(switching, "layout", "flip"), "sight.optic.switch.layout");
        if (layout == GunDefinition.OpticLayout.ELECTRONIC) {
            if (scopeMode.type() != GunDefinition.OpticModeType.REFLEX || holoMode.type() != GunDefinition.OpticModeType.REFLEX) {
                throw new IllegalArgumentException("Electronic optics require two reflex modes on the same lens");
            }
        } else if (scopeMode.type() != GunDefinition.OpticModeType.MAGNIFIED) {
            throw new IllegalArgumentException("sight.optic.modes.scope.type must be magnified");
        }
        String flipBone = stringValue(switching, "flip_bone", "j_hybrid_scope");
        if (layout == GunDefinition.OpticLayout.FLIP && flipBone.isBlank()) {
            throw new IllegalArgumentException("sight.optic.switch.flip_bone is required for flip optics");
        }
        return new GunDefinition.OpticModes(
                defaultMode,
                holoMode,
                scopeMode,
                new GunDefinition.OpticSwitchDefinition(
                        layout,
                        flipBone,
                        AxisDirection.parse(stringValue(switching, "flip_axis", "+x"),
                                "sight.optic.switch.flip_axis").id(),
                        decimal(switching, "flip_degrees", 90.0F, -360.0F, 360.0F),
                        decimal(switching, "transition_seconds", 0.20F, 0.01F, 2.0F),
                        decimal(switching, "fov_transition_seconds", 0.24F, 0.01F, 2.0F),
                        decimal(switching, "view_transition_seconds", 0.20F, 0.01F, 2.0F),
                        decimal(switching, "optical_commit_weight", 0.95F, 0.5F, 1.0F),
                        parseCurve(stringValue(switching, "curve", "ease_out_cubic"))));
    }

    private static GunDefinition.OpticModeDefinition parseOpticMode(JsonObject object, String id) {
        String path = "sight.optic.modes." + id;
        GunDefinition.OpticModeType type = GunDefinition.OpticModeType.parse(
                stringValue(object, "type", "holo".equals(id) ? "reflex" : "magnified"),
                path + ".type");
        float zoom = decimal(object, "zoom", 1.0F, 1.0F, 64.0F);
        Map<String, String> states = new HashMap<>();
        for (var entry : object.entrySet()) {
            String key = entry.getKey();
            if ("type".equals(key) || "zoom".equals(key)) continue;
            if (!OPTIC_MODE_FIELDS.contains(key)) {
                throw new IllegalArgumentException(path + "." + key + " is not a supported optical field");
            }
            if (!entry.getValue().isJsonPrimitive()) {
                throw new IllegalArgumentException(path + "." + key + " must be a primitive value");
            }
            states.put(key, entry.getValue().getAsString());
        }
        for (String required : java.util.List.of("reticle_node", "lens_node", "reticle_texture")) {
            if (states.getOrDefault(required, "").isBlank()) {
                throw new IllegalArgumentException(path + "." + required + " is required");
            }
        }
        if (type == GunDefinition.OpticModeType.MAGNIFIED
                && states.getOrDefault("scope_stencil_node", "").isBlank()) {
            throw new IllegalArgumentException(path + ".scope_stencil_node is required for magnified optics");
        }
        return new GunDefinition.OpticModeDefinition(id, type, zoom, Map.copyOf(states));
    }

    private static String parseCurve(String value) {
        String curve = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("linear", "smoothstep", "ease_in_out_cubic", "ease_out_cubic").contains(curve)) {
            throw new IllegalArgumentException("sight.optic.switch.curve must be linear, smoothstep, "
                    + "ease_in_out_cubic or ease_out_cubic");
        }
        return curve;
    }

    /** Parses only cartridge marker layout settings authored on a root gun render definition. */
    static Map<String, String> parseAmmoSlotStates(JsonObject json) {
        Map<String, String> states = new HashMap<>();
        parseAmmoSlots(json, states);
        return Map.copyOf(states);
    }

    /** Parses a gun-specific collision proxy that overrides only the installed charm's body collision. */
    static Map<String, String> parseCharmCollisionStates(JsonObject json) {
        JsonObject collision = object(json, "charm_collision");
        if (collision.entrySet().isEmpty()) return Map.of();
        Map<String, String> states = new HashMap<>();
        if (collision.has("anchor_bone")) {
            states.put("charm_physics_collision_anchor_bone",
                    stringValue(collision, "anchor_bone", ""));
        }
        copyDecimalArray(collision, states, "collision_radii", "charm_physics_collision_radii");
        parseColliders(collision, states);
        return Map.copyOf(states);
    }

    private static void parseCharmPhysics(JsonObject json, Map<String, String> states) {
        JsonObject physics = object(json, "charm_physics");
        if (physics.entrySet().isEmpty()) return;
        states.put("charm_physics_enabled", Boolean.toString(booleanValue(physics, "enabled", true)));
        states.put("charm_physics_root_bone", stringValue(physics, "root_bone", "tag_cosmetic"));
        copyStringArray(physics, states, "bones", "charm_physics_bones");
        states.put("charm_physics_gravity", Float.toString(decimal(physics, "gravity", 1.0F, 0.0F, 8.0F)));
        states.put("charm_physics_velocity_damping", Float.toString(
                decimal(physics, "velocity_damping", 0.10F, 0.0F, 0.99F)));
        states.put("charm_physics_linear_inertia", Float.toString(
                decimal(physics, "linear_inertia", 0.75F, 0.0F, 1.0F)));
        states.put("charm_physics_angular_inertia", Float.toString(
                decimal(physics, "angular_inertia", 0.85F, 0.0F, 1.0F)));
        states.put("charm_physics_constraint_iterations", Integer.toString(
                integer(physics, "constraint_iterations", 3, 1, 8)));
        states.put("charm_physics_max_angle", Float.toString(
                decimal(physics, "max_angle", 58.0F, 1.0F, 179.0F)));
        states.put("charm_physics_distance_compliance", Float.toString(
                decimal(physics, "distance_compliance", 0.000002F, 0.0F, 1.0F)));
        states.put("charm_physics_bend_compliance", Float.toString(
                decimal(physics, "bend_compliance", 0.0005F, 0.0F, 1.0F)));
        states.put("charm_physics_terminal_mass", Float.toString(
                decimal(physics, "terminal_mass", 2.5F, 0.1F, 100.0F)));
        states.put("charm_physics_collision_friction", Float.toString(
                decimal(physics, "collision_friction", 0.45F, 0.0F, 1.0F)));
        states.put("charm_physics_collision_restitution", Float.toString(
                decimal(physics, "collision_restitution", 0.05F, 0.0F, 1.0F)));
        states.put("charm_physics_first_person", Boolean.toString(
                booleanValue(physics, "first_person", true)));
        states.put("charm_physics_third_person", Boolean.toString(
                booleanValue(physics, "third_person", true)));
        states.put("charm_physics_stowed", Boolean.toString(booleanValue(physics, "stowed", true)));
        states.put("charm_physics_max_render_distance", Float.toString(
                decimal(physics, "max_render_distance", 32.0F, 1.0F, 256.0F)));
        states.put("charm_physics_reset_distance", Float.toString(
                decimal(physics, "reset_distance", 1.5F, 0.1F, 64.0F)));
        copyDecimalArray(physics, states, "collision_radii", "charm_physics_collision_radii");
        states.put("charm_physics_collision_anchor_bone",
                stringValue(physics, "collision_anchor_bone", ""));
        parseColliders(physics, states);
        if (physics.has("collision_probes") && physics.get("collision_probes").isJsonArray()) {
            int index = 0;
            for (var value : physics.getAsJsonArray("collision_probes")) {
                if (!value.isJsonObject()) continue;
                JsonObject probe = value.getAsJsonObject();
                String prefix = "charm_physics_probe_" + index + "_";
                states.put(prefix + "bone", stringValue(probe, "bone", ""));
                copyDecimalArray(probe, states, "offset", prefix + "offset");
                states.put(prefix + "radius", Float.toString(
                        decimal(probe, "radius", 0.1F, 0.001F, 64.0F)));
                index++;
            }
            states.put("charm_physics_probe_count", Integer.toString(index));
        }
    }

    private static void parseColliders(JsonObject physics, Map<String, String> states) {
        if (physics.has("colliders") && physics.get("colliders").isJsonArray()) {
            int index = 0;
            for (var value : physics.getAsJsonArray("colliders")) {
                if (!value.isJsonObject()) continue;
                JsonObject collider = value.getAsJsonObject();
                String prefix = "charm_physics_collider_" + index + "_";
                states.put(prefix + "type", stringValue(collider, "type", "sphere"));
                copyDecimalArray(collider, states, "center", prefix + "center");
                copyDecimalArray(collider, states, "point", prefix + "point");
                copyDecimalArray(collider, states, "normal", prefix + "normal");
                copyDecimalArray(collider, states, "from", prefix + "from");
                copyDecimalArray(collider, states, "to", prefix + "to");
                copyDecimalArray(collider, states, "min", prefix + "min");
                copyDecimalArray(collider, states, "max", prefix + "max");
                if (collider.has("radius") && collider.get("radius").isJsonPrimitive()) {
                    states.put(prefix + "radius", Float.toString(
                            decimal(collider, "radius", 0.1F, 0.001F, 64.0F)));
                }
                index++;
            }
            states.put("charm_physics_collider_count", Integer.toString(index));
        }
    }

    private static void copyDecimalArray(JsonObject source, Map<String, String> target,
                                         String sourceKey, String targetKey) {
        if (!source.has(sourceKey) || !source.get(sourceKey).isJsonArray()) return;
        java.util.List<String> values = new java.util.ArrayList<>();
        source.getAsJsonArray(sourceKey).forEach(value -> {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                values.add(Float.toString(value.getAsFloat()));
            }
        });
        target.put(targetKey, String.join(",", values));
    }

    private static void parseAmmoSlots(JsonObject json, Map<String, String> states) {
        JsonObject slots = object(json, "ammo_slots");
        if (slots.entrySet().isEmpty()) return;
        copyString(slots, states, "marker_prefix", "ammo_slot_marker_prefix");
        copyString(slots, states, "marker_suffix", "ammo_slot_marker_suffix");
        copyString(slots, states, "hand", "ammo_slot_hand");
        copyString(slots, states, "cartridge_scale", "ammo_slot_cartridge_scale");
        copyString(slots, states, "magazine_in_gun_root", "ammo_slot_magazine_in_gun_root");
        copyStringArray(slots, states, "magazine_in_gun_nodes", "ammo_slot_magazine_in_gun_nodes");
        copyString(slots, states, "magazine_in_hand_root", "ammo_slot_magazine_in_hand_root");
        copyStringArray(slots, states, "magazine_in_hand_nodes", "ammo_slot_magazine_in_hand_nodes");
        copyString(slots, states, "magazine_in_hand_visible_actions", "magazine_in_hand_visible_actions");
        copyString(slots, states, "chamber_root", "ammo_slot_chamber_root");
        copyString(slots, states, "direct_chamber_visible_frame", "ammo_slot_direct_chamber_visible_frame");
        copyStringArray(slots, states, "chamber_nodes", "ammo_slot_chamber_nodes");
        copyString(slots, states, "fill_order", "ammo_slot_fill_order");
        if (slots.has("expected_slots") && slots.get("expected_slots").isJsonPrimitive()) {
            states.put("ammo_slot_expected_slots", Integer.toString(
                    Math.max(0, slots.get("expected_slots").getAsInt())));
        }
    }

    private static void parseAmmo(JsonObject json, Map<String, String> states) {
        copyString(json, states, "ammo_family");
        JsonObject ammo = object(json, "ammo");
        if (ammo.entrySet().isEmpty()) return;
        copyString(ammo, states, "family", "ammo_family");
        copyString(ammo, states, "default", "default_ammo");
        copyStringArray(ammo, states, "accepted", "accepted_ammo");
        copyStringArray(ammo, states, "accepted_families", "accepted_ammo_families");
    }

    private static void copyString(JsonObject source, Map<String, String> target,
                                   String sourceKey, String targetKey) {
        if (source.has(sourceKey) && source.get(sourceKey).isJsonPrimitive()) {
            target.put(targetKey, source.get(sourceKey).getAsString());
        }
    }

    private static void copyStringArray(JsonObject source, Map<String, String> target,
                                        String sourceKey, String targetKey) {
        if (!source.has(sourceKey) || !source.get(sourceKey).isJsonArray()) return;
        java.util.List<String> values = new java.util.ArrayList<>();
        source.getAsJsonArray(sourceKey).forEach(value -> {
            if (value.isJsonPrimitive()) values.add(value.getAsString());
        });
        target.put(targetKey, String.join(",", values));
    }

    private static void parseFlashlight(JsonObject json, Map<String, String> states) {
        JsonObject light = object(json, "flashlight");
        if (light.entrySet().isEmpty()) return;
        states.put("flashlight_enabled", Boolean.toString(booleanValue(light, "enabled", true)));
        states.put("flashlight_emitter_node", stringValue(light, "emitter_node", "tag_laser"));
        states.put("flashlight_forward_axis", AxisDirection.parse(
                stringValue(light, "forward_axis", "+x"), "flashlight.forward_axis").id());
        states.put("flashlight_range", Float.toString(decimal(light, "range", 24F, 1F, 64F)));
        states.put("flashlight_intensity", Float.toString(decimal(light, "intensity", 1.8F, 0F, 8F)));
        states.put("flashlight_inner_angle", Float.toString(decimal(light, "inner_angle", 12F, 1F, 60F)));
        states.put("flashlight_outer_angle", Float.toString(decimal(light, "outer_angle", 24F, 2F, 75F)));
        String color = stringValue(light, "color", "#fff5e0");
        if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("flashlight.color must be #RRGGBB");
        states.put("flashlight_color", color);
        states.put("flashlight_hotspot", Float.toString(decimal(light, "hotspot", 0.35F, 0F, 2F)));
        states.put("flashlight_edge_softness", Float.toString(decimal(light, "edge_softness", 1F, 0.25F, 4F)));
        states.put("flashlight_distance_falloff", Float.toString(decimal(light, "distance_falloff", 0.025F, 0.001F, 1F)));
        states.put("flashlight_first_person", Boolean.toString(booleanValue(light, "first_person", true)));
        states.put("flashlight_third_person", Boolean.toString(booleanValue(light, "third_person", true)));
    }

    private static void parseLaser(JsonObject json, Map<String, String> states) {
        JsonObject laser = object(json, "laser");
        if (laser.entrySet().isEmpty()) return;
        states.put("laser_enabled", Boolean.toString(booleanValue(laser, "enabled", true)));
        states.put("laser_emitter_node", stringValue(laser, "emitter_node", "tag_laser"));
        states.put("laser_color", stringValue(laser, "color", "#ff2020"));
        states.put("laser_forward_axis", AxisDirection.parse(
                stringValue(laser, "forward_axis", "+x"), "laser.forward_axis").id());
        states.put("laser_range", Float.toString(decimal(laser, "range", 64.0F, 0.5F, 256.0F)));
        states.put("laser_zero_distance", Float.toString(decimal(laser, "zero_distance", 25.0F, 0.0F, 256.0F)));
        states.put("laser_zero_reference_node", stringValue(laser, "zero_reference_node", "tag_flash"));
        states.put("laser_zero_reference_axis", AxisDirection.parse(
                stringValue(laser, "zero_reference_axis", "+x"), "laser.zero_reference_axis").id());
        states.put("laser_beam_width", Float.toString(decimal(laser, "beam_width", 0.006F, 0.0005F, 0.1F)));
        states.put("laser_beam_alpha", Float.toString(decimal(laser, "beam_alpha", 0.28F, 0.0F, 1.0F)));
        states.put("laser_dot_size", Float.toString(decimal(laser, "dot_size", 0.018F, 0.002F, 0.25F)));
        states.put("laser_dot_alpha", Float.toString(decimal(laser, "dot_alpha", 0.95F, 0.0F, 1.0F)));
        states.put("laser_first_person", Boolean.toString(booleanValue(laser, "first_person", true)));
        states.put("laser_third_person", Boolean.toString(booleanValue(laser, "third_person", true)));
    }

    private static void parseSight(JsonObject json, Map<String, String> states) {
        JsonObject sight = object(json, "sight");
        if (sight.entrySet().isEmpty()) return;
        if (sight.has("hybrid")) {
            throw new IllegalArgumentException("sight.hybrid has been removed; use sight.optic");
        }
        states.put("use_as_sight", Boolean.toString(booleanValue(sight, "enabled", true)));
        states.put("default_sight", Boolean.toString(booleanValue(sight, "default", false)));
        if (sight.has("zoom")) {
            states.put("sight_zoom", Float.toString(decimal(sight, "zoom", 1.0F, 1.0F, 64.0F)));
        }
        copyDecimal(sight, states, "scope_rate", 1.0F, 1.0F, 64.0F);
        copyDecimal(sight, states, "ads_z_compensation", 1.0F, 0.1F, 32.0F);
        if (sight.has("ads_depth_offset")) {
            float offset = sight.get("ads_depth_offset").getAsFloat();
            if (!Float.isFinite(offset)) throw new IllegalArgumentException("sight.ads_depth_offset must be finite");
            states.put("ads_depth_offset", Float.toString(offset));
        }
        parseSightNodes(sight, states);
        parseReticle(sight, states);
        parseScopeOptics(sight, states);
        parseScopeEffects(sight, states);
        parseReticlePreview(sight, states);
        if (sight.has("type") && sight.get("type").isJsonPrimitive()) {
            states.put("sight_type", sight.get("type").getAsString());
        }
    }

    private static void parseSightNodes(JsonObject sight, Map<String, String> states) {
        if (sight.has("reticle_node") && sight.get("reticle_node").isJsonPrimitive()) {
            states.put("reticle_node", sight.get("reticle_node").getAsString());
        } else if (sight.has("enabled") && sight.get("enabled").getAsBoolean()) {
            states.put("reticle_node", "tag_reticle_attach");
        }
        copyString(sight, states, "lens_node");
        copyString(sight, states, "lens_normal_node");
        copyString(sight, states, "lens_ads_node");
        copyString(sight, states, "lens_far_node");
        copyDecimal(sight, states, "lens_ads_blend_start", 0.70F, 0.0F, 1.0F);
        copyDecimal(sight, states, "lens_ads_blend_end", 0.95F, 0.0F, 1.0F);
        if (sight.has("lens_hide_node") && sight.get("lens_hide_node").isJsonPrimitive()) {
            states.put("lens_hide_node", sight.get("lens_hide_node").getAsString());
        } else if (sight.has("enabled") && sight.get("enabled").getAsBoolean()) {
            states.put("lens_hide_node", "tag_lense_hide");
        }
    }

    private static void parseReticle(JsonObject sight, Map<String, String> states) {
        copyString(sight, states, "reticle_mesh_prefix");
        copyString(sight, states, "reticle_texture");
        copyDecimal(sight, states, "reticle_emissive_strength", 1.5F, 0.0F, 16.0F);
        copyDecimal(sight, states, "reticle_glow_strength", 0.0F, 0.0F, 4.0F);
        copyDecimal(sight, states, "reticle_glow_scale", 1.8F, 1.0F, 4.0F);
        copyDecimal(sight, states, "reticle_scale", 1.0F, 0.05F, 8.0F);
        copyDecimal(sight, states, "reticle_virtual_depth", 1.0F, 0.01F, 64.0F);
        copyString(sight, states, "reticle_depth_node");
        copyString(sight, states, "reticle_plane_node");
        copyString(sight, states, "rear_lens_node");
        if (sight.has("projected_reticle")) {
            states.put("projected_reticle", Boolean.toString(booleanValue(sight, "projected_reticle", false)));
        }
        copyDecimal(sight, states, "parallax_strength", 1.0F, 0.0F, 2.0F);
        copyDecimal(sight, states, "reticle_edge_fade", 0.25F, 0.01F, 1.0F);
        copyDecimal(sight, states, "reticle_stabilization", 0.68F, 0.0F, 1.0F);
        copyDecimal(sight, states, "reticle_response", 0.0F, 0.0F, 60.0F);
        copyDecimal(sight, states, "lens_specular_strength", 0.85F, 0.0F, 4.0F);
        copyDecimal(sight, states, "lens_roughness", 0.12F, 0.01F, 1.0F);
        copyDecimal(sight, states, "reticle_ads_threshold", 0.90F, 0.0F, 1.0F);
    }

    private static void parseScopeOptics(JsonObject sight, Map<String, String> states) {
        copyString(sight, states, "scope_optical_mesh_prefix");
        copyString(sight, states, "scope_stencil_node");
        copyString(sight, states, "scope_relief_node");
        copyString(sight, states, "scope_reflection_node");
        copyString(sight, states, "scope_front_lens_node");
        copyString(sight, states, "scope_rear_lens_node");
        copyString(sight, states, "scope_reflection_texture");
        copyDecimal(sight, states, "scope_reflection_alpha", 0.35F, 0.0F, 1.0F);
        copyDecimal(sight, states, "scope_eye_relief_strength", 1.0F, 0.0F, 4.0F);
        copyDecimal(sight, states, "scope_eye_relief_start", 0.18F, 0.0F, 1.0F);
        copyDecimal(sight, states, "scope_eye_box_scale", 1.05F, 0.25F, 3.0F);
        copyDecimal(sight, states, "scope_blackout_alpha", 1.0F, 0.0F, 1.0F);
        copyDecimal(sight, states, "scope_ads_blend_start", 0.55F, 0.0F, 1.0F);
        copyDecimal(sight, states, "scope_ads_blend_end", 0.92F, 0.0F, 1.0F);
        copyDecimal(sight, states, "scope_reticle_fade_start", 0.72F, 0.0F, 1.0F);
        copyDecimal(sight, states, "scope_reticle_fade_end", 0.94F, 0.0F, 1.0F);
        if (sight.has("scope_reticle_rotation_follow")) {
            states.put("scope_reticle_rotation_follow", Float.toString(decimal(
                    sight, "scope_reticle_rotation_follow", 1.0F, 0.0F, 1.0F)));
        }
        if (sight.has("scope_reflection_grazing_strength")) {
            states.put("scope_reflection_grazing_strength", Float.toString(decimal(
                    sight, "scope_reflection_grazing_strength", 0.75F, 0.0F, 4.0F)));
        }
        copyString(sight, states, "scope_reticle_focal_plane");
    }

    private static void parseScopeEffects(JsonObject sight, Map<String, String> states) {
        for (String key : java.util.List.of("scope_distortion", "scope_chromatic_aberration",
                "scope_edge_blur", "scope_edge_darkening", "scope_brightness", "scope_contrast",
                "scope_saturation", "scope_tint_red", "scope_tint_green", "scope_tint_blue",
                "scope_muzzle_flash_bloom")) {
            if (!sight.has(key)) continue;
            float fallback = switch (key) {
                case "scope_distortion" -> 0.075F;
                case "scope_chromatic_aberration", "scope_edge_blur" -> 0.8F;
                case "scope_edge_darkening" -> 0.12F;
                case "scope_muzzle_flash_bloom" -> 0.18F;
                case "scope_brightness", "scope_saturation", "scope_tint_red",
                     "scope_tint_green", "scope_tint_blue" -> 0.96F;
                case "scope_contrast" -> 1.04F;
                default -> 1.0F;
            };
            float maximum = switch (key) {
                case "scope_distortion" -> 0.5F;
                case "scope_chromatic_aberration", "scope_edge_blur" -> 4.0F;
                default -> 2.0F;
            };
            states.put(key, Float.toString(decimal(sight, key, fallback, 0.0F, maximum)));
        }
    }

    private static void copyDecimal(JsonObject source, Map<String, String> states, String key,
                                    float fallback, float min, float max) {
        if (source.has(key)) {
            states.put(key, Float.toString(decimal(source, key, fallback, min, max)));
        }
    }

    private static void parseReticlePreview(JsonObject sight, Map<String, String> states) {
        JsonObject preview = object(sight, "reticle_preview");
        if (preview.entrySet().isEmpty()) return;
        JsonObject crop = object(preview, "crop");
        states.put("reticle_preview_scale", Float.toString(
                decimal(preview, "display_scale", 1.0F, 0.1F, 1.0F)));
        states.put("reticle_preview_u", Integer.toString(integer(crop, "u", 0, 0, 16384)));
        states.put("reticle_preview_v", Integer.toString(integer(crop, "v", 0, 0, 16384)));
        states.put("reticle_preview_width", Integer.toString(integer(crop, "width", 256, 1, 16384)));
        states.put("reticle_preview_height", Integer.toString(integer(crop, "height", 256, 1, 16384)));
        states.put("reticle_preview_texture_width", Integer.toString(integer(preview, "texture_width", 256, 1, 16384)));
        states.put("reticle_preview_texture_height", Integer.toString(integer(preview, "texture_height", 256, 1, 16384)));
    }

    private static void parseMuzzleFlash(JsonObject json, Map<String, String> states) {
        JsonObject muzzleFlash = object(json, "muzzle_flash");
        if (muzzleFlash.entrySet().isEmpty()) return;
        float scale = decimal(muzzleFlash, "scale", 2.0F, 0.001F, 1000.0F);
        states.put("muzzle_flash_override", Boolean.toString(booleanValue(muzzleFlash, "override", true)));
        states.put("muzzle_flash_enabled", Boolean.toString(booleanValue(muzzleFlash, "enabled", true)));
        states.put("muzzle_flash_flame_particles",
                Integer.toString(integer(muzzleFlash, "flame_particles", 4, 0, 64)));
        states.put("muzzle_flash_flame_speed",
                Float.toString(decimal(muzzleFlash, "flame_speed", 0.075F, 0.0F, 10.0F)));
        states.put("muzzle_flash_scale", Float.toString(scale));
        states.put("muzzle_flash_flame_scale",
                Float.toString(decimal(muzzleFlash, "flame_scale", 1.0F, 0.001F, 1000.0F)));
        states.put("muzzle_flash_flame_alpha",
                Float.toString(decimal(muzzleFlash, "flame_alpha", 0.9F, 0.0F, 1.0F)));
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_front_texture");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_side_texture");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_columns");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_rows");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_frames");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_fps");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_duration_ms");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_front_scale");
        copyMuzzleVisualState(muzzleFlash, states, "muzzle_flash", "flame_side_scale");
    }

    private static void parseMuzzleSmoke(JsonObject json, Map<String, String> states) {
        JsonObject muzzleSmoke = object(json, "muzzle_smoke");
        if (muzzleSmoke.entrySet().isEmpty()) return;
        states.put("muzzle_smoke_override", Boolean.toString(booleanValue(muzzleSmoke, "override", true)));
        states.put("muzzle_smoke_enabled", Boolean.toString(booleanValue(muzzleSmoke, "enabled", true)));
        states.put("muzzle_smoke_particles",
                Integer.toString(integer(muzzleSmoke, "smoke_particles", 6, 0, 64)));
        states.put("muzzle_smoke_speed",
                Float.toString(decimal(muzzleSmoke, "smoke_speed", 0.028F, 0.0F, 10.0F)));
        states.put("muzzle_smoke_spread",
                Float.toString(decimal(muzzleSmoke, "spread", 0.018F, 0.0F, 10.0F)));
        states.put("muzzle_smoke_scale",
                Float.toString(decimal(muzzleSmoke, "smoke_scale", 1.0F, 0.001F, 1000.0F)));
        states.put("muzzle_smoke_alpha",
                Float.toString(decimal(muzzleSmoke, "smoke_alpha", 1.0F, 0.0F, 1.0F)));
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_puff_texture");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_puff_columns");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_puff_rows");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_puff_frames");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_puff_fps");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_puff_duration_ms");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_sustained_texture");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_sustained_columns");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_sustained_rows");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_sustained_frames");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_sustained_fps");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_sustained_duration_ms");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_density_per_shot");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_max_density");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_sustained_shots");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_render_scale");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_max_particles_first_person");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_drag");
        copyMuzzleSmokeVisualState(muzzleSmoke, states, "smoke_buoyancy");
    }

    private static void copyMuzzleVisualState(JsonObject source, Map<String, String> states,
                                              String prefix, String key) {
        if (source.has(key) && source.get(key).isJsonPrimitive()) {
            states.put(prefix + "_" + key, source.get(key).getAsString());
        }
    }

    private static void copyMuzzleSmokeVisualState(JsonObject source, Map<String, String> states, String key) {
        if (source.has(key) && source.get(key).isJsonPrimitive()) {
            states.put("muzzle_smoke_" + key.substring("smoke_".length()), source.get(key).getAsString());
        }
    }

    private static void parseSoundEvents(JsonObject json, Map<String, String> states) {
        JsonObject sounds = object(json, "sound_events");
        if (sounds.has("fire") && sounds.get("fire").isJsonPrimitive()) {
            states.put("fire_sound", sounds.get("fire").getAsString());
        }
        if (sounds.has("fire_ads") && sounds.get("fire_ads").isJsonPrimitive()) {
            states.put("fire_ads_sound", sounds.get("fire_ads").getAsString());
        }
        if (sounds.has("fire_auto") && sounds.get("fire_auto").isJsonPrimitive()) {
            states.put("fire_auto_sound", sounds.get("fire_auto").getAsString());
        }
        if (sounds.has("fire_auto_ads") && sounds.get("fire_auto_ads").isJsonPrimitive()) {
            states.put("fire_auto_ads_sound", sounds.get("fire_auto_ads").getAsString());
        }
        if (sounds.has("fire_last") && sounds.get("fire_last").isJsonPrimitive()) {
            states.put("fire_last_sound", sounds.get("fire_last").getAsString());
        }
        if (sounds.has("fire_last_ads") && sounds.get("fire_last_ads").isJsonPrimitive()) {
            states.put("fire_last_ads_sound", sounds.get("fire_last_ads").getAsString());
        }
        if (sounds.has("fire_interrupt") && sounds.get("fire_interrupt").isJsonPrimitive()) {
            states.put("fire_interrupt_sound", sounds.get("fire_interrupt").getAsString());
        }
        if (sounds.has("dry_fire") && sounds.get("dry_fire").isJsonPrimitive()) {
            states.put("dry_fire_sound", sounds.get("dry_fire").getAsString());
        }
        if (sounds.has("dry_fire_ads") && sounds.get("dry_fire_ads").isJsonPrimitive()) {
            states.put("dry_fire_ads_sound", sounds.get("dry_fire_ads").getAsString());
        }
    }


    private static void copyString(JsonObject source, Map<String, String> destination, String key) {
        if (source.has(key) && source.get(key).isJsonPrimitive()) {
            destination.put(key, source.get(key).getAsString());
        }
    }

    private static String stringValue(JsonObject json, String key, String fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback;
    }

    private static boolean booleanValue(JsonObject json, String key, boolean fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsBoolean() : fallback;
    }

    private static int integer(JsonObject json, String key, int fallback, int min, int max) {
        int value = json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : fallback;
        return Math.max(min, Math.min(max, value));
    }

    private static float decimal(JsonObject json, String key, float fallback, float min, float max) {
        float value = json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsFloat() : fallback;
        return Math.max(min, Math.min(max, value));
    }
}
