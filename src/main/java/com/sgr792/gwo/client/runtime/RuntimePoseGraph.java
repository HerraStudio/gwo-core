package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.client.animation.GunAnimationHandler;
import com.sgr792.gwo.client.animation.GunSprintingHandler;
import com.sgr792.gwo.client.animation.AimAnimationTimeline;
import com.sgr792.gwo.content.GunDefinition;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

public final class RuntimePoseGraph {
    private static long resolverEvents, graphEvents, layerEvents, bindingEvents, bindingSourceSelections,conditionViewBuilds,preparedArrayRebuilds,preparedArrayAllocations;
    public static void resetAllocationEvents(){resolverEvents=graphEvents=layerEvents=bindingEvents=bindingSourceSelections=conditionViewBuilds=preparedArrayRebuilds=preparedArrayAllocations=0;}
    public static AllocationEvents allocationEvents(){return new AllocationEvents(resolverEvents,graphEvents,layerEvents,bindingEvents,bindingSourceSelections,conditionViewBuilds,preparedArrayRebuilds,preparedArrayAllocations);}
    public static void conditionViewBuilt(){conditionViewBuilds++;} public static void preparedArraysRebuilt(){preparedArrayRebuilds++;preparedArrayAllocations+=2;}
    public record AllocationEvents(long resolvers,long graphs,long layers,long bindings,long sourceSelections,long conditionViews,long preparedRebuilds,long preparedAllocations) {}
    private RuntimePoseGraph() {
    }

    /** Refresh compiled layer bindings into generation-private primitive storage. */
    public static NumericBindings compileBindings(RuntimeAnimationSnapshot snapshot) {
        bindingEvents++;
        Graph graph=snapshot.poseGraph(); LayerBinding[] layers=new LayerBinding[graph.layers().size()];
        for(int i=0;i<layers.length;i++) {
            LayerNode n=graph.layers().get(i);
            boolean pairFromHip=n.pairedClipName()!=null&&!n.pairedClipName().isBlank();
            bindingSourceSelections++;
            RuntimeAnimationChannelHandler.Sequence source=firstConfiguredSequence(
                    RuntimeGunClient.INSTANCE.animations(),n.graphSettings());
            boolean transitionPair=source!=null&&!source.transitionPreviousClip().isBlank()
                    && source.transitionPreviousClip().equals(n.pairedStateName());
            layers[i]=new LayerBinding(n.graphLayer(),n.stateName(),n.clipName(),n.resolvedClip(),
                    n.timeSeconds(),n.weight(),
                    n.channel(),n.graphSettings(),source,pairFromHip,transitionPair,
                    source != null && source.hasStridePair() && "sprint".equals(n.graphLayer())
                            && n.stateName().equals(n.pairedStateName()));
        }
        return new NumericBindings(layers);
    }

    public static com.sgr792.gwo.client.render.context.PoseUpdate refreshInto(NumericBindings bindings,
            com.sgr792.gwo.client.render.context.PoseUpdate target, GunDefinition definition,
            GunAnimationCache.AnimationSet animationSet, RuntimeBaseSample base, float aim, float recoil,
            float progress, Map<String,String> variables,
            com.sgr792.gwo.client.render.context.PoseUpdate.LayerWriter writer) {
        var out=target;
        float emptyStateWeight = bindings.hasEmptyState
                ? 1.0F - emptySuppressionWeight(
                bindings, definition, animationSet, base, aim, progress)
                : 1.0F;
        for(int i=0;i<bindings.layers.length;i++) {
            LayerBinding layer=bindings.layers[i]; float time=layer.initialTime, weight=layer.initialWeight;
            RuntimeAnimationChannelHandler.Sequence sequence=layer.source;
            if (sequence != null && !boundSequenceIsLive(layer, RuntimeGunClient.INSTANCE.animations())) {
                // Numeric bindings deliberately retain Sequence references between structural
                // rebuilds. Never sample a reference that has since been removed/replaced: a
                // detached finite sequence keeps advancing forever and clip sampling clamps it
                // to one frame until another action happens to replace the pose structure.
                writer.write(i, 0.0F, 0.0F, 0.0F, 0.0F,
                        "action".equals(layer.graphLayer));
                continue;
            }
            if(sequence!=null) {
                float sequenceTime=sequence.timeSeconds();
                GunAnimationCache.Clip sampledClip=resolvedClip(layer.clip, layer.resolvedClip,
                        animationSet, definition);
                time=AimAnimationTimeline.sampleTime(layer.state,aim,
                        sampledClip==null?0.0F:sampledClip.length(),sequenceTime);
                // The outgoing pose already covers the transition. Fading the whole
                // crossfade in again would pull both clips back toward the base pose.
                weight=sequenceWeight(sequence,layer.channel,sampledClip,time,layer.settings,
                        Math.round(Math.clamp(progress, 0.0F, 1.0F) * 1000.0F));
                if("sprint".equals(layer.graphLayer)) weight*=sprintBlendWeight(definition,layer.state,
                        base==null?1:base.partialTick(),aim);
                if (isEmptyMechanicsLayer(layer.graphLayer)) {
                    float pairWeight = definition.pairedAimActions().containsKey(layer.state) ? aim : 1 - aim;
                    weight *= "recoil_paired_mechanics".equals(layer.graphLayer) ? pairWeight : 1 - pairWeight;
                }
            } else if (layer.graphLayer.startsWith("persistent_loop:")) {
                var loopClip = resolvedClip(layer.clip, layer.resolvedClip, animationSet, definition);
                time = RuntimeGunClient.INSTANCE.animations().persistentLoopTime(
                        layer.graphLayer.substring("persistent_loop:".length()), loopClip == null ? 0 : loopClip.length());
                weight = 1.0F;
            } else if ("idle_active".equals(layer.graphLayer)) {
                var idle=sampleActiveIdle(definition,base==null?0:base.clockSeconds(),aim,
                        resolvedClip(layer.clip, layer.resolvedClip, animationSet, definition), layer.channel);
                time=idle.time();weight=idle.weight();
            } else if ("aim_grip".equals(layer.graphLayer)) {
                weight = Math.clamp(aim, 0, 1);
            } else if ("empty_state".equals(layer.graphLayer)) {
                // Persistent empty pose and the suppressing authored action use complementary
                // weights. This prevents either a static_idle gap or an end-of-action snap.
                weight = emptyStateWeight;
            } else if ("fire_mode_state".equals(layer.graphLayer)) {
                // Keep this binding in every selector graph. A finite switch sequence is
                // removed on the client tick, while an already-published render snapshot can
                // remain alive for several render frames. Handing ownership over numerically
                // prevents those frames from falling through to the model's default selector
                // pose while the next structure is being published.
                weight = fireModeStateWeight(RuntimeGunClient.INSTANCE.animations(),
                        definition, animationSet);
            } else if ("canted_optic_handoff".equals(layer.graphLayer)) {
                // A direct handoff may compile at either endpoint of the cant spring. Keep this
                // layer resident and refresh its complementary weight every render frame;
                // otherwise the immutable snapshot can retain the endpoint value and either
                // lose optic ADS depth or carry that depth into the completed side-aim pose.
                weight = cantedAdsDepthHandoffWeight(
                        com.sgr792.gwo.client.animation.RuntimeGunState.preservedOpticAdsBase(),
                        com.sgr792.gwo.client.animation.RuntimeGunState.cantedAimProgress(
                                base == null ? 1.0F : base.partialTick()));
            }
            float pairedTime=time;
            float pair=0.0F;
            if(layer.transitionPair&&sequence!=null){
                pairedTime=sequence.transitionPreviousTime();
                pair=sequence.transitionPreviousWeight();
            }else if(layer.stridePair){
                pairedTime=sequence.strideAnchor();
                pair=sequence.strideAnchorWeight();
            }else if(layer.hasPair){
                pair=definition.pairedAimActions().containsKey(layer.state)?aim:1-aim;
            }
            writer.write(i,time,weight,pairedTime,Math.clamp(pair,0,1),"action".equals(layer.graphLayer));
        }
        return out;
    }

    static boolean suppressesIdle(String layer) {
        return "action".equals(layer)||"sprint".equals(layer);
    }

    private static IdleActivePlayback.Sample sampleActiveIdle(GunDefinition definition,double now,float aim,GunAnimationCache.Clip clip,
                                                              GunDefinition.AnimationChannel channel) {
        boolean busy=false;
        for(var layer:configuredLayers(definition)) {
            if(suppressesIdle(layer.name()) && renderOwnsPose(firstConfiguredSequence(
                    RuntimeGunClient.INSTANCE.animations(),layer.settings()))) {busy=true;break;}
        }
        IdleActivePlayback.Sample playback;
        // Editable plaintext clips on a protected target share that weapon's native clock owner.
        var target = definition == null ? null
                : com.sgr792.gwo.client.GltfModelCache.getGunIfReady(definition.gltfModel());
        boolean nativeTarget = clip != null && clip.nativeOnly() || target != null && target.hasNativePose();
        boolean variablePose = definition.animationMachine().script() != null
                && definition.animationMachine().script().hasHook("pose");
        if (nativeTarget && !variablePose) {
            var client=RuntimeGunClient.INSTANCE;
            if (!client.tryPrepareAnimation(definition)) return new IdleActivePlayback.Sample(0, 0);
            try {
                var state=client.nativeClockPose().activeIdle((float)now,busy);
                playback=new IdleActivePlayback.Sample(state.time(),state.weight());
            } catch(java.io.IOException failure) {throw new java.io.UncheckedIOException(failure);}
        } else playback=RuntimeGunClient.INSTANCE.idleActive().sample(variablePose ? channel : definition,now,busy,
                clip!=null && channel != null && channel.loop()?clip.length():0);
        float ads=Math.clamp(aim,0F,1F);
        ads=ads*ads*(3F-2F*ads);
        return new IdleActivePlayback.Sample(playback.time(),playback.weight()*(1F-ads));
    }

    private static float emptySuppressionWeight(NumericBindings bindings,
                                                GunDefinition definition,
                                                GunAnimationCache.AnimationSet animationSet,
                                                RuntimeBaseSample base,
                                                float aim,
                                                float progress) {
        if (bindings == null || definition == null) return 0.0F;
        float suppression = 0.0F;
        RuntimeAnimationChannelHandler animations = RuntimeGunClient.INSTANCE.animations();
        int actionProgress = Math.round(Math.clamp(progress, 0.0F, 1.0F) * 1000.0F);
        for (LayerBinding layer : bindings.layers) {
            RuntimeAnimationChannelHandler.Sequence sequence = layer.source;
            if (sequence == null || layer.channel == null || isEmptyMechanicsLayer(layer.graphLayer)
                    || !boundSequenceIsLive(layer, animations)) {
                continue;
            }
            GunAnimationCache.Clip sampledClip = resolvedClip(layer.clip, layer.resolvedClip,
                    animationSet, definition);
            float time = AimAnimationTimeline.sampleTime(layer.state, aim,
                    sampledClip == null ? 0.0F : sampledClip.length(), sequence.timeSeconds());
            float weight = sequenceWeight(sequence, layer.channel, sampledClip, time,
                    layer.settings, actionProgress);
            if ("sprint".equals(layer.graphLayer)) {
                weight *= sprintBlendWeight(definition,layer.state, base == null ? 1.0F : base.partialTick(),
                        aim);
            }
            suppression = Math.max(suppression, weight * emptySuppressionFactor(layer.state, layer.channel, definition, aim));
        }
        return Math.clamp(suppression, 0.0F, 1.0F);
    }
    public static final class NumericBindings {
        private final LayerBinding[] layers;
        private final boolean hasEmptyState;
        private NumericBindings(LayerBinding[] layers){
            this.layers=layers;
            boolean empty=false;
            for(LayerBinding layer:layers){
                if("empty_state".equals(layer.graphLayer)){empty=true;break;}
            }
            this.hasEmptyState=empty;
        }
        public int layerCount(){return layers.length;}
        boolean sourcesCurrent(RuntimeAnimationChannelHandler animations) {
            for (LayerBinding layer : layers) {
                if (layer.source != null && !boundSequenceIsCurrent(layer, animations)) return false;
            }
            return true;
        }
    }
    private record LayerBinding(String graphLayer,String state,String clip,
            GunAnimationCache.Clip resolvedClip,float initialTime,float initialWeight,
            GunDefinition.AnimationChannel channel,GunDefinition.PoseGraphLayer settings,
            RuntimeAnimationChannelHandler.Sequence source,boolean hasPair,boolean transitionPair,boolean stridePair) {}

    private static GunAnimationCache.Clip resolvedClip(String clipName, GunAnimationCache.Clip resolved,
            GunAnimationCache.AnimationSet animationSet, GunDefinition definition) {
        return resolved != null ? resolved : clip(animationSet, definition, clipName);
    }

    public static Graph resolve(GunDefinition definition,
                                GunAnimationCache.AnimationSet animationSet,
                                RuntimeBaseSample baseSample) {
        return resolve(definition, animationSet, baseSample, ItemStack.EMPTY);
    }

    public static Graph resolve(GunDefinition definition,
                                GunAnimationCache.AnimationSet animationSet,
                                RuntimeBaseSample baseSample,
                                ItemStack stack) {
        return resolve(definition, animationSet, baseSample, stack,
                partialTick -> com.sgr792.gwo.client.camera.GunWeaponStatus.INSTANCE.aimingProgress(partialTick));
    }

    static Graph resolve(GunDefinition definition,
                         GunAnimationCache.AnimationSet animationSet,
                         RuntimeBaseSample baseSample,
                         ItemStack stack,
                         AimProgressProvider aimProgressProvider) {
        return resolveView(definition,animationSet,baseSample,PoseConditionStateView.from(stack,definition),aimProgressProvider);
    }
    public static Graph resolveView(GunDefinition definition,GunAnimationCache.AnimationSet animationSet,
            RuntimeBaseSample baseSample,PoseConditionStateView stateView,AimProgressProvider aimProgressProvider) {
        resolverEvents++;
        AimProgressProvider aimProgress = aimProgressProvider == null ? partialTick -> 0.0F : aimProgressProvider;
        GunDefinition.PoseGraphSettings settings = definition == null ? null : definition.poseGraph();
        String baseClipName = baseSample == null
                ? (settings == null ? "idle" : settings.baseClip()) : baseSample.clipName();
        Map<String, String> states = states(stateView);
        baseClipName = RuntimeAnimationMemory.pose(definition, "idle", baseClipName, states);
        BaseNode base = new BaseNode(
                baseClipName,
                baseSample == null ? 0.0F : baseSample.timeSeconds(),
                baseSample != null && baseSample.empty(),
                baseSample == null ? 1.0F : baseSample.partialTick(),
                baseClip(animationSet, definition, baseClipName));
        if (definition == null || animationSet == null) {
            return new Graph(base, List.of());
        }
        List<LayerNode> layers = new ArrayList<>();

        RuntimeAnimationChannelHandler channels = RuntimeGunClient.INSTANCE.animations();
        List<ConfiguredLayer> configuredLayers = configuredLayers(definition);
        boolean reloadOwnsPose = channels.channel(GunAnimationHandler.RELOAD) != null;
        boolean suppressAimAdditive = suppressesAdditive(channels, configuredLayers, definition, true);
        float emptyStateWeight = 1.0F - emptySuppressionWeight(channels, configuredLayers,
                definition, animationSet, base.partialTick(), aimProgress);
        boolean aimAdded = false;
        for (ConfiguredLayer configured : configuredLayers) {
            // Reload is a full-pose action. Even if a late fire callback managed to publish a
            // recoil sequence during the hand-off tick, it must not be composed above reload.
            if (reloadOwnsPose && "recoil".equals(configured.name())) {
                continue;
            }
            if (!configured.settings().matches(states)) {
                continue;
            }
            RuntimeAnimationChannelHandler.Sequence sequence = firstConfiguredSequence(channels, configured.settings());
            if (!aimAdded && "action".equals(configured.name())) {
                boolean allowAimGrip = sequence != null
                        && allowsAimGripBlendDuringAction(sequence.logicalState());
                boolean relativeToAimGrip = allowAimGrip
                        && isAimRelativeReload(sequence.logicalState())
                        && hasStaticAimGrip(definition, animationSet, base, aimProgress);
                if (relativeToAimGrip) {
                    // Full-pose reload clips use the ordinary grip as their reference. Build the
                    // aimed grip first, then add the action delta relative to the base pose. Doing
                    // this in the old reverse order (action override, then aim quaternion) changes
                    // the rotation path because quaternion multiplication is not commutative.
                    addStaticAimLayers(layers, definition, animationSet, base,
                            suppressAimAdditive, true, aimProgress);
                    aimAdded = true;
                }
                addLayer(layers, configured.name(), configured.settings(), definition, animationSet, sequence,
                        base.partialTick(), aimProgress, relativeToAimGrip);
                if (!aimAdded) {
                    addStaticAimLayers(layers, definition, animationSet, base,
                            suppressAimAdditive, allowAimGrip, aimProgress);
                    aimAdded = true;
                }
                continue;
            }
            addLayer(layers, configured.name(), configured.settings(), definition, animationSet, sequence,
                    base.partialTick(), aimProgress, false);
            if (isAimTransitionLayer(configured.settings())) {
                addProgrammaticCantedOpticHandoff(layers, definition, animationSet,
                        base.partialTick());
            }
        }
        if (!aimAdded) {
            addStaticAimLayers(layers, definition, animationSet, base,
                    suppressAimAdditive, false, aimProgress);
        }
        addStaticFireModeState(layers, definition, animationSet, stateView,
                fireModeStateWeight(channels, definition, animationSet));
        addStaticBulletState(layers, definition, animationSet,
                stateView == null ? Map.of() : stateView.gunStates());
        addStaticEmptyState(layers, definition, animationSet, base, emptyStateWeight,
                stateView == null ? Map.of() : stateView.gunStates(), true);
        // Resident weapon/arm motion is composed after authored firing and action poses.
        addActiveIdle(layers, definition, animationSet, base, aimProgress,
                baseSample==null?0:baseSample.clockSeconds(), states);
        addPersistentLoops(layers, definition, animationSet);
        return new Graph(base, List.copyOf(layers));
    }

    private static void addPersistentLoops(List<LayerNode> layers, GunDefinition definition,
                                           GunAnimationCache.AnimationSet animations) {
        definition.poseGraph().persistentLoops().forEach((name, loop) -> {
            String clipName = definition.animationClip(loop.clip());
            var clip = animations.exactClip(clipName);
            if (clip == null) return;
            var mask = new GunDefinition.PoseGraphLayer("", List.of(), "override", 1000, true,
                    loop.bones(), List.of(), Map.of(), new int[]{0, 0, 1000, 1000});
            float time = RuntimeGunClient.INSTANCE.animations().persistentLoopTime(name, clip.length());
            layers.add(new LayerNode("persistent_loop:" + name, "", clipName, time, 1, "override",
                    null, mask, "", "", 0, 0, clip, null));
        });
    }

    private static void addActiveIdle(List<LayerNode> layers, GunDefinition definition,
                                      GunAnimationCache.AnimationSet animations, BaseNode base,
                                      AimProgressProvider aim,double clockSeconds,Map<String,String> states) {
        // Explicit content opt-in. Keep the reference pose static for ADS/attachment alignment.
        String state = RuntimeAnimationMemory.pose(definition, "idle_active", "idle_active", states);
        GunDefinition.AnimationChannel channel=definition.animationController().channel(state);
        if(channel==null)return;
        String name=definition.animationClip(channel.clip());
        GunAnimationCache.Clip clip=animations.exactClip(name);
        if(clip==null)return;
        var settings=new GunDefinition.PoseGraphLayer("",List.of(),"bind_additive",0,true,
                channel.boneMask(),List.of(),Map.of(),new int[]{0,0,1000,1000});
        var playback=sampleActiveIdle(definition,clockSeconds,aim.aimingProgress(base.partialTick()),clip,channel);
        // Recoil preserves the resident phase; full actions fade it out and ADS scales its weight.
        layers.add(new LayerNode("idle_active",state,name,playback.time(),
                playback.weight(),"bind_additive",channel,settings,
                "","",0.0F,0.0F,clip,null));
    }

    private static boolean isAimTransitionLayer(GunDefinition.PoseGraphLayer layer) {
        if (layer == null) return false;
        if (GunAnimationHandler.AIM_TRANSITION.equals(layer.channel())) return true;
        return layer.channels().contains(GunAnimationHandler.AIM_TRANSITION);
    }

    /** Stable optical reference; never reads live action channels or the cant spring. */
    public static Graph opticReference(GunDefinition definition,
                                       GunAnimationCache.AnimationSet animationSet,
                                       PoseConditionStateView stateView) {
        String baseName = definition.poseGraph().baseClip();
        Map<String, String> states = new HashMap<>(stateView == null ? Map.of() : stateView.gunStates());
        states.put("aiming", "true");
        states.put("ads_pose_limit", "1.0");
        BaseNode base = new BaseNode(baseName, 0.0F, "0".equals(states.get("ammo")), 1.0F,
                baseClip(animationSet, definition, baseName));
        List<LayerNode> layers = new ArrayList<>();
        boolean aimAdded = false;
        for (ConfiguredLayer configured : configuredLayers(definition)) {
            if (!configured.settings().matches(states)) continue;
            if (!aimAdded && "action".equals(configured.name())) {
                addStaticAimLayers(layers, definition, animationSet, base, false, false, tick -> 1.0F);
                aimAdded = true;
            }
            if (!isAimTransitionLayer(configured.settings())) continue;
            GunDefinition.AnimationChannel channel = definition.animationController().channel(GunAnimationHandler.AIM_IN);
            if (channel == null) continue;
            GunAnimationCache.Clip clip = clip(animationSet, definition, channel.clip());
            if (clip == null) continue;
            String blend = channel.blend() != null && !channel.blend().isBlank() ? channel.blend()
                    : configured.settings().blend() == null || configured.settings().blend().isBlank()
                    ? definition.poseGraph().defaultBlend() : configured.settings().blend();
            layers.add(new LayerNode(configured.name(), GunAnimationHandler.AIM_IN, channel.clip(),
                    clip.length(), channelWeight(channel, clip, clip.length())
                    * configured.settings().actionProgressWeight(1000), blend, channel, configured.settings(),
                    "", "", 0.0F, 0.0F, clip, null));
        }
        if (!aimAdded) addStaticAimLayers(layers, definition, animationSet, base, false, false, tick -> 1.0F);
        addStaticFireModeState(layers, definition, animationSet, stateView, 1.0F);
        addStaticBulletState(layers, definition, animationSet, states);
        addStaticEmptyState(layers, definition, animationSet, base, 1.0F, states, true);
        return new Graph(base, List.copyOf(layers));
    }

    private static void addProgrammaticCantedOpticHandoff(List<LayerNode> layers,
                                                           GunDefinition definition,
                                                           GunAnimationCache.AnimationSet animationSet,
                                                           float partialTick) {
        boolean preservedBase = com.sgr792.gwo.client.animation.RuntimeGunState
                .preservedOpticAdsBase();
        if (!preservedBase) return;
        float weight = cantedAdsDepthHandoffWeight(preservedBase,
                com.sgr792.gwo.client.animation.RuntimeGunState.cantedAimProgress(partialTick));

        GunDefinition.AnimationChannel channel = definition.animationController()
                .channel(GunAnimationHandler.AIM_IN);
        if (channel == null) return;
        String clipName = channel.clip();
        GunAnimationCache.Clip clip = clip(animationSet, definition, clipName);
        if (clip == null) return;

        // Side aim itself remains programmatic. The authored aim_in endpoint and the cant spring
        // are complementary in both directions: optic -> side releases ADS depth from 1 to 0,
        // while side -> optic restores it from 0 to 1. Keeping the layer resident at zero lets
        // NumericBindings update the live spring without rebuilding the immutable pose graph.
        layers.add(new LayerNode("canted_optic_handoff", GunAnimationHandler.AIM_IN,
                clipName, clip.length(), weight, "override", channel, null,
                "", "", 0.0F, 0.0F, clip, null));
    }

    static float cantedAdsDepthHandoffWeight(boolean preservedOpticBase,
                                              float cantedProgress) {
        if (!preservedOpticBase) return 0.0F;
        float linear = 1.0F - Math.clamp(cantedProgress, 0.0F, 1.0F);
        return linear * linear * (3.0F - 2.0F * linear);
    }

    static GunDefinition.PoseGraphLayer actionLayerSettings(GunDefinition definition) {
        if (definition == null) return null;
        for (ConfiguredLayer configured : configuredLayers(definition)) {
            if ("action".equals(configured.name())) return configured.settings();
        }
        return null;
    }

    private static final IdentityPairSnapshot<List<ConfiguredLayer>> CONFIGURED_LAYERS = new IdentityPairSnapshot<>();
    private static final IdentityPairSnapshot<GunDefinition.PoseGraphLayer> FIRE_MODE_LAYER = new IdentityPairSnapshot<>();

    private static List<ConfiguredLayer> configuredLayers(GunDefinition definition) {
        var settings = definition.poseGraph();
        return CONFIGURED_LAYERS.get(settings, null, () -> compileConfiguredLayers(settings));
    }

    private static List<ConfiguredLayer> compileConfiguredLayers(GunDefinition.PoseGraphSettings settings) {
        if (settings == null || settings.layers().isEmpty()) {
            return List.of(
                    new ConfiguredLayer("aim_transition", new GunDefinition.PoseGraphLayer("aim_transition",
                            List.of(GunAnimationHandler.AIM_TRANSITION), "override", 120, true,
                            List.of(), List.of(), Map.of(), new int[] {0, 0, 1000, 1000})),
                    new ConfiguredLayer("sprint", new GunDefinition.PoseGraphLayer("sprint",
                            List.of(GunAnimationHandler.SPRINT), "override", 80, true,
                            List.of(), List.of(), Map.of(), new int[] {0, 0, 1000, 1000})),
                    new ConfiguredLayer("action", new GunDefinition.PoseGraphLayer("action",
                            List.of(GunAnimationHandler.RELOAD, GunAnimationHandler.HAND_ACTION,
                                    GunAnimationHandler.ACTION, GunAnimationHandler.INSPECT,
                                    GunAnimationHandler.SWITCH_FIRE_MODE),
                            "override", 100, true, List.of(), List.of(), Map.of(), new int[] {0, 0, 1000, 1000})),
                    new ConfiguredLayer("empty_state", new GunDefinition.PoseGraphLayer("empty_state",
                            List.of(GunAnimationHandler.EMPTY_STATE), "additive", 150, true,
                            List.of(), List.of(), Map.of(), new int[] {0, 0, 1000, 1000})),
                    new ConfiguredLayer("fire_mode_state", new GunDefinition.PoseGraphLayer("fire_mode_state",
                            List.of(GunAnimationHandler.FIRE_MODE_STATE), "override", 175, true,
                            List.of(), List.of(), Map.of(), new int[] {0, 0, 1000, 1000})),
                    new ConfiguredLayer("recoil", new GunDefinition.PoseGraphLayer("recoil",
                            List.of(GunAnimationHandler.RECOIL), "additive", 200, true,
                            List.of(), List.of(), Map.of(), new int[] {0, 0, 1000, 1000})));
        }
        return settings.layers().entrySet().stream()
                .filter(entry -> entry.getValue().enabled())
                .map(entry -> new ConfiguredLayer(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingInt(layer -> layer.settings().priority()))
                .toList();
    }

    private static RuntimeAnimationChannelHandler.Sequence firstConfiguredSequence(
            RuntimeAnimationChannelHandler channels, GunDefinition.PoseGraphLayer layer) {
        if (channels == null || layer == null) return null;
        List<String> channelNames = layer.channels().isEmpty()
                ? List.of(layer.channel())
                : layer.channels();
        for (String channelName : channelNames) {
            RuntimeAnimationChannelHandler.Sequence sequence = channels.channel(channelName);
            if (sequence != null) return sequence;
        }
        return null;
    }

    private static boolean boundSequenceIsLive(LayerBinding layer,
                                                RuntimeAnimationChannelHandler animations) {
        return boundSequenceIsCurrent(layer, animations) && renderOwnsPose(layer.source);
    }

    /**
     * Finite actions normally release their pose as soon as their authored clock ends, even if
     * structural removal waits for the next client tick. Holster is the exception: during a
     * GWO-to-GWO handoff the outgoing gun remains the render-locked model until that structural
     * boundary. Releasing its action layer early exposes static_idle for one render frame.
     */
    static boolean renderOwnsPose(RuntimeAnimationChannelHandler.Sequence sequence) {
        if (sequence == null) return false;
        if (!sequence.finished()) return true;
        String logicalState = sequence.logicalState();
        return logicalState != null
                && (GunAnimationHandler.HOLSTER.equals(logicalState)
                || logicalState.startsWith("drop_"));
    }

    private static boolean boundSequenceIsCurrent(LayerBinding layer,
                                                   RuntimeAnimationChannelHandler animations) {
        if (layer == null || layer.source == null) return true;
        RuntimeAnimationChannelHandler.Sequence current = firstConfiguredSequence(animations, layer.settings);
        return current == layer.source && layer.state.equals(current.clipName());
    }

    private static boolean suppressesAdditive(RuntimeAnimationChannelHandler channels,
                                              List<ConfiguredLayer> configuredLayers,
                                              GunDefinition definition,
                                              boolean aimAdditive) {
        if (channels == null || configuredLayers == null || definition == null) return false;
        for (ConfiguredLayer configured : configuredLayers) {
            RuntimeAnimationChannelHandler.Sequence sequence = firstConfiguredSequence(channels, configured.settings());
            // A finite action can reach its end between render frames and remain in the
            // channel table until the next client tick. Suppression follows visible pose
            // ownership, so the persistent empty pose can resume on that exact frame.
            if (!renderOwnsPose(sequence)) continue;
            GunDefinition.AnimationChannel channel = definition.animationController().channel(sequence.clipName());
            if (channel == null) continue;
            if (aimAdditive && channel.suppressAimAdditive()) return true;
            if (!aimAdditive && channel.suppressEmptyAdditive()) return true;
        }
        return false;
    }

    private static float emptySuppressionWeight(RuntimeAnimationChannelHandler channels,
                                                List<ConfiguredLayer> configuredLayers,
                                                GunDefinition definition,
                                                GunAnimationCache.AnimationSet animationSet,
                                                float partialTick,
                                                AimProgressProvider aimProgressProvider) {
        if (channels == null || configuredLayers == null || definition == null) return 0.0F;
        float suppression = 0.0F;
        int actionProgress = RuntimeGunClient.INSTANCE.tasks().variables()
                .getInt(RuntimeGunTasks.ACTION_PROGRESS, 1000);
        float aim = Math.clamp(aimProgressProvider.aimingProgress(partialTick), 0.0F, 1.0F);
        for (ConfiguredLayer configured : configuredLayers) {
            RuntimeAnimationChannelHandler.Sequence sequence = firstConfiguredSequence(
                    channels, configured.settings());
            if (!renderOwnsPose(sequence)) continue;
            String stateName = sequence.clipName();
            GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
            if (channel == null) continue;
            String clipName = channel.clip();
            GunAnimationCache.Clip sampledClip = clip(animationSet, definition, clipName);
            float time = AimAnimationTimeline.sampleTime(stateName, aim,
                    sampledClip == null ? 0.0F : sampledClip.length(), sequence.timeSeconds());
            float weight = sequenceWeight(sequence, channel, sampledClip, time,
                    configured.settings(), actionProgress);
            if ("sprint".equals(configured.name())) {
                weight *= sprintBlendWeight(definition, stateName, partialTick, aim);
            }
            suppression = Math.max(suppression, weight * emptySuppressionFactor(stateName, channel, definition, aim));
        }
        return Math.clamp(suppression, 0.0F, 1.0F);
    }

    static boolean allowsAimGripBlendDuringAction(String actionState) {
        if (selectorSwitchState(actionState)) return true;
        return switch (actionState == null ? "" : actionState) {
            case GunAnimationHandler.RELOAD,
                    GunAnimationHandler.EMPTY_RELOAD,
                    GunAnimationHandler.AIM_RELOAD,
                    GunAnimationHandler.EMPTY_AIM_RELOAD,
                    GunAnimationHandler.SELECT_FIRE_EMPTY,
                    GunAnimationHandler.AIM_SELECT_FIRE_EMPTY -> true;
            default -> false;
        };
    }

    private static void addLayer(List<LayerNode> layers,
                                 String graphLayer,
                                 GunDefinition.PoseGraphLayer graphSettings,
                                 GunDefinition definition,
                                 GunAnimationCache.AnimationSet animationSet,
                                 RuntimeAnimationChannelHandler.Sequence sequence,
                                 float partialTick,
                                 AimProgressProvider aimProgressProvider,
                                 boolean relativeToAimGrip) {
        // Ordinary finished actions release immediately. A render-locked holster retains its
        // authored tail until the structural handoff removes the sequence on the next tick.
        if (!renderOwnsPose(sequence)) return;
        String stateName = sequence.clipName() == null || sequence.clipName().isBlank()
                ? graphSettings.channel()
                : sequence.clipName();
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        String clipName = channel == null ? stateName : channel.clip();
        int actionProgress = RuntimeGunClient.INSTANCE.tasks().variables()
                .getInt(RuntimeGunTasks.ACTION_PROGRESS, 1000);
        GunAnimationCache.Clip sampledClip = clip(animationSet, definition, clipName);
        float aimProgress = Math.clamp(aimProgressProvider.aimingProgress(partialTick), 0.0F, 1.0F);
        float sequenceTime = AimAnimationTimeline.sampleTime(stateName, aimProgress,
                sampledClip == null ? 0.0F : sampledClip.length(), sequence.timeSeconds());
        float weight = sequenceWeight(sequence, channel, sampledClip, sequenceTime,
                graphSettings, actionProgress);
        if ("sprint".equals(graphLayer)) {
            weight *= sprintBlendWeight(definition, stateName, partialTick, aimProgress);
        }
        // A live channel must stay in the structural graph even at a zero-weight fade
        // endpoint. The coordinator refreshes time/weight numerically; omitting frame
        // zero would cache a graph with no binding for the rest of the entire action.
        String channelBlend = channel == null ? "" : channel.blend();
        String blend = relativeToAimGrip ? "additive"
                : channelBlend != null && !channelBlend.isBlank()
                ? channelBlend
                : graphSettings.blend() == null || graphSettings.blend().isBlank()
                ? definition.poseGraph().defaultBlend()
                : graphSettings.blend();
        AimActionPair aimActionPair = aimActionPair(stateName, definition, animationSet, sequenceTime,
                partialTick, aimProgressProvider);
        float transitionWeight = sequence.transitionPreviousWeight();
        // A restarted aimed action can have two possible companions: its ordinary hip/ADS pair
        // and the outgoing frame captured by the playback transition. At the full-ADS endpoint
        // the authored hip pair is structurally resident but contributes zero weight. Do not let
        // that zero-weight entry hide the outgoing frame; doing so restarts aim_fire from frame
        // zero in one render frame when a shot lands during a canted-to-optic handoff.
        if ((aimActionPair == AimActionPair.NONE || aimActionPair.weight() <= 0.0F)
                && transitionWeight > 0.0F) {
            String previousState = sequence.transitionPreviousClip();
            GunDefinition.AnimationChannel previousChannel = definition.animationController().channel(previousState);
            String previousClip = previousChannel == null ? previousState : previousChannel.clip();
            if (clip(animationSet, definition, previousClip) != null) {
                aimActionPair = new AimActionPair(previousState, previousClip,
                        sequence.transitionPreviousTime(), transitionWeight);
            }
        }
        if (aimActionPair == AimActionPair.NONE && "sprint".equals(graphLayer) && sequence.hasStridePair()) {
            // Keep both samples bound on the ground as well. A jump then changes only numeric values.
            aimActionPair = new AimActionPair(stateName, clipName, sequence.strideAnchor(), sequence.strideAnchorWeight());
        }
        GunDefinition.AnimationChannel pairedChannel = definition.animationController().channel(aimActionPair.stateName());
        GunDefinition.AnimationChannel emptyChannel = definition.animationController().channel(GunAnimationHandler.EMPTY_ADDITIVE);
        boolean splitMechanics = "recoil".equals(graphLayer) && "additive".equals(blend)
                && channel != null && pairedChannel != null && emptyChannel != null
                && !emptyChannel.boneMask().isEmpty()
                && (channel.suppressEmptyAdditive() != pairedChannel.suppressEmptyAdditive()
                    || !channel.boneMask().equals(pairedChannel.boneMask()));
        GunDefinition.PoseGraphLayer bodySettings = graphSettings;
        if (splitMechanics) {
            List<String> excluded = new ArrayList<>(graphSettings.excludeBoneMask());
            excluded.addAll(emptyChannel.boneMask());
            bodySettings = maskedSettings(graphSettings, graphSettings.boneMask(), excluded);
        }
        layers.add(new LayerNode(graphLayer, stateName, clipName, sequenceTime, weight, blend,
                channel, bodySettings, aimActionPair.stateName(), aimActionPair.clipName(),
                aimActionPair.timeSeconds(), aimActionPair.weight(), sampledClip,
                clip(animationSet, definition, aimActionPair.clipName())));
        if (splitMechanics) {
            var mechanicsSettings = maskedSettings(graphSettings, emptyChannel.boneMask(), graphSettings.excludeBoneMask());
            // Keep both contributions resident at zero weight as well, so changing aim is numeric only.
            layers.add(new LayerNode("recoil_primary_mechanics", stateName, clipName, sequenceTime,
                    weight * (1 - aimActionPair.weight()), "additive", withoutFollowers(channel), mechanicsSettings,
                    "", "", 0, 0, sampledClip, null));
            layers.add(new LayerNode("recoil_paired_mechanics", stateName, aimActionPair.clipName(), aimActionPair.timeSeconds(),
                    weight * aimActionPair.weight(), "additive", withoutFollowers(pairedChannel), mechanicsSettings,
                    "", "", 0, 0, clip(animationSet, definition, aimActionPair.clipName()), null));
        }
    }

    private static boolean isEmptyMechanicsLayer(String name) {
        return "recoil_primary_mechanics".equals(name) || "recoil_paired_mechanics".equals(name);
    }

    private static float emptySuppressionFactor(String state, GunDefinition.AnimationChannel channel,
                                                GunDefinition definition, float aim) {
        float primary = channel.suppressEmptyAdditive() ? 1 : 0;
        var paired = pairedAimChannel(state, definition);
        if (paired == null) return primary;
        float pairedWeight = definition.pairedAimActions().containsKey(state) ? aim : 1 - aim;
        return primary * (1 - pairedWeight) + (paired.suppressEmptyAdditive() ? 1 : 0) * pairedWeight;
    }

    private static GunDefinition.AnimationChannel pairedAimChannel(String state, GunDefinition definition) {
        String paired = definition.pairedAimActions().get(state);
        if (paired != null) return definition.animationController().channel(paired);
        for (var entry : definition.pairedAimActions().entrySet())
            if (state.equals(entry.getValue())) return definition.animationController().channel(entry.getKey());
        return null;
    }

    private static GunDefinition.PoseGraphLayer maskedSettings(GunDefinition.PoseGraphLayer settings,
                                                               List<String> mask, List<String> excluded) {
        return new GunDefinition.PoseGraphLayer(settings.channel(), settings.channels(), settings.blend(),
                settings.priority(), settings.enabled(), mask, excluded, settings.conditions(),
                settings.actionProgressWeight(), settings.weightCurve());
    }

    private static GunDefinition.AnimationChannel withoutFollowers(GunDefinition.AnimationChannel c) {
        return new GunDefinition.AnimationChannel(c.clip(), c.layer(), c.fadeIn(), c.fadeOut(), c.loop(),
                c.boneMask(), c.lockFire(), c.duration(), c.speed(), c.keepLastFrame(), c.sampleTime(),
                c.stateConditions(), c.suppressAimAdditive(), c.suppressEmptyAdditive(), c.clipStartTime(),
                c.clipEndTime(), c.nextState(), c.blend(), "", List.of(), c.preserveAmmoPose(), "authored");
    }

    private static AimActionPair aimActionPair(String stateName,
                                               GunDefinition definition,
                                               GunAnimationCache.AnimationSet animationSet,
                                               float timeSeconds,
                                               float partialTick,
                                               AimProgressProvider aimProgressProvider) {
        AimPairState pair = aimPairState(stateName, definition);
        String pairedState = pair.stateName();
        if (pairedState.isBlank()) {
            return AimActionPair.NONE;
        }
        GunDefinition.AnimationChannel pairedChannel = definition.animationController().channel(pairedState);
        if (pairedChannel == null) {
            return AimActionPair.NONE;
        }
        String pairedClip = pairedChannel.clip();
        if (clip(animationSet, definition, pairedClip) == null) {
            return AimActionPair.NONE;
        }
        float aimWeight = Math.clamp(aimProgressProvider.aimingProgress(partialTick), 0.0F, 1.0F);
        float pairedWeight = pair.aimed() ? 1.0F - aimWeight : aimWeight;
        // Keep the authored hip/ADS pair structurally present at both endpoints. The numeric
        // refresh changes only its weight, so beginning or ending ADS during a live action does
        // not rebuild the layer and briefly hand arm ownership back to the idle pose.
        return new AimActionPair(pairedState, pairedClip, timeSeconds, pairedWeight);
    }

    private static AimPairState aimPairState(String stateName, GunDefinition definition) {
        if (stateName == null || stateName.isBlank() || definition == null
                || definition.pairedAimActions().isEmpty()) {
            return AimPairState.NONE;
        }
        String aimed = definition.pairedAimActions().get(stateName);
        if (aimed != null && !aimed.isBlank()) {
            return new AimPairState(aimed, false);
        }
        for (Map.Entry<String, String> entry : definition.pairedAimActions().entrySet()) {
            if (stateName.equals(entry.getValue())) {
                return new AimPairState(entry.getKey(), true);
            }
        }
        return AimPairState.NONE;
    }

    private static void addStaticEmptyState(List<LayerNode> layers,
                                            GunDefinition definition,
                                            GunAnimationCache.AnimationSet animationSet,
                                            BaseNode base,
                                            float weight,
                                            Map<String, String> states,
                                            boolean preserveChannelMask) {
        if (definition == null || animationSet == null || base == null || base.clipName() == null) {
            return;
        }
        if (!base.empty()) {
            return;
        }
        String stateName = ModuleAnimationOverrides.resolve(states,
                stateOnLayer(definition, "empty_state", GunAnimationHandler.EMPTY_ADDITIVE), definition);
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        String clipName = channel == null ? stateName : channel.clip();
        GunAnimationCache.Clip clip = clip(animationSet, definition, clipName);
        if (clip == null) {
            return;
        }
        // Gameplay keeps the configured bolt-only mask. The isolated refit preview must sample
        // the complete authored empty pose so detached magazine, follower and ammunition bones
        // follow the same clip as the receiver.
        layers.add(new LayerNode("empty_state", stateName, clipName,
                channel == null ? 0.0F : channel.sampleTime(),
                Math.clamp(weight, 0.0F, 1.0F), "additive",
                preserveChannelMask ? channel : null, null,
                "", "", 0.0F, 0.0F, clip, null));
    }

    /** The authored switch clip exclusively owns j_firesel until its terminal frame. */
    static boolean switchAnimationOwnsFireSelector(RuntimeAnimationChannelHandler channels,
                                                    GunDefinition definition,
                                                    GunAnimationCache.AnimationSet animationSet) {
        if (channels == null || definition == null || animationSet == null) return false;
        RuntimeAnimationChannelHandler.Sequence sequence = channels.channel(
                GunAnimationHandler.SWITCH_FIRE_MODE);
        if (sequence == null || sequence.finished() || !selectorSwitchState(sequence.logicalState())) {
            return false;
        }
        GunDefinition.AnimationChannel channel = definition.animationController().channel(sequence.logicalState());
        String clipName = channel == null ? sequence.clipName() : channel.clip();
        GunAnimationCache.Clip clip = clip(animationSet, definition, clipName);
        if (clip == null) return false;
        // Selector names vary by weapon (MP7 uses j_selector). Use the authored
        // endpoint masks so the persistent pose cannot override a live switch.
        for (String state : List.of(GunAnimationHandler.FIREMODE_SEMI_STATIC,
                GunAnimationHandler.FIREMODE_AUTO_STATIC, GunAnimationHandler.FIREMODE_BURST_STATIC,
                GunAnimationHandler.FIREMODE_CHARGE_STATIC)) {
            GunDefinition.AnimationChannel endpoint = definition.animationController().channel(state);
            if (endpoint == null || endpoint.boneMask().isEmpty()) continue;
            for (String bone : clip.bones().keySet()) {
                if (endpoint.affects(bone) && (channel == null || channel.affects(bone))) return true;
            }
        }
        return clip.bones().containsKey("j_firesel")
                && (channel == null || channel.affects("j_firesel"));
    }

    static float fireModeStateWeight(RuntimeAnimationChannelHandler channels,
                                     GunDefinition definition,
                                     GunAnimationCache.AnimationSet animationSet) {
        return switchAnimationOwnsFireSelector(channels, definition, animationSet) ? 0.0F : 1.0F;
    }

    private static boolean selectorSwitchState(String state) {
        return switch (state == null ? "" : state) {
            case GunAnimationHandler.SWITCH_FIRE_MODE,
                    GunAnimationHandler.AIM_SWITCH_FIRE_MODE,
                    GunAnimationHandler.SWITCH_TO_SEMI,
                    GunAnimationHandler.SWITCH_TO_BURST,
                    GunAnimationHandler.SWITCH_TO_AUTO,
                    GunAnimationHandler.SWITCH_TO_CHARGE,
                    GunAnimationHandler.AIM_SWITCH_TO_SEMI,
                    GunAnimationHandler.AIM_SWITCH_TO_BURST,
                    GunAnimationHandler.AIM_SWITCH_TO_AUTO,
                    GunAnimationHandler.AIM_SWITCH_TO_CHARGE -> true;
            default -> false;
        };
    }

    private static boolean addStaticBulletState(List<LayerNode> layers,
                                                GunDefinition definition,
                                                GunAnimationCache.AnimationSet animationSet,
                                                Map<String, String> states) {
        if (definition == null || animationSet == null || states == null) {
            return false;
        }
        int ammo = intState(states, "ammo_pose_ammo", intState(states, "ammo", -1));
        int capacity = intState(states, "ammo_pose_capacity", intState(states, "capacity", -1));
        if (ammo < 0 || capacity <= 0) {
            return false;
        }
        String stateName = ModuleAnimationOverrides.resolve(states,
                stateOnLayer(definition, "ammo_state", GunAnimationHandler.BULLET_ADDITIVE), definition);
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        if (channel == null) {
            return false;
        }
        String clipName = definition.perRoundReload() != null && definition.perRoundReload().enabled()
                && !definition.perRoundReload().shellPoseClip().isBlank()
                ? definition.perRoundReload().shellPoseClip() : channel.clip();
        GunAnimationCache.Clip clip = clip(animationSet, definition, clipName);
        if (clip == null) {
            return false;
        }
        boolean perRound = definition.perRoundReload() != null
                && definition.perRoundReload().enabled();
        float time = perRound
                ? perRoundBulletSampleTime(ammo, capacity, clip.length(),
                        definition.perRoundReload().animationFps())
                : bulletSampleTime(ammo, capacity, clip.length());
        if (definition.animationMachine().script() != null) {
            time = scriptAmmoTime(definition, perRound ? "per_round" : "magazine", ammo, capacity, clip.length());
        }
        GunDefinition.PoseGraphLayer graphSettings = definition.poseGraph() == null
                ? null
                : definition.poseGraph().layers().get("ammo_state");
        if (graphSettings == null) {
            graphSettings = new GunDefinition.PoseGraphLayer(
                    "ammo_state", List.of("ammo_state"), "override", 160, true,
                    List.of("j_ammo_", "j_mag_follower"), List.of(), Map.of(),
                    new int[] {0, 0, 1000, 1000});
        }
        if (perRound) {
            graphSettings = releaseAuthoredActionAmmoBones(graphSettings, layers);
        }
        String blend = graphSettings.blend() == null || graphSettings.blend().isBlank()
                ? "override"
                : graphSettings.blend();
        layers.add(new LayerNode("ammo_state", stateName, clipName, time, 1.0F,
                blend, channel, graphSettings,
                "", "", 0.0F, 0.0F, clip, null,
                states.getOrDefault("reload_magazine_pose_root", ""),
                definition.animationMachine().script() == null
                        ? bulletSampleTime(intState(states, "reload_magazine_pose_rounds", ammo), capacity, clip.length())
                        : scriptAmmoTime(definition, "magazine", intState(states, "reload_magazine_pose_rounds", ammo), capacity, clip.length())));
        return true;
    }

    static float bulletSampleTime(int ammo, int capacity, float clipLength) {
        if (capacity <= 0 || clipLength <= 0.0F) {
            return 0.0F;
        }
        int spent = Math.clamp(capacity - ammo, 0, capacity);
        return clipLength * spent / capacity;
    }

    private static float scriptAmmoTime(GunDefinition definition, String kind, int ammo, int capacity, float length) {
        double value = definition.animationMachine().script().call("sample",
                org.luaj.vm2.LuaValue.valueOf(kind), org.luaj.vm2.LuaValue.valueOf(ammo),
                org.luaj.vm2.LuaValue.valueOf(capacity), org.luaj.vm2.LuaValue.valueOf(length),
                org.luaj.vm2.LuaValue.valueOf(definition.perRoundReload().animationFps())).checkdouble();
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Lua ammo sample must be finite");
        return (float) Math.clamp(value, 0, length);
    }

    /**
     * Tube-shell additive clips describe a visible-shell pose and an empty pose, followed
     * by a loop-closing copy of the visible pose. They are not one frame per tube round, so the
     * weapon capacity must not be spread across the clip. Keep the shell visible while any
     * ammunition remains and sample the penultimate authored frame only when fully empty.
     */
    static float perRoundBulletSampleTime(int ammo, int capacity, float clipLength,
                                          float animationFps) {
        if (capacity <= 0 || clipLength <= 0.0F || animationFps <= 0.0F) {
            return 0.0F;
        }
        int clampedAmmo = Math.clamp(ammo, 0, capacity);
        return clampedAmmo > 0
                ? 0.0F
                : Math.max(0.0F, clipLength - 1.0F / animationFps);
    }

    /**
     * Per-round reload clips animate the loose shell and the shell already retained by the tube.
     * The persistent ammo-state layer is appended after finite action layers, so allowing it to
     * write the same bones would replace the authored reload position with the idle marker pose.
     * Release only ammo-state bones that the live action clip actually contains; all remaining
     * follower/count bones continue to use the persistent state layer.
     */
    private static GunDefinition.PoseGraphLayer releaseAuthoredActionAmmoBones(
            GunDefinition.PoseGraphLayer ammoLayer, List<LayerNode> layers) {
        if (ammoLayer == null || layers == null || layers.isEmpty()) return ammoLayer;
        Set<String> excluded = new LinkedHashSet<>(ammoLayer.excludeBoneMask());
        int originalSize = excluded.size();
        for (LayerNode layer : layers) {
            if (layer == null || layer.weight() <= 0.0F || !"action".equals(layer.graphLayer())
                    || layer.resolvedClip() == null) {
                continue;
            }
            for (String boneName : layer.resolvedClip().bones().keySet()) {
                if (ammoLayer.affects(boneName)) excluded.add(boneName);
            }
        }
        if (excluded.size() == originalSize) return ammoLayer;
        return new GunDefinition.PoseGraphLayer(
                ammoLayer.channel(), ammoLayer.channels(), ammoLayer.blend(), ammoLayer.priority(),
                ammoLayer.enabled(), ammoLayer.boneMask(), List.copyOf(excluded),
                ammoLayer.conditions(), ammoLayer.actionProgressWeight(), ammoLayer.weightCurve());
    }

    private static int intState(Map<String, String> states, String key, int fallback) {
        String value = states.get(key);
        if (value == null || value.isBlank()) return fallback;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static void addStaticFireModeState(List<LayerNode> layers,
                                               GunDefinition definition,
                                               GunAnimationCache.AnimationSet animationSet,
                                               PoseConditionStateView stateView,
                                               float weight) {
        if (definition == null || animationSet == null || stateView == null || stateView.fireModeState().isBlank()) {
            return;
        }
        String stateName = stateView.fireModeState();
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        if (channel == null) {
            return;
        }
        String clipName = channel.clip();
        GunAnimationCache.Clip clip = clip(animationSet, definition, clipName);
        if (clip == null) {
            return;
        }
        GunDefinition.PoseGraphLayer graphSettings = FIRE_MODE_LAYER.get(clip, null,
                () -> new GunDefinition.PoseGraphLayer(GunAnimationHandler.FIRE_MODE_STATE,
                        List.of(GunAnimationHandler.FIRE_MODE_STATE), "override", 175, true,
                        clip.bones().keySet().stream().sorted().toList(), List.of(), Map.of(),
                        new int[] {0, 0, 1000, 1000}));
        layers.add(new LayerNode("fire_mode_state", stateName, clipName, channel.sampleTime(),
                weight, "override", channel, graphSettings,
                "", "", 0.0F, 0.0F, clip, null));
    }

    private static void addStaticAimLayers(List<LayerNode> layers,
                                           GunDefinition definition,
                                           GunAnimationCache.AnimationSet animationSet,
                                           BaseNode base,
                                           boolean gripSuppressed,
                                           boolean allowAimGrip,
                                           AimProgressProvider aimProgressProvider) {
        if (definition == null || animationSet == null || base == null) {
            return;
        }
        float weight = aimProgressProvider.aimingProgress(base.partialTick());
        if (weight <= 0.0F) {
            return;
        }
        float clampedWeight = Math.clamp(weight, 0.0F, 1.0F);
        if (!gripSuppressed || allowAimGrip) {
            addStaticAimLayer(layers, definition, animationSet, "aim_grip", "ads_up_additive",
                    "delta_additive", clampedWeight);
        }
    }

    private static void addStaticAimLayer(List<LayerNode> layers,
                                          GunDefinition definition,
                                          GunAnimationCache.AnimationSet animationSet,
                                          String graphLayer,
                                          String stateName,
                                          String blend,
                                          float weight) {
        GunDefinition.AnimationChannel channel = definition.animationController().channel(stateName);
        if (channel == null) {
            return;
        }
        String clipName = channel.clip();
        GunAnimationCache.Clip clip = clip(animationSet, definition, clipName);
        if (clip == null) {
            return;
        }
        String configuredBlend = channel.blend();
        String resolvedBlend = configuredBlend == null || configuredBlend.isBlank()
                ? blend : configuredBlend;
        layers.add(new LayerNode(graphLayer, stateName, clipName, channel.sampleTime(),
                weight, resolvedBlend, channel, null,
                "", "", 0.0F, 0.0F, clip, null));
    }

    private static GunAnimationCache.Clip clip(GunAnimationCache.AnimationSet animationSet,
                                               GunDefinition definition,
                                               String clipName) {
        if (animationSet == null || definition == null || clipName == null || clipName.isBlank()) {
            return null;
        }
        return animationSet.exactClip(definition.animationClip(clipName));
    }

    private static boolean isAimRelativeReload(String actionState) {
        return com.sgr792.gwo.animation.WeaponAnimationNames.isReload(actionState);
    }

    private static String stateOnLayer(GunDefinition definition, String layer, String preferred) {
        if (definition.animationController().channel(preferred) != null) return preferred;
        return definition.animationController().channels().entrySet().stream()
                .filter(e -> layer.equals(e.getValue().layer()))
                .map(Map.Entry::getKey).sorted().findFirst().orElse(preferred);
    }

    private static boolean hasStaticAimGrip(GunDefinition definition,
                                            GunAnimationCache.AnimationSet animationSet,
                                            BaseNode base,
                                            AimProgressProvider aimProgressProvider) {
        if (definition == null || animationSet == null || base == null
                || aimProgressProvider.aimingProgress(base.partialTick()) <= 0.0F) {
            return false;
        }
        GunDefinition.AnimationChannel channel = definition.animationController().channel("ads_up_additive");
        return channel != null && clip(animationSet, definition, channel.clip()) != null;
    }

    private static GunAnimationCache.Clip baseClip(GunAnimationCache.AnimationSet animationSet,
                                                   GunDefinition definition,
                                                   String clipName) {
        if (animationSet == null || definition == null || clipName == null || clipName.isBlank()) {
            return null;
        }
        return animationSet.clip(definition.animationClip(clipName));
    }

    private static float channelWeight(GunDefinition.AnimationChannel channel,
                                       GunAnimationCache.Clip clip,
                                       float timeSeconds) {
        return channelWeight(channel, clip, timeSeconds, false);
    }

    private static float sequenceWeight(RuntimeAnimationChannelHandler.Sequence sequence,
                                        GunDefinition.AnimationChannel channel,
                                        GunAnimationCache.Clip clip, float time,
                                        GunDefinition.PoseGraphLayer settings, int progress) {
        return channelWeight(channel, clip, time, sequence.transitionPreviousWeight() > 0.0F)
                * (settings == null ? 1.0F : settings.actionProgressWeight(sequence.actionProgress(progress)))
                * sequence.recoveryWeight();
    }

    private static float channelWeight(GunDefinition.AnimationChannel channel,
                                       GunAnimationCache.Clip clip,
                                       float timeSeconds, boolean hasOutgoingPose) {
        if (channel == null) return 1.0F;
        float weight = 1.0F;
        float clipStart = Math.max(0.0F, channel.clipStartTime());
        float localTime = Math.max(0.0F, timeSeconds - clipStart);
        if (channel.fadeIn() > 0.0F && !hasOutgoingPose) {
            weight = Math.min(weight, localTime / channel.fadeIn());
        }
        if (!channel.loop() && channel.fadeOut() > 0.0F && clip != null && clip.length() > 0.0F) {
            float clipEnd = channel.clipEndTime() >= 0.0F
                    ? Math.min(clip.length(), channel.clipEndTime())
                    : clip.length();
            float remaining = clipEnd - timeSeconds;
            if (remaining < channel.fadeOut()) {
                weight = Math.min(weight, Math.max(0.0F, remaining / channel.fadeOut()));
            }
        }
        return Math.max(0.0F, Math.min(1.0F, weight));
    }

    private static float sprintBlendWeight(GunDefinition definition, String stateName, float partialTick, float aim) {
        float aimSuppress = 1.0F - Math.clamp(aim * 1.35F, 0.0F, 1.0F);
        if (sprintExit(definition, stateName)) {
            return Math.clamp(aimSuppress, 0.0F, 1.0F);
        }
        float sprint = GunSprintingHandler.INSTANCE.progress(partialTick);
        return Math.clamp(sprint * aimSuppress, 0.0F, 1.0F);
    }

    private static Map<String, String> states(PoseConditionStateView stateView) {
        Map<String, String> overrides = new HashMap<>(RuntimeGunClient.INSTANCE.tasks().variables().asStringMap());
        overrides.putAll(RuntimeGunClient.INSTANCE.animations().recoveryVariables());
        overrides.putAll(RuntimeGunClient.INSTANCE.properties().asStringMap());
        return PoseStateMap.overlay(stateView == null ? Map.of() : stateView.gunStates(), overrides);
    }

    public record Graph(BaseNode base, List<LayerNode> layers) {
        public Graph { graphEvents++; }
        public PoseStructuralKey structuralKey(String definitionIdentity, String animationSetIdentity,
                String resourceIdentity, String moduleSignature, String armProfile, String shaderCompatibility) {
            return PoseStructuralKey.from(this, definitionIdentity, animationSetIdentity, resourceIdentity,
                    moduleSignature, armProfile, shaderCompatibility);
        }
        public LayerNode primaryAction() {
            for (LayerNode layer : layers) {
                if ("action".equals(layer.graphLayer())) return layer;
            }
            return null;
        }

        public String signature() {
            StringBuilder builder = new StringBuilder(base.clipName()).append('@')
                    .append(Math.round(base.timeSeconds() * 1000.0F))
                    .append(base.empty() ? ":empty" : ":loaded")
                    .append(":aim").append(Math.round(
                            com.sgr792.gwo.client.camera.GunWeaponStatus.INSTANCE.aimingProgress(base.partialTick()) * 1000.0F));
            for (LayerNode layer : layers) {
                builder.append('|').append(layer.graphLayer())
                        .append(':').append(layer.stateName())
                        .append(':').append(layer.clipName())
                        .append(':').append(Math.round(layer.timeSeconds() * 1000.0F))
                        .append(':').append(Math.round(layer.weight() * 1000.0F))
                        .append(':').append(layer.blend());
            }
            return builder.toString();
        }

        public String cacheSignature() {
            StringBuilder builder = new StringBuilder(base.clipName())
                    .append(base.empty() ? ":empty" : ":loaded")
                    .append(":aim").append(Math.round(
                            com.sgr792.gwo.client.camera.GunWeaponStatus.INSTANCE.aimingProgress(base.partialTick()) * 1000.0F));
            for (LayerNode layer : layers) {
                builder.append('|').append(layer.graphLayer())
                        .append(':').append(layer.stateName())
                        .append(':').append(layer.clipName())
                        .append(':').append(layer.blend());
            }
            return builder.toString();
        }
    }

    public record BaseNode(String clipName, float timeSeconds, boolean empty, float partialTick,
                           GunAnimationCache.Clip resolvedClip) {
        public BaseNode(String clipName, float timeSeconds, boolean empty, float partialTick) {
            this(clipName, timeSeconds, empty, partialTick, null);
        }

        public BaseNode(String clipName, float timeSeconds, boolean empty) {
            this(clipName, timeSeconds, empty, 1.0F, null);
        }
    }

    public record LayerNode(String graphLayer, String stateName, String clipName,
                            float timeSeconds, float weight, String blend,
                            GunDefinition.AnimationChannel channel,
                            GunDefinition.PoseGraphLayer graphSettings,
                            String pairedStateName,
                            String pairedClipName,
                            float pairedTimeSeconds,
                            float pairedWeight,
                            GunAnimationCache.Clip resolvedClip,
                            GunAnimationCache.Clip resolvedPairedClip,
                            String magazinePoseRoot, float magazinePoseTime) {
        public LayerNode(String graphLayer, String stateName, String clipName,
                         float timeSeconds, float weight, String blend,
                         GunDefinition.AnimationChannel channel,
                         GunDefinition.PoseGraphLayer graphSettings,
                         String pairedStateName, String pairedClipName,
                         float pairedTimeSeconds, float pairedWeight,
                         GunAnimationCache.Clip resolvedClip, GunAnimationCache.Clip resolvedPairedClip) {
            this(graphLayer, stateName, clipName, timeSeconds, weight, blend, channel, graphSettings,
                    pairedStateName, pairedClipName, pairedTimeSeconds, pairedWeight,
                    resolvedClip, resolvedPairedClip, "", 0.0F);
        }
        public LayerNode { layerEvents++; }
        public LayerNode(String graphLayer, String stateName, String clipName,
                         float timeSeconds, float weight, String blend,
                         GunDefinition.AnimationChannel channel,
                         GunDefinition.PoseGraphLayer graphSettings,
                         String pairedStateName,
                         String pairedClipName,
                         float pairedTimeSeconds,
                         float pairedWeight) {
            this(graphLayer, stateName, clipName, timeSeconds, weight, blend, channel, graphSettings,
                    pairedStateName, pairedClipName, pairedTimeSeconds, pairedWeight, null, null);
        }

        public LayerNode(String graphLayer, String stateName, String clipName,
                         float timeSeconds, float weight, String blend,
                         GunDefinition.AnimationChannel channel,
                         GunDefinition.PoseGraphLayer graphSettings) {
            this(graphLayer, stateName, clipName, timeSeconds, weight, blend, channel, graphSettings,
                    "", "", 0.0F, 0.0F, null, null);
        }

        public boolean affects(String boneName) {
            return weight > 0.0F
                    && (graphSettings == null || graphSettings.affects(boneName))
                    && (channel == null || channel.affects(boneName));
        }
    }
    private record ConfiguredLayer(String name, GunDefinition.PoseGraphLayer settings) {}

    static boolean sprintExit(GunDefinition definition, String state) {
        if (GunAnimationHandler.SPRINT_OUT.equals(state) || GunAnimationHandler.SUPER_SPRINT_OUT.equals(state)) return true;
        var action = definition == null ? null : definition.animationMachine().action("sprint");
        String phase = action == null ? null : action.statePhases().get(state);
        return "exit".equals(phase) || "super_exit".equals(phase);
    }

    private record AimActionPair(String stateName, String clipName, float timeSeconds, float weight) {
        private static final AimActionPair NONE = new AimActionPair("", "", 0.0F, 0.0F);
    }

    private record AimPairState(String stateName, boolean aimed) {
        private static final AimPairState NONE = new AimPairState("", false);
    }

    @FunctionalInterface
    public interface AimProgressProvider {
        float aimingProgress(float partialTick);
    }
}
