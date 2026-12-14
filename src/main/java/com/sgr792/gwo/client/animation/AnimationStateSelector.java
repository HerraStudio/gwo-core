package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.client.runtime.ModuleAnimationOverrides;
import com.sgr792.gwo.client.runtime.ClientFireModePrediction;
import com.sgr792.gwo.client.runtime.WeaponContextExtensions;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * Selects an authored animation variant from immutable weapon state.
 *
 * <p>This is deliberately above the pose graph: it chooses the clip/state while the runtime pose
 * graph continues to own bone composition. Only the canonical {@code animation_machine} is read;
 * removed top-level rule tables are not consulted.</p>
 */
public final class AnimationStateSelector {
    private AnimationStateSelector() {
    }

    public static Selection resolve(String action, String fallbackState, ItemStack stack,
                                    GunDefinition definition, Context context) {
        String fallback = fallbackState == null || fallbackState.isBlank() ? action : fallbackState;
        if (definition == null || action == null || action.isBlank()) {
            return new Selection(fallback, 0.0F);
        }
        GunDefinition.AnimationMachineAction machineAction = definition.animationMachine().action(action);
        if ((fallbackState == null || fallbackState.isBlank()) && machineAction != null
                && !machineAction.defaultState().isBlank()) {
            fallback = machineAction.defaultState();
        }
        Context safeContext = context == null ? Context.capture(stack, definition, false) : context;
        if (definition.animationMachine().script() != null) {
            Map<String, String> values = new HashMap<>(safeContext.values(fallback));
            if (stack != null && !stack.isEmpty()) {
                values.putAll(runtimeStateValues());
                values.putAll(GunStateViewer.view(stack, definition).moduleStates());
                values.putAll(WeaponContextExtensions.values(stack, definition));
            }
            var result = definition.animationMachine().script().call("select",
                    org.luaj.vm2.LuaValue.valueOf(action), org.luaj.vm2.LuaValue.valueOf(fallback),
                    com.sgr792.gwo.animation.lua.LuaAnimationProgram.values(values));
            String state = result.get("state").checkjstring();
            return new Selection(ModuleAnimationOverrides.resolve(stack, state),
                    (float) result.get("transition").optdouble(0));
        }
        List<IndexedRule> candidates = indexed(definition.animationMachine().variants(action));
        if (candidates.isEmpty()) {
            return new Selection(ModuleAnimationOverrides.resolve(stack, fallback), 0.0F);
        }
        Map<String, String> values = safeContext.values(fallback);
        if (needsRuntimeState(candidates, values)) {
            HashMap<String, String> expanded = new HashMap<>(values);
            expanded.putAll(runtimeStateValues());
            values = Map.copyOf(expanded);
        }
        if (needsModuleState(candidates, values) && stack != null && !stack.isEmpty()) {
            HashMap<String, String> expanded = new HashMap<>(values);
            expanded.putAll(GunStateViewer.view(stack, definition).moduleStates());
            expanded.putAll(WeaponContextExtensions.values(stack, definition));
            values = Map.copyOf(expanded);
        }
        for (IndexedRule candidate : candidates) {
            GunDefinition.AnimationStateRule rule = candidate.rule();
            if (supported(rule.state(), definition) && matches(rule.conditions(), values)) {
                return new Selection(ModuleAnimationOverrides.resolve(stack, rule.state()), rule.transition());
            }
        }
        return new Selection(ModuleAnimationOverrides.resolve(stack, fallback), 0.0F);
    }

    private static boolean needsModuleState(List<IndexedRule> rules, Map<String, String> values) {
        for (IndexedRule candidate : rules) {
            for (String key : candidate.rule().conditions().keySet()) {
                if (!values.containsKey(key) && key.startsWith("module.")) return true;
            }
        }
        return false;
    }

    private static boolean needsRuntimeState(List<IndexedRule> rules, Map<String, String> values) {
        for (IndexedRule candidate : rules) {
            for (String key : candidate.rule().conditions().keySet()) {
                if (!values.containsKey(key) && switch (key) {
                    case "moving", "crouching", "airborne", "sprinting", "super_sprinting", "pose" -> true;
                    default -> false;
                }) return true;
            }
        }
        return false;
    }

    private static Map<String, String> runtimeStateValues() {
        HashMap<String, String> values = new HashMap<>();
        var player = Minecraft.getInstance().player;
        boolean moving = player != null && player.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D;
        boolean crouching = player != null && player.isCrouching();
        boolean airborne = player != null && !player.onGround();
        values.put("moving", Boolean.toString(moving));
        values.put("crouching", Boolean.toString(crouching));
        values.put("airborne", Boolean.toString(airborne));
        values.put("sprinting", Boolean.toString(GunSprintingHandler.INSTANCE.isSprinting()));
        values.put("super_sprinting", Boolean.toString(GunSprintingHandler.INSTANCE.isSuperSprinting()));
        values.put("pose", airborne ? "air" : crouching ? "crouch" : moving ? "move" : "stand");
        return values;
    }

    private static List<IndexedRule> indexed(List<GunDefinition.AnimationStateRule> rules) {
        if (rules == null || rules.isEmpty()) return List.of();
        java.util.ArrayList<IndexedRule> indexed = new java.util.ArrayList<>(rules.size());
        for (int index = 0; index < rules.size(); index++) {
            indexed.add(new IndexedRule(index, rules.get(index)));
        }
        indexed.sort(Comparator
                .comparingInt((IndexedRule value) -> value.rule().priority()).reversed()
                .thenComparing(Comparator.comparingInt(
                        (IndexedRule value) -> value.rule().conditions().size()).reversed())
                .thenComparingInt(IndexedRule::index));
        return List.copyOf(indexed);
    }

    private static boolean supported(String state, GunDefinition definition) {
        return state != null && !state.isBlank()
                && (definition.animationController().channel(state) != null
                || definition.animationClips().containsKey(state));
    }

    static boolean matches(Map<String, String> conditions, Map<String, String> values) {
        if (conditions == null || conditions.isEmpty()) return true;
        for (Map.Entry<String, String> condition : conditions.entrySet()) {
            if (!matchesValue(values.get(condition.getKey()), condition.getValue())) return false;
        }
        return true;
    }

    private static boolean matchesValue(String actual, String expected) {
        if (expected == null) return actual == null;
        if ("*".equals(expected)) return actual != null && !actual.isBlank();
        if ("!".equals(expected)) return actual == null || actual.isBlank();
        if (expected.startsWith("!") && expected.length() > 1 && !expected.startsWith("!=")) {
            return actual == null || !actual.equals(expected.substring(1));
        }
        if (expected.indexOf('|') >= 0) {
            for (String choice : expected.split("\\|")) {
                if (matchesValue(actual, choice.trim())) return true;
            }
            return false;
        }
        if (actual != null && numericComparison(actual, expected)) return true;
        return expected.equalsIgnoreCase(actual == null ? "" : actual);
    }

    private static boolean numericComparison(String actual, String expected) {
        String operator;
        if (expected.startsWith(">=") || expected.startsWith("<=")) operator = expected.substring(0, 2);
        else if (expected.startsWith(">") || expected.startsWith("<")) operator = expected.substring(0, 1);
        else return false;
        try {
            double left = Double.parseDouble(actual);
            double right = Double.parseDouble(expected.substring(operator.length()).trim());
            return switch (operator) {
                case ">=" -> left >= right;
                case "<=" -> left <= right;
                case ">" -> left > right;
                case "<" -> left < right;
                default -> false;
            };
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    public record Selection(String state, float transitionSeconds) {
        public Selection {
            state = state == null ? "" : state;
            transitionSeconds = Math.clamp(transitionSeconds, 0.0F, 1.0F);
        }
    }

    public record Context(int ammo, int capacity, boolean aiming, boolean lastRound, boolean charged,
                          boolean chamberLoaded, boolean cycleRequired, boolean perRound,
                          String fireMode, Map<String, String> states) {
        public Context {
            ammo = Math.max(0, ammo);
            capacity = Math.max(0, capacity);
            fireMode = fireMode == null ? "" : fireMode.toLowerCase(Locale.ROOT);
            states = states == null ? Map.of() : Map.copyOf(states);
        }

        public static Context capture(ItemStack stack, GunDefinition definition, boolean aiming) {
            if (stack == null || stack.isEmpty()) {
                return new Context(0, 0, aiming, false, false, false, false,
                        definition != null && definition.perRoundReload() != null
                                && definition.perRoundReload().enabled(), "", Map.of());
            }
            int ammo = GunData.ammo(stack);
            int capacity = GunData.capacity(stack);
            return new Context(ammo, capacity, aiming, ammo == 1, false,
                    GunData.chamberLoaded(stack), GunData.cycleRequired(stack),
                    definition != null && definition.perRoundReload() != null
                            && definition.perRoundReload().enabled(),
                    ClientFireModePrediction.mode(stack).name().toLowerCase(Locale.ROOT), Map.of());
        }

        public Context withShot(int ammoBeforeShot, boolean aimed, boolean chargedShot) {
            return new Context(ammoBeforeShot, capacity, aimed, ammoBeforeShot == 1, chargedShot,
                    chamberLoaded, cycleRequired, perRound, fireMode, states);
        }

        public Context withAiming(boolean aimed) {
            return new Context(ammo, capacity, aimed, lastRound, charged, chamberLoaded,
                    cycleRequired, perRound, fireMode, states);
        }

        public Context withAmmo(int currentAmmo) {
            int safeAmmo = Math.max(0, currentAmmo);
            return new Context(safeAmmo, capacity, aiming, safeAmmo == 1, charged, chamberLoaded,
                    cycleRequired, perRound, fireMode, states);
        }

        public Context withValue(String key, String value) {
            if (key == null || key.isBlank()) return this;
            HashMap<String, String> updated = new HashMap<>(states);
            updated.put(key, value == null ? "" : value);
            return new Context(ammo, capacity, aiming, lastRound, charged, chamberLoaded,
                    cycleRequired, perRound, fireMode, updated);
        }

        public boolean empty() {
            return ammo <= 0;
        }

        Map<String, String> values(String requestedState) {
            HashMap<String, String> values = new HashMap<>(states);
            values.put("ammo", Integer.toString(ammo));
            values.put("capacity", Integer.toString(capacity));
            values.put("empty", Boolean.toString(ammo <= 0));
            values.put("last_round", Boolean.toString(lastRound));
            values.put("aiming", Boolean.toString(aiming));
            values.put("charged", Boolean.toString(charged));
            values.put("chamber_loaded", Boolean.toString(chamberLoaded));
            values.put("cycle_required", Boolean.toString(cycleRequired));
            values.put("per_round", Boolean.toString(perRound));
            values.put("fire_mode", fireMode);
            values.put("requested_state", requestedState == null ? "" : requestedState);
            return Map.copyOf(values);
        }
    }

    private record IndexedRule(int index, GunDefinition.AnimationStateRule rule) {
    }
}
