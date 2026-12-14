package com.sgr792.gwo.client;

import static com.sgr792.gwo.client.render.context.GunDisplayContext.isFirstPerson;

import com.sgr792.gwo.client.camera.GunCameraSystem;
import com.sgr792.gwo.client.camera.GunWeaponStatus;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.client.render.context.ModuleVisualState;
import com.sgr792.gwo.client.runtime.ClientModuleTreeCache;
import com.sgr792.gwo.client.runtime.RuntimeBonePoseCache;
import com.sgr792.gwo.client.sight.HybridSightAnimator;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.item.GunData;
import com.sgr792.gwo.modular.HybridSightState;
import java.lang.ref.WeakReference;
import java.util.Map;

/** Interprets optic modes and physical lens visibility; does not submit rendering work. */
final class ModuleOpticalPolicy {
    private static long sampledFrame = -1;
    private static WeakReference<GunRenderContext> sampledContext = new WeakReference<>(null);
    private static GunDefinition.ModuleDefinition sampledModule;
    private static HybridSightAnimator.Sample sampledOptic;

    private ModuleOpticalPolicy() {}

    /** The stencil opening and optical decoration must start on the same rendered frame. */
    static float scopeBlend(GunDefinition.ModuleDefinition module,
                            GunRenderContext context, float progress) {
        return MagnifiedScopeOptics.adsBlend(progress,
                opticalFloatState(module, "scope_ads_blend_start", context, 0.55F),
                opticalFloatState(module, "scope_ads_blend_end", context, 0.92F));
    }

    private static float floatState(GunDefinition.ModuleDefinition module, String key, float fallback) {
        if (module == null) return fallback;
        String value = module.states().get(key);
        if (value == null || value.isBlank()) return fallback;
        try {
            float parsed = Float.parseFloat(value);
            return Float.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    static int intState(GunDefinition.ModuleDefinition module, String key, int fallback) {
        if (module == null) return fallback;
        try {
            return Math.max(1, Integer.parseInt(module.states().getOrDefault(key, Integer.toString(fallback))));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    static HybridSightAnimator.Sample hybridSample(GunDefinition.ModuleDefinition module,
                                                   GunRenderContext renderContext) {
        if (!HybridSightState.isHybrid(module) || renderContext == null) return null;
        long frame = RuntimeBonePoseCache.frameIndex();
        if (frame == sampledFrame && module == sampledModule && sampledContext.refersTo(renderContext)) {
            return sampledOptic;
        }
        // Bones, glass and reticle share one instant of the transition for this draw.
        HybridSightAnimator.Sample sample = resolveHybridSample(module, renderContext);
        sampledFrame = frame;
        sampledContext = new WeakReference<>(renderContext);
        sampledModule = module;
        sampledOptic = sample;
        return sample;
    }

    private static HybridSightAnimator.Sample resolveHybridSample(GunDefinition.ModuleDefinition module,
                                                                 GunRenderContext renderContext) {
        String activeSight = GunData.usingSightId(renderContext.stack());
        ClientModuleTreeCache.Snapshot snapshot = renderContext.modules();
        var active = snapshot.hybrid(activeSight, renderContext.definition());
        if (active == null || !module.id().equals(active.unit().moduleId())) return null;
        return HybridSightAnimator.sample(renderContext.stack(), active);
    }

    static boolean projectedReticle(GunDefinition.ModuleDefinition module,
                                            GunRenderContext renderContext) {
        HybridSightAnimator.Sample hybrid = hybridSample(module, renderContext);
        if (hybrid != null) {
            HybridSightState.Channel channel = hybridMagnified(module, hybrid)
                    ? HybridSightState.Channel.SCOPE : HybridSightState.Channel.HOLO;
            return HybridSightState.opticType(module, channel) == GunDefinition.OpticModeType.REFLEX;
        }
        return module != null && Boolean.parseBoolean(
                module.states().getOrDefault("projected_reticle", "false"));
    }

    static String opticalState(GunDefinition.ModuleDefinition module, String key,
                                       GunRenderContext renderContext, String fallback) {
        HybridSightAnimator.Sample hybrid = hybridSample(module, renderContext);
        if (hybrid == null) {
            return HybridSightState.opticalState(module, key, true, fallback);
        }
        return HybridSightState.opticalState(module, key, hybridMagnified(module, hybrid), fallback);
    }

    static float opticalFloatState(GunDefinition.ModuleDefinition module, String key,
                                           GunRenderContext renderContext, float fallback) {
        String value = opticalState(module, key, renderContext, Float.toString(fallback));
        if (value == null || value.isBlank()) return fallback;
        try {
            float parsed = Float.parseFloat(value);
            return Float.isFinite(parsed) ? parsed : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean hybridMagnified(GunDefinition.ModuleDefinition module,
                                           HybridSightAnimator.Sample sample) {
        if (sample == null) return false;
        return HybridSightAnimator.opticalReady(module, sample);
    }

    static float lensVariantWeight(GunDefinition.ModuleDefinition module,
                                           ModuleVisualState.TransparentEntry entry,
                                           GunRenderContext renderContext) {
        if (module == null || entry == null || renderContext == null) return 1.0F;
        String normal = opticalVisibilityState(module, "lens_normal_node", renderContext, "");
        String ads = opticalVisibilityState(module, "lens_ads_node", renderContext, "");
        String far = opticalVisibilityState(module, "lens_far_node", renderContext, "");
        String stencil = opticalVisibilityState(module, "rear_lens_node", renderContext, "");
        HybridSightAnimator.Sample hybrid = hybridSample(module, renderContext);
        boolean separateLenses = hybrid != null && HybridSightState.mode(module) != HybridSightState.Mode.ELECTRONIC;
        boolean magnifiedScope = hybrid != null ? separateLenses && hybridMagnified(module, hybrid)
                : !module.states().getOrDefault("scope_stencil_node", "").isBlank()
                || floatState(module, "scope_rate", 1.0F) > 1.0F;
        if (separateLenses) {
            Map<String, String> holoStates = module.opticModes().holo().states();
            Map<String, String> scopeStates = module.opticModes().scope().states();
            String holoNormal = holoStates.getOrDefault("lens_normal_node", "");
            String holoAds = holoStates.getOrDefault("lens_ads_node", "");
            String holoFar = holoStates.getOrDefault("lens_far_node", "");
            String holoStencil = holoStates.getOrDefault("rear_lens_node", "");
            if (magnifiedScope) {
                if (matchesTransparentEntry(entry, holoFar)) return 1.0F;
                if (matchesTransparentEntry(entry, holoNormal)
                        || matchesTransparentEntry(entry, holoAds)
                        || matchesTransparentEntry(entry, holoStencil)) return 0.0F;
            } else {
                String scopeStencil = scopeStates.getOrDefault("scope_stencil_node", "");
                String scopeRelief = scopeStates.getOrDefault("scope_relief_node", "");
                String scopeReflection = scopeStates.getOrDefault("scope_reflection_node", "");
                String scopeAds = scopeStates.getOrDefault("lens_ads_node", "");
                if (matchesTransparentEntry(entry, scopeStencil)
                        || matchesTransparentEntry(entry, scopeRelief)
                        || matchesTransparentEntry(entry, scopeReflection)
                        || matchesTransparentEntry(entry, scopeAds)) return 0.0F;
            }
        }
        String scopeFront = opticalVisibilityState(module, "scope_front_lens_node", renderContext, "");
        String scopeRear = opticalVisibilityState(module, "scope_rear_lens_node", renderContext, stencil);
        if (magnifiedScope && (matchesTransparentEntry(entry, scopeFront)
                || matchesTransparentEntry(entry, scopeRear))) {
            // World and preview glass must not follow the observing player's ADS.
            if (!renderContext.firstPerson()) return 1.0F;
            float progress = GunCameraSystem.renderedAimProgress(renderContext.partialTick());
            return 1.0F - scopeBlend(module, renderContext, progress);
        }
        // Reflex rear-lens helpers are stencil-only. A magnified scope's rear lens is physical
        // glass: show it at hip and let tag_lense_hide remove it only after ADS begins.
        if (matchesTransparentEntry(entry, stencil) && !magnifiedScope) return 0.0F;
        boolean normalEntry = matchesTransparentEntry(entry, normal);
        boolean adsEntry = matchesTransparentEntry(entry, ads);
        boolean farEntry = matchesTransparentEntry(entry, far);
        if (!normalEntry && !adsEntry && !farEntry) return 1.0F;

        if (!isFirstPerson(renderContext.displayContext())) {
            return farEntry ? 1.0F : 0.0F;
        }

        float start = floatState(module, "lens_ads_blend_start", 0.70F);
        float end = Math.max(start + 0.001F, floatState(module, "lens_ads_blend_end", 0.95F));
        float progress = GunWeaponStatus.INSTANCE.aimingProgress(renderContext.partialTick());
        float blend = Math.clamp((progress - start) / (end - start), 0.0F, 1.0F);
        blend = blend * blend * (3.0F - 2.0F * blend);
        if (adsEntry) return blend;
        if (normalEntry) return 1.0F - blend;
        return 0.0F;
    }

    /**
     * Visibility selectors belong to one authored optic mode. Common scope post-processing
     * fields may be inherited, but must not implicitly turn shared physical glass into a
     * mode-local hide/fade target.
     */
    private static String opticalVisibilityState(GunDefinition.ModuleDefinition module,
                                                 String key,
                                                 GunRenderContext renderContext,
                                                 String fallback) {
        HybridSightAnimator.Sample hybrid = hybridSample(module, renderContext);
        boolean magnified = hybrid == null || hybridMagnified(module, hybrid);
        return HybridSightState.opticalModeState(module, key, magnified, fallback);
    }

    private static boolean matchesTransparentEntry(ModuleVisualState.TransparentEntry entry, String nodeName) {
        return nodeName != null && !nodeName.isBlank() && entry.matches(nodeName, nodeName);
    }

}
