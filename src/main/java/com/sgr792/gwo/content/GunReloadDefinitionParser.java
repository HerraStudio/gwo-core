package com.sgr792.gwo.content;

import static com.sgr792.gwo.content.GunJsonValues.*;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Parses reload bones, phase rules, per-round loading, and post-shot cycling. */
final class GunReloadDefinitionParser {
    private GunReloadDefinitionParser() {
    }

    static Settings parse(JsonObject json, float animationFps, int magazineSize) {
        return new Settings(
                reloadBones(json),
                reloadPhases(json, animationFps),
                reloadPhaseRules(json),
                perRoundReloadSettings(json, animationFps, magazineSize),
                cycleActionSettings(json, animationFps, magazineSize));
    }

    private static GunDefinition.ReloadBones reloadBones(JsonObject json) {
        JsonObject object = object(json, "reload_bones");
        return new GunDefinition.ReloadBones(
                string(object, "magazine_in_gun", "magazine_in_gun"),
                string(object, "magazine_hand_old", "magazine_hand_old"),
                string(object, "magazine_hand_new", "magazine_hand_new"));
    }

    private static Map<String, List<GunDefinition.ReloadPhase>> reloadPhases(
            JsonObject json,
            float animationFps) {
        JsonObject object = object(json, "reload_phases");
        Map<String, List<GunDefinition.ReloadPhase>> phases = new HashMap<>();
        object.entrySet().forEach(entry -> {
            if (!entry.getValue().isJsonArray()) return;
            List<GunDefinition.ReloadPhase> values = new ArrayList<>();
            entry.getValue().getAsJsonArray().forEach(element -> {
                if (!element.isJsonObject()) return;
                JsonObject phase = element.getAsJsonObject();
                values.add(new GunDefinition.ReloadPhase(
                        string(phase, "name", "start"),
                        phase.has("frame")
                                ? frameToSeconds(integer(phase, "frame", 0, 0, 100000), animationFps)
                                : decimal(phase, "time", 0.0F, 0.0F, 3600.0F)));
            });
            values.sort(Comparator.comparingDouble(GunDefinition.ReloadPhase::time));
            phases.put(entry.getKey(), List.copyOf(values));
        });
        return Map.copyOf(phases);
    }

    private static Map<String, Map<String, List<GunDefinition.AnimationCommand>>> reloadPhaseRules(
            JsonObject json) {
        JsonObject object = object(json, "reload_phase_rules");
        Map<String, Map<String, List<GunDefinition.AnimationCommand>>> parsed = new HashMap<>();
        object.entrySet().forEach(stateEntry -> {
            if (!stateEntry.getValue().isJsonObject()) return;
            Map<String, List<GunDefinition.AnimationCommand>> byPhase = new HashMap<>();
            stateEntry.getValue().getAsJsonObject().entrySet().forEach(phaseEntry -> {
                if (!phaseEntry.getValue().isJsonArray()) return;
                List<GunDefinition.AnimationCommand> commands = new ArrayList<>();
                phaseEntry.getValue().getAsJsonArray().forEach(element -> {
                    if (!element.isJsonObject()) return;
                    JsonObject command = element.getAsJsonObject();
                    commands.add(new GunDefinition.AnimationCommand(
                            0.0F,
                            string(command, "type", "none"),
                            stringList(command, "args", List.of()),
                            stringOrNull(command, "bone", null),
                            resource(command, "sound"),
                            stringOrNull(command, "left_holder_bone", null),
                            stringOrNull(command, "right_holder_bone", null),
                            decimal(command, "blend_ticks", 4.0F, 0.0F, 200.0F),
                            decimal(command, "duration", 0.0F, 0.0F, 3600.0F),
                            null));
                });
                byPhase.put(phaseEntry.getKey(), List.copyOf(commands));
            });
            parsed.put(stateEntry.getKey(), Map.copyOf(byPhase));
        });
        return Map.copyOf(parsed);
    }

    private static GunDefinition.PerRoundReloadSettings perRoundReloadSettings(
            JsonObject json,
            float animationFps,
            int magazineSize) {
        JsonObject object = object(json, "reload_system");
        String type = string(object, "type", "magazine").trim().toLowerCase(java.util.Locale.ROOT);
        if (!"tube_per_round".equals(type)) {
            return GunDefinition.PerRoundReloadSettings.disabled();
        }
        int chamberCapacity = integer(object, "chamber_capacity", 1, 0, 16);
        int defaultTubeCapacity = Math.max(1, magazineSize - chamberCapacity);
        int tubeCapacity = integer(object, "tube_capacity", defaultTubeCapacity, 1, 1000);
        if (tubeCapacity + chamberCapacity != magazineSize) {
            throw new IllegalArgumentException(
                    "reload_system tube_capacity + chamber_capacity must equal magazine_size");
        }
        JsonObject clips = object(object, "clips");
        JsonObject events = object(object, "events");
        JsonObject frameLengths = object(object, "frame_lengths");
        Map<String, String> clipNames = new HashMap<>();
        for (String key : GunDefinition.PerRoundReloadSettings.REQUIRED_CLIPS) {
            String fallback = switch (key) {
                case "start" -> "reload_start";
                case "insert" -> "reload_loop";
                case "end" -> "reload_end";
                case "end_rechamber" -> "reload_end_rechamber";
                case "empty_chamber_start" -> "reload_empty_chamber_start";
                case "empty_start" -> "reload_empty_start";
                case "empty_chamber_end" -> "reload_empty_chamber_end";
                case "rechamber" -> "fire_rechamber";
                default -> key;
            };
            clipNames.put(key, string(clips, key, fallback));
        }
        Map<String, Integer> lengths = new HashMap<>();
        lengths.put("start", integer(frameLengths, "start", 27, 1, 100000));
        lengths.put("insert", integer(frameLengths, "insert", 22, 1, 100000));
        lengths.put("end", integer(frameLengths, "end", 19, 1, 100000));
        lengths.put("end_rechamber", integer(frameLengths, "end_rechamber", 32, 1, 100000));
        lengths.put("empty_chamber_start", integer(frameLengths, "empty_chamber_start", 53, 1, 100000));
        lengths.put("empty_start", integer(frameLengths, "empty_start", 27, 1, 100000));
        lengths.put("empty_chamber_end", integer(frameLengths, "empty_chamber_end", 16, 1, 100000));
        lengths.put("rechamber", integer(frameLengths, "rechamber", 21, 1, 100000));
        int insertCommitFrame = integer(events, "insert_commit_frame", 14, 0, 100000);
        int startCommitFrame = integer(events, "start_commit_frame", insertCommitFrame, 0, 100000);
        int emptyChamberStartCommitFrame = integer(
                events, "empty_chamber_start_commit_frame", insertCommitFrame, 0, 100000);
        int emptyStartCommitFrame = integer(
                events, "empty_start_commit_frame", insertCommitFrame, 0, 100000);
        int rechamberEjectFrame = integer(events, "rechamber_eject_frame", 2, 0, 100000);
        int rechamberCommitFrame = integer(events, "rechamber_commit_frame", 10, 0, 100000);
        return new GunDefinition.PerRoundReloadSettings(
                true,
                tubeCapacity,
                chamberCapacity,
                Map.copyOf(clipNames),
                Map.copyOf(lengths),
                animationFps,
                integer(object, "rechamber_delay_ms", 0, 0, 100000),
                integer(events, "insert_sound_frame", 10, 0, 100000),
                insertCommitFrame,
                startCommitFrame,
                emptyChamberStartCommitFrame,
                emptyStartCommitFrame,
                rechamberEjectFrame,
                rechamberCommitFrame,
                frameToMilliseconds(insertCommitFrame, animationFps),
                frameToMilliseconds(startCommitFrame, animationFps),
                frameToMilliseconds(emptyChamberStartCommitFrame, animationFps),
                frameToMilliseconds(emptyStartCommitFrame, animationFps),
                frameToMilliseconds(rechamberEjectFrame, animationFps),
                frameToMilliseconds(rechamberCommitFrame, animationFps),
                string(object, "shell_pose_clip", "shell_additive_" + tubeCapacity));
    }

    private static GunDefinition.PerRoundReloadSettings cycleActionSettings(
            JsonObject json,
            float animationFps,
            int magazineSize) {
        JsonObject reloadSystem = object(json, "reload_system");
        String type = string(reloadSystem, "type", "magazine").trim().toLowerCase(java.util.Locale.ROOT);
        // Old tube definitions implicitly require a pump/bolt cycle. An explicit
        // cycle_after_shot object uses the same interface for magazine and tube weapons.
        if ("tube_per_round".equals(type) && !reloadSystem.has("cycle_after_shot")) {
            return perRoundReloadSettings(json, animationFps, magazineSize);
        }
        if (reloadSystem.has("cycle_after_shot")
                && !reloadSystem.get("cycle_after_shot").isJsonObject()) {
            throw new IllegalArgumentException("reload_system.cycle_after_shot must be an object");
        }
        JsonObject cycle = object(reloadSystem, "cycle_after_shot");
        if (cycle.has("enabled") && (!cycle.get("enabled").isJsonPrimitive()
                || !cycle.get("enabled").getAsJsonPrimitive().isBoolean())) {
            throw new IllegalArgumentException("reload_system.cycle_after_shot.enabled must be a boolean");
        }
        if (!booleanValue(cycle, "enabled", false)) {
            return GunDefinition.PerRoundReloadSettings.disabled();
        }
        JsonObject events = object(cycle, "events");
        int frameLength = integer(cycle, "frame_length", 1, 1, 100000);
        int ejectFrame = integer(events, "eject_frame", 0, 0, 100000);
        int commitFrame = integer(events, "commit_frame", frameLength, 0, 100000);
        int ejectMs = integer(events, "eject_ms",
                Math.max(0, Math.round(ejectFrame * 1000.0F / animationFps)), 0, 100000);
        int commitMs = integer(events, "commit_ms",
                Math.max(0, Math.round(commitFrame * 1000.0F / animationFps)), 0, 100000);
        Map<String, String> clips = Map.of("rechamber", string(cycle, "clip", "fire_rechamber"));
        Map<String, Integer> frameLengths = Map.of("rechamber", frameLength);
        return new GunDefinition.PerRoundReloadSettings(
                true, 0, 0, clips, frameLengths, animationFps,
                integer(cycle, "delay_ms", 0, 0, 100000),
                0, 0, 0, 0, 0, ejectFrame, commitFrame,
                0, 0, 0, 0, ejectMs, commitMs, "");
    }


    private static float frameToSeconds(int frame, float fps) {
        return Math.max(0, frame) / Math.max(1.0F, fps);
    }

    private static int frameToMilliseconds(int frame, float fps) {
        return Math.max(0, Math.round(frameToSeconds(frame, fps) * 1000.0F));
    }

    record Settings(
            GunDefinition.ReloadBones bones,
            Map<String, List<GunDefinition.ReloadPhase>> phases,
            Map<String, Map<String, List<GunDefinition.AnimationCommand>>> phaseRules,
            GunDefinition.PerRoundReloadSettings perRound,
            GunDefinition.PerRoundReloadSettings cycleAction) {
    }
}
