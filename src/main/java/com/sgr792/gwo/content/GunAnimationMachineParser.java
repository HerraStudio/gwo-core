package com.sgr792.gwo.content;

import static com.sgr792.gwo.content.GunJsonValues.*;

import com.google.gson.JsonObject;
import com.sgr792.gwo.client.runtime.WeaponCondition;
import com.sgr792.gwo.runtime.ActionCatalog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Parses clip aliases, event categories, paired aim actions, and animation-machine rules. */
final class GunAnimationMachineParser {
    private GunAnimationMachineParser() {
    }

    static Settings parse(JsonObject json) {
        if (json.has("state_machine") && !json.has("_lua_sources")) {
            throw new IllegalArgumentException("state_machine must be resolved by the content-pack loader");
        }
        return new Settings(
                animationClips(json),
                animationEvents(json),
                stringMap(json, "paired_aim_actions"),
                animationMachine(json));
    }

    private static Map<String, String> animationClips(JsonObject json) {
        if (!json.has("animation_clips") || !json.get("animation_clips").isJsonObject()) {
            return Map.of();
        }
        Map<String, String> clips = new HashMap<>();
        JsonObject object = json.getAsJsonObject("animation_clips");
        object.entrySet().forEach(entry -> clips.put(entry.getKey(), entry.getValue().getAsString()));
        return Map.copyOf(clips);
    }

    private static Map<String, String> animationEvents(JsonObject json) {
        if (!json.has("animation_events") || !json.get("animation_events").isJsonObject()) {
            return Map.of();
        }
        Map<String, String> events = new HashMap<>();
        JsonObject object = json.getAsJsonObject("animation_events");
        object.entrySet().forEach(entry -> {
            if (entry.getValue().isJsonPrimitive()) {
                events.put(entry.getKey(), entry.getValue().getAsString());
            }
        });
        return Map.copyOf(events);
    }

    private static GunDefinition.AnimationMachine animationMachine(JsonObject json) {
        if (json.has("animation_state_rules") || json.has("animation_interrupt_rules")) {
            throw new IllegalArgumentException(
                    "animation_state_rules and animation_interrupt_rules were removed; use animation_machine");
        }
        if (!json.has("animation_machine")) return GunDefinition.AnimationMachine.empty();
        if (!json.get("animation_machine").isJsonObject()) {
            throw new IllegalArgumentException("animation_machine must be an object");
        }
        JsonObject machine = json.getAsJsonObject("animation_machine");
        int version = integer(machine, "version", 2, 2, 2);
        JsonObject actionObject = object(machine, "actions");
        Map<String, GunDefinition.AnimationMachineAction> actions = new HashMap<>();
        actionObject.entrySet().forEach(entry -> {
            String actionId = entry.getKey().trim();
            if (actionId.isEmpty() || !entry.getValue().isJsonObject()) {
                throw new IllegalArgumentException("animation_machine.actions entries must be named objects");
            }
            ActionCatalog catalogAction = ActionCatalog.require(actionId);
            JsonObject action = entry.getValue().getAsJsonObject();
            String type = string(action, "type", "finite").trim().toLowerCase(java.util.Locale.ROOT);
            if (!List.of("finite", "continuous", "per_round").contains(type)) {
                throw new IllegalArgumentException("Unsupported animation action type: " + type);
            }
            if (catalogAction.type() == ActionCatalog.Type.CONTINUOUS && !"continuous".equals(type)) {
                throw new IllegalArgumentException("animation_machine action " + actionId
                        + " must use type continuous");
            }
            if (catalogAction.type() != ActionCatalog.Type.CONTINUOUS && "continuous".equals(type)) {
                throw new IllegalArgumentException("animation_machine action " + actionId
                        + " cannot use type continuous");
            }
            String defaultState = "continuous".equals(type)
                    ? string(action, "default_state", "").trim()
                    : requiredString(action, "default_state").trim();
            if (!"continuous".equals(type) && defaultState.isEmpty()) {
                throw new IllegalArgumentException("animation_machine finite action " + actionId
                        + " requires a non-blank default_state");
            }
            Map<String, String> phaseStates = stringMap(action, "phase_states");
            for (String phase : phaseStates.keySet()) {
                if (!List.of("enter", "loop", "exit", "action",
                        "super_enter", "super_loop", "super_exit").contains(phase)) {
                    throw new IllegalArgumentException(
                            "Unsupported animation_machine phase '" + phase + "' in action " + actionId);
                }
            }
            if ("continuous".equals(type)) {
                for (String requiredPhase : List.of("enter", "loop", "exit")) {
                    String state = phaseStates.get(requiredPhase);
                    if (state == null || state.isBlank()) {
                        throw new IllegalArgumentException("animation_machine continuous action " + actionId
                                + " requires phase_states." + requiredPhase);
                    }
                }
            }
            Map<String, String> statePhases = stringMap(action, "state_phases");
            for (Map.Entry<String, String> statePhase : statePhases.entrySet()) {
                if (statePhase.getKey().isBlank()) {
                    throw new IllegalArgumentException("animation_machine action " + actionId
                            + " contains a blank state_phases key");
                }
                if (!List.of("enter", "loop", "exit", "action").contains(statePhase.getValue())) {
                    throw new IllegalArgumentException("Unsupported animation_machine normalized phase '"
                            + statePhase.getValue() + "' in action " + actionId);
                }
            }
            List<GunDefinition.AnimationStateRule> variants = animationStateRules(action, actionId);
            actions.put(actionId, new GunDefinition.AnimationMachineAction(
                    type,
                    booleanValue(action, "visual", true),
                    defaultState,
                    phaseStates,
                    statePhases,
                    variants,
                    animationMachineSequences(action, actionId),
                    animationMachineEvents(action, actionId),
                    string(action, "pre_fire_mode", "presentation"),
                    action.has("first_shot_delay_ms") ? action.get("first_shot_delay_ms").getAsInt() : -1));
        });
        List<GunDefinition.AnimationInterruptRule> interrupts = animationInterruptRules(machine, "interrupts");
        validateAnimationMachineReferences(actions, interrupts);
        return new GunDefinition.AnimationMachine(version, Map.copyOf(actions), interrupts, LuaAnimationContent.program(json), OperationReadiness.parse(machine));
    }

    private static List<GunDefinition.AnimationStateRule> animationStateRules(
            JsonObject action,
            String actionId) {
        if (!action.has("variants")) return List.of();
        if (!action.get("variants").isJsonArray()) {
            throw new IllegalArgumentException(
                    "animation_machine action " + actionId + " variants must be an array");
        }
        List<GunDefinition.AnimationStateRule> parsed = new ArrayList<>();
        action.getAsJsonArray("variants").forEach(element -> {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException(
                        "animation_machine action " + actionId + " contains a non-object variant");
            }
            JsonObject rule = element.getAsJsonObject();
            String state = requiredString(rule, "state").trim();
            Map<String, String> conditions = stringMap(rule, "when");
            WeaponCondition.validate(conditions, "animation_machine action " + actionId + " variant");
            parsed.add(new GunDefinition.AnimationStateRule(
                    state,
                    integer(rule, "priority", 0, -10000, 10000),
                    conditions,
                    decimal(rule, "transition", 0.0F, 0.0F, 1.0F)));
        });
        return List.copyOf(parsed);
    }

    private static List<GunDefinition.AnimationMachineSequence> animationMachineSequences(
            JsonObject action,
            String actionId) {
        if (!action.has("sequences")) return List.of();
        if (!action.get("sequences").isJsonArray()) {
            throw new IllegalArgumentException(
                    "animation_machine action " + actionId + " sequences must be an array");
        }
        List<GunDefinition.AnimationMachineSequence> parsed = new ArrayList<>();
        action.getAsJsonArray("sequences").forEach(element -> {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException(
                        "animation_machine action " + actionId + " contains a non-object sequence");
            }
            JsonObject sequence = element.getAsJsonObject();
            if (!sequence.has("steps") || !sequence.get("steps").isJsonArray()) {
                throw new IllegalArgumentException(
                        "animation_machine action " + actionId + " sequence requires a steps array");
            }
            List<GunDefinition.AnimationMachineStep> steps = new ArrayList<>();
            sequence.getAsJsonArray("steps").forEach(stepElement -> {
                if (!stepElement.isJsonObject()) {
                    throw new IllegalArgumentException(
                            "animation_machine action " + actionId + " contains a non-object sequence step");
                }
                JsonObject step = stepElement.getAsJsonObject();
                String state = requiredString(step, "state").trim();
                String phase = requiredString(step, "phase").trim().toLowerCase(java.util.Locale.ROOT);
                if (!List.of("enter", "loop", "exit", "action").contains(phase)) {
                    throw new IllegalArgumentException("Unsupported animation_machine sequence phase in action "
                            + actionId + ": " + phase);
                }
                steps.add(new GunDefinition.AnimationMachineStep(
                        state,
                        string(step, "marker", state).trim(),
                        phase));
            });
            if (steps.isEmpty()) {
                throw new IllegalArgumentException(
                        "animation_machine action " + actionId + " sequence cannot be empty");
            }
            Map<String, String> conditions = stringMap(sequence, "when");
            WeaponCondition.validate(conditions, "animation_machine action " + actionId + " sequence");
            parsed.add(new GunDefinition.AnimationMachineSequence(
                    integer(sequence, "priority", 0, -10000, 10000),
                    conditions,
                    List.copyOf(steps)));
        });
        return List.copyOf(parsed);
    }

    private static List<GunDefinition.AnimationMachineEvent> animationMachineEvents(
            JsonObject action,
            String actionId) {
        if (!action.has("events")) return List.of();
        if (!action.get("events").isJsonArray()) {
            throw new IllegalArgumentException(
                    "animation_machine action " + actionId + " events must be an array");
        }
        List<GunDefinition.AnimationMachineEvent> parsed = new ArrayList<>();
        action.getAsJsonArray("events").forEach(element -> {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException(
                        "animation_machine action " + actionId + " contains a non-object event");
            }
            JsonObject event = element.getAsJsonObject();
            String type = requiredString(event, "type").trim().toLowerCase(java.util.Locale.ROOT);
            if (!List.of("shot_effects", "fire_sound", "recoil").contains(type)) {
                throw new IllegalArgumentException("Unsupported animation_machine event type in action "
                        + actionId + ": " + type);
            }
            Map<String, String> conditions = stringMap(event, "when");
            WeaponCondition.validate(conditions, "animation_machine action " + actionId + " event");
            parsed.add(new GunDefinition.AnimationMachineEvent(
                    type,
                    string(event, "marker", "action").trim(),
                    integer(event, "offset_ms", 0, 0, 60000),
                    conditions));
        });
        return List.copyOf(parsed);
    }

    private static List<GunDefinition.AnimationInterruptRule> animationInterruptRules(
            JsonObject owner,
            String key) {
        if (!owner.has(key)) return List.of();
        if (!owner.get(key).isJsonArray()) {
            throw new IllegalArgumentException("animation_machine.interrupts must be an array");
        }
        List<GunDefinition.AnimationInterruptRule> parsed = new ArrayList<>();
        owner.getAsJsonArray(key).forEach(element -> {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException(
                        "animation_machine.interrupts contains a non-object rule");
            }
            JsonObject rule = element.getAsJsonObject();
            String active = string(rule, "active", "*").trim();
            String incoming = string(rule, "incoming", "*").trim();
            String decision = string(rule, "decision", "default").trim().toLowerCase(java.util.Locale.ROOT);
            if (active.isEmpty() || incoming.isEmpty()) return;
            if (!List.of("default", "allow", "interrupt", "reject", "queue", "pause_resume")
                    .contains(decision)) {
                throw new IllegalArgumentException("Unsupported animation interrupt decision: " + decision);
            }
            String reason = requiredString(rule, "reason").trim();
            if (reason.isEmpty()) {
                throw new IllegalArgumentException("animation_machine.interrupts reason cannot be blank");
            }
            float minProgress = decimal(rule, "min_progress", 0.0F, 0.0F, 1.0F);
            float maxProgress = decimal(rule, "max_progress", 1.0F, 0.0F, 1.0F);
            if (minProgress > maxProgress) {
                throw new IllegalArgumentException(
                        "animation interrupt min_progress cannot exceed max_progress");
            }
            parsed.add(new GunDefinition.AnimationInterruptRule(
                    active,
                    incoming,
                    decision,
                    minProgress,
                    maxProgress,
                    stringList(rule, "phases", List.of()),
                    integer(rule, "priority", 0, -10000, 10000),
                    decimal(rule, "transition", 0.0F, 0.0F, 1.0F),
                    reason));
        });
        return List.copyOf(parsed);
    }

    private static void validateAnimationMachineReferences(
            Map<String, GunDefinition.AnimationMachineAction> actions,
            List<GunDefinition.AnimationInterruptRule> interrupts) {
        for (GunDefinition.AnimationInterruptRule rule : interrupts) {
            validateAnimationActionExpression(actions, rule.active(), "active");
            validateAnimationActionExpression(actions, rule.incoming(), "incoming");
        }
    }

    private static void validateAnimationActionExpression(
            Map<String, GunDefinition.AnimationMachineAction> actions,
            String expression,
            String field) {
        for (String raw : expression.split("\\|")) {
            String action = raw.trim();
            if (action.isEmpty() || "*".equals(action)) continue;
            if (!actions.containsKey(action)) {
                throw new IllegalArgumentException("animation_machine.interrupts references undeclared "
                        + field + " action: " + action);
            }
        }
    }


    record Settings(
            Map<String, String> clips,
            Map<String, String> events,
            Map<String, String> pairedAimActions,
            GunDefinition.AnimationMachine machine) {
    }
}
