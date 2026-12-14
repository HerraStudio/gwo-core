package com.sgr792.gwo.content;

import com.sgr792.gwo.item.FireMode;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.sgr792.gwo.content.GunDefinition.*;
import static com.sgr792.gwo.content.GunJsonValues.*;

/** Behavior-preserving extraction of GunMechanicsDefinitionParser responsibilities. */
final class GunMechanicsDefinitionParser {
    private GunMechanicsDefinitionParser() {}

    static MechanicsSettings mechanicsSettings(JsonObject json) {
        for (String removed : List.of("rpm", "shot_cooldown_ms", "automatic_interval_ms",
                "shot_cooldown_ticks", "automatic_interval_ticks")) {
            if (json.has(removed)) {
                throw new IllegalArgumentException("Top-level " + removed
                        + " was removed; move weapon timing to mechanics");
            }
        }
        JsonObject mechanics = object(json, "mechanics");
        int rpm = integer(mechanics, "rpm", 850, 1, 3000);
        int interval = integer(mechanics, "fire_interval_ms", Math.max(1, Math.round(60000.0F / rpm)),
                1, 5000);
        int expected = Math.max(1, Math.round(60000.0F / rpm));
        if (Math.abs(interval - expected) > 1) {
            throw new IllegalArgumentException("mechanics.fire_interval_ms " + interval
                    + " does not match mechanics.rpm " + rpm + " (expected about " + expected + " ms)");
        }
        JsonObject commits = object(mechanics, "action_commit_ms");
        Map<String, Integer> actionCommitMs = new HashMap<>();
        commits.entrySet().forEach(entry -> {
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("mechanics.action_commit_ms." + entry.getKey()
                        + " must be an integer number of milliseconds");
            }
            int value = entry.getValue().getAsInt();
            if (value < 0 || value > 60_000) {
                throw new IllegalArgumentException("mechanics.action_commit_ms." + entry.getKey()
                        + " must be between 0 and 60000 ms");
            }
            actionCommitMs.put(entry.getKey(), value);
        });
        boolean dual = booleanValue(mechanics, "dual_wield", false);
        if (dual) {
            int capacity = integer(json, "magazine_size", 30, 1, 1000);
            if (capacity < 2 || capacity % 2 != 0)
                throw new IllegalArgumentException("Dual magazine_size must be an even combined capacity");
            List<FireMode> modes = fireModes(json, "fire_modes");
            if (modes.isEmpty() || modes.stream().anyMatch(mode -> mode != FireMode.SEMI && mode != FireMode.AUTO))
                throw new IllegalArgumentException("Dual wield supports semi and auto fire modes");
        }
        return new MechanicsSettings(rpm, interval, Map.copyOf(actionCommitMs), dual);
    }

    static List<FireMode> fireModes(JsonObject json, String key) {
        List<FireMode> modes = new ArrayList<>();
        if (!json.has(key)) return modes;
        json.getAsJsonArray(key).forEach(element -> {
            String value = element.getAsString();
            modes.add(FireMode.parse(value));
        });
        return modes;
    }

    static MeleeSettings meleeSettings(JsonObject json, MechanicsSettings mechanics) {
        JsonObject object = object(json, "melee");
        if (object.has("impact_frame") || object.has("impact_time")) {
            throw new IllegalArgumentException("melee.impact_frame and melee.impact_time were removed; "
                    + "use mechanics.action_commit_ms.melee");
        }
        float impactTime = mechanics.commitDelayMs("melee", 233) / 1000.0F;
        float duration = decimal(object, "duration", 1.3F, 0.05F, 60.0F);
        float chainOpenTime = decimal(object, "chain_open", duration, 0.0F, 60.0F);
        if (chainOpenTime < impactTime) {
            throw new IllegalArgumentException("melee.chain_open must be at or after the melee impact time ("
                    + impactTime + " seconds)");
        }
        if (chainOpenTime > duration) {
            throw new IllegalArgumentException("melee.chain_open must not exceed melee.duration");
        }
        return new MeleeSettings(
                booleanValue(object, "enabled", false),
                decimal(object, "damage", 2.0F, 0.0F, 1000.0F),
                decimal(object, "range", 2.0F, 0.1F, 32.0F),
                decimal(object, "angle", 30.0F, 0.1F, 180.0F),
                decimal(object, "knockback", 0.5F, 0.0F, 16.0F),
                impactTime,
                chainOpenTime,
                duration,
                meleeCombos(object));
    }

    static Map<String, MeleeCombo> meleeCombos(JsonObject melee) {
        JsonObject combos = object(melee, "combos");
        Map<String, MeleeCombo> result = new HashMap<>();
        readMeleeCombo(combos, "primary", "melee", result);
        readMeleeCombo(combos, "heavy", "melee_heavy", result);
        readMeleeCombo(combos, "sprint", "melee_sprint", result);
        return Map.copyOf(result);
    }

    static void readMeleeCombo(JsonObject combos, String key, String actionId,
                                       Map<String, MeleeCombo> target) {
        if (!combos.has(key) || !combos.get(key).isJsonObject()) return;
        JsonObject object = combos.getAsJsonObject(key);
        String mode = string(object, "mode", "ordered").trim().toLowerCase(java.util.Locale.ROOT);
        if (!mode.equals("ordered") && !mode.equals("random")) {
            throw new IllegalArgumentException("melee.combos." + key + ".mode must be ordered or random");
        }
        long resetMs = integer(object, "reset_ms", 700, 0, 60_000);
        List<MeleeAttack> attacks = new ArrayList<>();
        if (object.has("attacks") && object.get("attacks").isJsonArray()) {
            int index = 0;
            for (JsonElement element : object.getAsJsonArray("attacks")) {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("melee.combos." + key + ".attacks[" + index
                            + "] must be an object");
                }
                attacks.add(readMeleeAttack(element.getAsJsonObject(), true));
                index++;
            }
        }
        if (attacks.isEmpty()) {
            throw new IllegalArgumentException("melee.combos." + key + ".attacks cannot be empty");
        }
        // Legacy ordered/random lists may repeat a clip. Only variant-aware
        // combos need unique states so server timing lookup is unambiguous.
        if (attacks.stream().anyMatch(a -> !a.variants().isEmpty())) {
            java.util.Set<String> animations = new java.util.HashSet<>();
            for (MeleeAttack attack : attacks) {
                if (!animations.add(attack.animation()))
                    throw new IllegalArgumentException("Duplicate melee animation: " + attack.animation());
                for (MeleeAttack variant : attack.variants()) {
                    if (!animations.add(variant.animation()))
                        throw new IllegalArgumentException("Duplicate melee animation: " + variant.animation());
                }
            }
        }
        target.put(actionId, new MeleeCombo(mode, resetMs, attacks, booleanValue(object, "reset_on_finish", false)));
    }

    private static MeleeAttack readMeleeAttack(JsonObject attack, boolean allowVariants) {
        List<MeleeAttack> variants = new ArrayList<>();
        if (attack.has("variants")) {
            if (!allowVariants || !attack.get("variants").isJsonArray())
                throw new IllegalArgumentException("Melee variants must be a non-nested array");
            if (attack.getAsJsonArray("variants").size() > 16)
                throw new IllegalArgumentException("Too many melee variants");
            for (JsonElement value : attack.getAsJsonArray("variants")) {
                if (!value.isJsonObject()) throw new IllegalArgumentException("Melee variant must be an object");
                variants.add(readMeleeAttack(value.getAsJsonObject(), false));
            }
        }
        String animation = requiredString(attack, "animation");
        int durationMs = integer(attack, "duration_ms", 650, 1, 60_000);
        int commitMs = integer(attack, "commit_ms", 190, 0, durationMs);
        int chainOpenMs = integer(attack, "chain_open_ms", durationMs, commitMs, durationMs);
        return new MeleeAttack(animation, durationMs / 1000.0F, commitMs / 1000.0F,
                chainOpenMs / 1000.0F,
                decimal(attack, "damage_multiplier", 1.0F, 0.0F, 100.0F),
                decimal(attack, "range_multiplier", 1.0F, 0.01F, 16.0F),
                decimal(attack, "angle_multiplier", 1.0F, 0.01F, 16.0F),
                decimal(attack, "knockback_multiplier", 1.0F, 0.0F, 16.0F), variants);
    }

}
