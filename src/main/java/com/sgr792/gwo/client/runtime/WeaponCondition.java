package com.sgr792.gwo.client.runtime;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Canonical condition keys shared by all weapon types and content validators. */
public final class WeaponCondition {
    private static final Set<String> BOOLEAN_KEYS = Set.of(
            "empty", "last_round", "aiming", "charged", "chamber_loaded", "cycle_required",
            "per_round", "moving", "crouching", "airborne", "sprinting", "super_sprinting",
            "alt", "nvg", "first_draw");
    private static final Set<String> NUMERIC_KEYS = Set.of("ammo", "capacity", "hand");
    private static final Map<String, Set<String>> ENUM_VALUES = Map.of(
            "fire_mode", Set.of("semi", "burst", "auto", "charge"),
            "target_fire_mode", Set.of("semi", "burst", "auto", "charge"),
            "pose", Set.of("stand", "move", "crouch", "air"),
            "melee_result", Set.of("miss", "hit", "fatal"));
    private static final Set<String> KEYS = Set.of(
            "ammo", "capacity", "empty", "last_round", "aiming", "charged",
            "chamber_loaded", "cycle_required", "per_round", "fire_mode",
            "requested_state", "selected_state", "base_state", "target_fire_mode",
            "moving", "crouching", "airborne", "sprinting", "super_sprinting",
            "pose", "alt", "nvg", "first_draw", "hand", "magazine", "melee_result");

    private WeaponCondition() {}

    public static void validate(Map<String, String> conditions, String owner) {
        if (conditions == null) return;
        for (Map.Entry<String, String> entry : conditions.entrySet()) {
            String raw = entry.getKey();
            String key = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            String path = owner == null ? "animation condition" : owner;
            if (!KEYS.contains(key) && !key.startsWith("module.")) {
                throw new IllegalArgumentException(path + " uses unknown condition key '" + raw + "'");
            }
            if (key.startsWith("module.")) continue;
            validateValue(key, entry.getValue(), path);
        }
    }

    private static void validateValue(String key, String expression, String owner) {
        String value = expression == null ? "" : expression.trim().toLowerCase(Locale.ROOT);
        if (value.isBlank()) {
            throw new IllegalArgumentException(owner + " condition '" + key + "' has a blank value");
        }
        if ("*".equals(value) || "!".equals(value)) return;
        for (String rawChoice : value.split("\\|")) {
            String choice = rawChoice.trim();
            if (choice.startsWith("!") && !choice.startsWith("!=")) choice = choice.substring(1);
            if (BOOLEAN_KEYS.contains(key)) {
                if (!"true".equals(choice) && !"false".equals(choice)) {
                    throw invalid(owner, key, expression, "expected true or false");
                }
            } else if (NUMERIC_KEYS.contains(key)) {
                String numeric = choice.replaceFirst("^(>=|<=|>|<|==|!=)", "").trim();
                try {
                    Double.parseDouble(numeric);
                } catch (NumberFormatException error) {
                    throw invalid(owner, key, expression, "expected a number or numeric comparison");
                }
            } else if (ENUM_VALUES.containsKey(key) && !ENUM_VALUES.get(key).contains(choice)) {
                throw invalid(owner, key, expression, "expected one of " + ENUM_VALUES.get(key));
            }
        }
    }

    private static IllegalArgumentException invalid(String owner, String key, String expression, String expected) {
        return new IllegalArgumentException(owner + " condition '" + key + "' has invalid value '"
                + expression + "': " + expected);
    }
}
