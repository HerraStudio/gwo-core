package com.sgr792.gwo.client.sight;

import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.modular.HybridSightState;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.world.item.ItemStack;

/** Smooths the persistent hybrid-sight state without keeping an animation tail frame alive. */
public final class HybridSightAnimator {
    private static final int MAX_ENTRIES = 256;
    private static final Map<String, Transition> TRANSITIONS = new LinkedHashMap<>(32, 0.75F, true);

    private HybridSightAnimator() {
    }

    public static synchronized void start(ItemStack stack, HybridSightState.ActiveSight active,
                                          boolean magnifierEnabled) {
        GunDefinition.ModuleDefinition module = active == null ? null : active.module();
        if (stack == null || stack.isEmpty() || !HybridSightState.isHybrid(module)) return;
        String key = key(stack, active);
        long now = System.nanoTime();
        float previousTarget = HybridSightState.magnifierEnabled(stack, active) ? 1.0F : 0.0F;
        float current = sample(key, previousTarget,
                HybridSightState.transitionSeconds(module), HybridSightState.transitionCurve(module), now)
                .magnifiedWeight();
        TRANSITIONS.put(key, new Transition(current, magnifierEnabled ? 1.0F : 0.0F, now));
        trim();
    }

    public static synchronized Sample sample(ItemStack stack, HybridSightState.ActiveSight active) {
        if (active == null) return Sample.HOLO;
        GunDefinition.ModuleDefinition module = active.module();
        boolean magnifierEnabled = HybridSightState.magnifierEnabled(stack, active);
        if (stack == null || stack.isEmpty() || !HybridSightState.isHybrid(module)) return Sample.HOLO;
        String key = key(stack, active);
        float target = magnifierEnabled ? 1.0F : 0.0F;
        long now = System.nanoTime();
        Sample current = sample(key, target, HybridSightState.transitionSeconds(module),
                HybridSightState.transitionCurve(module), now);
        Transition transition = TRANSITIONS.get(key);
        if (transition == null) {
            TRANSITIONS.put(key, new Transition(target, target, now));
        } else if (transition.target() != target) {
            TRANSITIONS.put(key, new Transition(current.magnifiedWeight(), target, now));
            current = new Sample(current.magnifiedWeight(), false, magnifierEnabled);
        }
        trim();
        return current;
    }

    public static synchronized void clear() {
        TRANSITIONS.clear();
    }

    public static boolean opticalReady(GunDefinition.ModuleDefinition module, Sample sample) {
        if (sample == null) return false;
        return sample.committedMagnified(HybridSightState.opticalCommitWeight(module));
    }

    private static Sample sample(String key, float fallbackTarget, float durationSeconds,
                                 String curve, long now) {
        Transition transition = TRANSITIONS.get(key);
        if (transition == null) return new Sample(fallbackTarget, true, fallbackTarget >= 0.5F);
        float durationNanos = Math.max(1.0F, durationSeconds * 1_000_000_000.0F);
        float linear = Math.clamp((now - transition.startedNanos()) / durationNanos, 0.0F, 1.0F);
        float eased = curve(linear, curve);
        float value = transition.from() + (transition.target() - transition.from()) * eased;
        return new Sample(value, linear >= 1.0F, transition.target() >= 0.5F);
    }

    private static float curve(float value, String curve) {
        float t = Math.clamp(value, 0.0F, 1.0F);
        return switch (curve == null ? "ease_out_cubic" : curve) {
            case "linear" -> t;
            case "smoothstep" -> t * t * (3.0F - 2.0F * t);
            case "ease_in_out_cubic" -> t < 0.5F
                    ? 4.0F * t * t * t
                    : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0F) * 0.5F;
            default -> 1.0F - (float) Math.pow(1.0F - t, 3.0F);
        };
    }

    private static String key(ItemStack stack, HybridSightState.ActiveSight active) {
        return GunData.identityId(stack) + "|" + active.unit().nodeId() + "|" + active.module().id();
    }

    private static void trim() {
        while (TRANSITIONS.size() > MAX_ENTRIES) {
            var iterator = TRANSITIONS.keySet().iterator();
            if (!iterator.hasNext()) return;
            iterator.next();
            iterator.remove();
        }
    }

    private record Transition(float from, float target, long startedNanos) {
    }

    public record Sample(float magnifiedWeight, boolean settled, boolean targetMagnified) {
        private static final Sample HOLO = new Sample(0.0F, true, false);

        public float flippedWeight() {
            return 1.0F - Math.clamp(magnifiedWeight, 0.0F, 1.0F);
        }

        public boolean committedMagnified(float commitWeight) {
            float threshold = Math.clamp(commitWeight, 0.5F, 1.0F);
            // Optical switching is intentionally asymmetric. Enabling magnification must wait
            // until the physical lens is almost aligned, otherwise the magnified scene appears
            // in mid-air before the glass arrives. Disabling it must release the scope image as
            // soon as the lens starts leaving the optical path; retaining it until the inverse
            // threshold makes the old image hang inside a visibly closing magnifier.
            if (!targetMagnified) return false;
            if (settled) return true;
            return magnifiedWeight >= threshold;
        }
    }
}
