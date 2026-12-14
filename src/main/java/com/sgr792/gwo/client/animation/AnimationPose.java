package com.sgr792.gwo.client.animation;

import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.content.GunDefinition;
import com.sgr792.gwo.client.render.context.PoseUpdate;
import com.sgr792.gwo.client.runtime.AmmoPoseLayerOwnership;
import com.sgr792.gwo.client.runtime.RuntimePoseGraph;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class AnimationPose {
    private RuntimePoseGraph.Graph publishedGraph;
    private GunAnimationCache.AnimationSet publishedAnimations;
    private GunDefinition publishedDefinition;
    private com.sgr792.gwo.media.RuntimePose.Graph staticNativeGraph;

    static AnimationPose nativeDisplay(GltfModelCache.BakedGltfModel model,
            GunAnimationCache.AnimationSet animations, com.sgr792.gwo.media.RuntimePose.Graph graph) {
        if (model == null || !model.hasNativePose()) throw new IllegalArgumentException("Native display model required");
        AnimationPose pose = new AnimationPose(model, null, 0);
        pose.publishedAnimations = java.util.Objects.requireNonNull(animations);
        pose.staticNativeGraph = java.util.Objects.requireNonNull(graph);
        return pose;
    }

    public GunAnimationCache.AnimationSet nativeAnimations() { return publishedAnimations; }

    /** Reuses published structural decisions and this view's numeric samples, never global channels. */
    public com.sgr792.gwo.media.RuntimePose.Graph nativeGraph() {
        if (staticNativeGraph != null) return staticNativeGraph;
        if (publishedGraph == null || publishedAnimations == null)
            throw new IllegalStateException("Native retarget requires a published runtime graph");
        PoseUpdate values = new PoseUpdate(timeSeconds, 0, 0,
                layers.stream().map(l -> l.timeSeconds).toList(), layers.stream().map(l -> l.weight).toList(),
                layers.stream().map(l -> l.pairedTimeSeconds).toList(), layers.stream().map(l -> l.pairedWeight).toList(),
                partialTick, 0, 0, 0, false, Map.of());
        return com.sgr792.gwo.client.runtime.NativeRuntimePoseGraph.compile(publishedGraph, values, name -> {
            if (publishedAnimations.exactClip(name) != null) return name;
            String resolved = publishedDefinition == null ? name : publishedDefinition.animationClip(name);
            return publishedAnimations.exactClip(resolved) == null ? null : resolved;
        });
    }
    private final GltfModelCache.BakedGltfModel model;
    private final boolean nativeEvaluationRequired;
    private final GunAnimationCache.Clip clip;
    private final boolean baseLoop;
    private float timeSeconds;
    // Retargeted views use the same authored channels; bind components still come from each target.
    private Map<GunAnimationCache.BoneAnimation, ChannelSample> channelSamples = new java.util.IdentityHashMap<>();
    private final List<PoseLayer> layers;
    private final GunDefinition.CantedAimSettings cantedAim;
    private float partialTick;
    private long revision;
    private long sourceRevision = -1;
    private final Map<GltfModelCache.BakedGltfModel, AnimationPose> attachmentViews = new java.util.IdentityHashMap<>();
    private record AttachmentBinding(GltfModelCache.BakedGltfModel model, String suffix, String root) {}
    private Map<AttachmentBinding, AnimationPose> boundViews;
    private AnimationPose sourcePose;
    private String sourceSuffix, attachmentRoot;
    private record LocalBinding(GltfModelCache.NodeInfo source, String name, float units, Matrix4f bindOffset) {}
    private Map<String, LocalBinding> localBindings;
    private final Map<String, Matrix4f> animatedGlobals = new HashMap<>();
    private final Map<String, LocalSample> sampledLocals = new HashMap<>();
    // Model topology does not change during this pose owner's lifetime; not shared with retargets.
    private final Map<String, Boolean> chamberOwnership = new HashMap<>();
    private Map<GltfModelCache.NodeInfo, LocalPose> bindSamples = new java.util.IdentityHashMap<>();
    // Immutable reference samples survive numeric updates and attachment retargeting.
    // Only views of the same model share references; absent tracks use its bind transform.
    private Map<GunAnimationCache.Clip, Map<String, LocalPose>> clipStartReferences = new java.util.IdentityHashMap<>();

    public AnimationPose(GltfModelCache.BakedGltfModel model, GunAnimationCache.Clip clip, float timeSeconds) {
        this(model, clip, timeSeconds, List.of(), null, 1.0F);
    }

    /** Samples the base clip using the action channel's loop policy, rather than the asset default. */
    public AnimationPose(GltfModelCache.BakedGltfModel model, GunAnimationCache.Clip clip,
                         float timeSeconds, boolean loop) {
        this(model, clip, timeSeconds, List.of(), null, 1.0F, loop);
    }

    /** A deterministic display pose that samples only the model's authored bind transforms. */
    public static AnimationPose bindPose(GltfModelCache.BakedGltfModel model) {
        return new AnimationPose(model, null, 0.0F);
    }

    private AnimationPose(GltfModelCache.BakedGltfModel model, GunAnimationCache.Clip clip, float timeSeconds,
                          List<PoseLayer> layers, GunDefinition.CantedAimSettings cantedAim,
                          float partialTick) {
        this(model, clip, timeSeconds, layers, cantedAim, partialTick, clip != null && clip.loop());
    }

    private AnimationPose(GltfModelCache.BakedGltfModel model, GunAnimationCache.Clip clip, float timeSeconds,
                          List<PoseLayer> layers, GunDefinition.CantedAimSettings cantedAim,
                          float partialTick, boolean baseLoop) {
        this.model = model;
        this.clip = clip;
        this.baseLoop = baseLoop;
        this.timeSeconds = timeSeconds;
        this.layers = List.copyOf(layers);
        this.nativeEvaluationRequired = model != null && model.hasNativePose()
                || clip != null && clip.nativeOnly()
                || layers.stream().anyMatch(layer -> layer.clip != null && layer.clip.nativeOnly()
                        || layer.pairedClip != null && layer.pairedClip.nativeOnly());
        this.cantedAim = cantedAim;
        this.partialTick = partialTick;
    }

    public GunAnimationCache.Clip clip() {
        return clip;
    }

    public float sampleTime(GunAnimationCache.Clip target) {
        if (target == null) return -1F;
        for (PoseLayer layer : layers) if (layer.clip == target && layer.weight > .01F) return layer.timeSeconds;
        return clip == target ? timeSeconds : -1F;
    }

    public float timeSeconds() {
        return timeSeconds;
    }

    /** Creates an independent numeric view while retaining immutable clip topology. */
    public AnimationPose fork() {
        return copyFor(model);
    }

    /** Retargets the same immutable animation graph to an attachment model with shared bone names. */
    public AnimationPose retarget(GltfModelCache.BakedGltfModel targetModel) {
        return copyFor(targetModel);
    }

    /** Borrowed render-thread view, valid until this owner's next numeric update.
     * Independent published snapshots must continue to use retarget()/fork(). */
    public AnimationPose retargetView(GltfModelCache.BakedGltfModel targetModel) {
        AnimationPose view = attachmentViews.get(targetModel);
        if (view == null) {
            // Bound lifetime and memory even if attachments are replaced repeatedly.
            if (attachmentViews.size() >= 32) attachmentViews.clear();
            view = copyFor(targetModel);
            view.channelSamples = channelSamples;
            attachmentViews.put(targetModel, view);
        }
        return updateView(view);
    }

    /** A shared attachment has its own bind pose and reads only the selected hand's motion. */
    public AnimationPose retargetView(GltfModelCache.BakedGltfModel targetModel, String suffix, String root) {
        if (suffix.isEmpty()) return retargetView(targetModel);
        if (boundViews == null) boundViews = new HashMap<>();
        var key = new AttachmentBinding(targetModel, suffix, root);
        AnimationPose view = boundViews.get(key);
        if (view == null) {
            if (boundViews.size() >= 64) boundViews.clear();
            view = copyFor(targetModel);
            view.channelSamples = channelSamples;
            view.sourcePose = this;
            view.sourceSuffix = suffix;
            view.attachmentRoot = root;
            view.localBindings = new HashMap<>();
            boundViews.put(key, view);
        }
        return updateView(view);
    }

    private AnimationPose updateView(AnimationPose view) {
        if (view.sourceRevision != revision) {
            view.timeSeconds = timeSeconds;
            view.partialTick = partialTick;
            for (int i = 0; i < layers.size(); i++) {
                PoseLayer source = layers.get(i), target = view.layers.get(i);
                target.timeSeconds = source.timeSeconds;
                target.weight = source.weight;
                target.pairedTimeSeconds = source.pairedTimeSeconds;
                target.pairedWeight = source.pairedWeight;
            }
            view.animatedGlobals.clear();
            view.revision++;
            view.sourceRevision = revision;
        }
        return view;
    }

    private AnimationPose copyFor(GltfModelCache.BakedGltfModel targetModel) {
        List<PoseLayer> copies = new ArrayList<>(layers.size());
        for (PoseLayer layer : layers) {
            copies.add(new PoseLayer(layer.graphLayer, layer.clip, layer.timeSeconds, layer.weight, layer.channel,
                    layer.graphSettings, layer.blend, layer.sourceIndex, layer.pairedClip, layer.pairedTimeSeconds,
                    layer.pairedWeight, layer.preserveAmmo, layer.magazinePoseRoot, layer.magazinePoseTime));
        }
        AnimationPose copy = new AnimationPose(targetModel, clip, timeSeconds, copies, cantedAim, partialTick, baseLoop);
        if (targetModel == model) copy.clipStartReferences = clipStartReferences;
        copy.bindSamples = bindSamples;
        copy.publishedGraph = publishedGraph;
        copy.publishedAnimations = publishedAnimations;
        copy.publishedDefinition = publishedDefinition;
        copy.staticNativeGraph = staticNativeGraph;
        return copy;
    }

    /** Updates every numeric sample while retaining the structural pose owner. Render-thread only. */
    public void update(PoseUpdate update) {
        if (update == null) return;
        if (sameSamples(update)) {

            return;
        }

        revision++;
        timeSeconds = update.baseTime();
        partialTick = update.partialTick();
        for (PoseLayer layer : layers) {
            if (layer.sourceIndex < update.layerCount()) {
                layer.timeSeconds = update.layerTime(layer.sourceIndex);
                layer.weight = update.layerWeight(layer.sourceIndex);
                layer.pairedTimeSeconds = update.pairedTime(layer.sourceIndex);
                layer.pairedWeight = update.pairedWeight(layer.sourceIndex);
            } else {
                // The numeric publication may observe a just-finished channel before the
                // structural owner is replaced. A missing layer is inactive, not a request
                // to keep displaying its previous sample.
                layer.timeSeconds = 0.0F;
                layer.weight = 0.0F;
                layer.pairedTimeSeconds = 0.0F;
                layer.pairedWeight = 0.0F;
            }
        }
        animatedGlobals.clear();
    }

    // Compare values, not PoseUpdate identity: slot-owned updates are mutable and reused.
    private boolean sameSamples(PoseUpdate update) {
        if (Float.compare(timeSeconds, update.baseTime()) != 0
                || Float.compare(partialTick, update.partialTick()) != 0) return false;
        for (PoseLayer layer : layers) {
            int i = layer.sourceIndex;
            boolean present = i < update.layerCount();
            if (Float.compare(layer.timeSeconds, present ? update.layerTime(i) : 0F) != 0
                    || Float.compare(layer.weight, present ? update.layerWeight(i) : 0F) != 0
                    || Float.compare(layer.pairedTimeSeconds, present ? update.pairedTime(i) : 0F) != 0
                    || Float.compare(layer.pairedWeight, present ? update.pairedWeight(i) : 0F) != 0) return false;
        }
        return true;
    }

    public static AnimationPose runtime(GltfModelCache.BakedGltfModel model,
            GunAnimationCache.AnimationSet animationSet, RuntimePoseGraph.Graph graph) {
        return runtime(model, animationSet, graph, null, 1.0F);
    }

    public static AnimationPose runtime(GltfModelCache.BakedGltfModel model,
            GunAnimationCache.AnimationSet animationSet, RuntimePoseGraph.Graph graph,
            GunDefinition definition, float partialTick) {
        RuntimePoseGraph.Graph safe = graph == null
                ? new RuntimePoseGraph.Graph(new RuntimePoseGraph.BaseNode("", 0, false), List.of()) : graph;
        List<PoseLayer> layers = new ArrayList<>();
        for (int i = 0; i < safe.layers().size(); i++) {
            RuntimePoseGraph.LayerNode node = safe.layers().get(i);
            GunAnimationCache.Clip resolvedClip = node.resolvedClip() != null
                    ? node.resolvedClip() : animationSet.clip(node.clipName());
            GunAnimationCache.Clip resolvedPairedClip = node.resolvedPairedClip() != null
                    ? node.resolvedPairedClip()
                    : node.pairedClipName() == null || node.pairedClipName().isBlank()
                    ? null : animationSet.clip(node.pairedClipName());
            layers.add(new PoseLayer(node.graphLayer(), resolvedClip, node.timeSeconds(), node.weight(),
                    node.channel(), node.graphSettings(), node.blend(), i,
                    resolvedPairedClip,
                    node.pairedTimeSeconds(), node.pairedWeight(),
                    AmmoPoseLayerOwnership.preservesAmmoDuringAction(node.stateName(), node.channel()),
                    node.magazinePoseRoot(), node.magazinePoseTime()));
        }
        GunAnimationCache.Clip resolvedBaseClip = safe.base().resolvedClip() != null
                ? safe.base().resolvedClip() : animationSet.clip(safe.base().clipName());
        AnimationPose result = new AnimationPose(model, resolvedBaseClip, safe.base().timeSeconds(), layers,
                definition == null ? null : definition.cantedAim(), partialTick);
        result.publishedGraph = safe;
        result.publishedAnimations = animationSet;
        result.publishedDefinition = definition;
        return result;
    }

    public float layerTime(int index) {
        PoseLayer layer = layers.get(index / 2);
        return (index & 1) == 0 ? layer.timeSeconds : layer.pairedTimeSeconds;
    }
    public float layerWeight(int index) {
        PoseLayer layer = layers.get(index / 2);
        return (index & 1) == 0 ? layer.weight : layer.pairedWeight;
    }

    public boolean animated() {
        return clip != null || !layers.isEmpty();
    }

    public boolean animatesBone(String boneName) {
        requireCpuEvaluation();
        if (boneName == null || boneName.isBlank()) return false;
        if (sourcePose != null) return !boneName.equals(attachmentRoot) && sourcePose.animatesBone(boneName + sourceSuffix);
        if (clip != null && clip.bones().containsKey(boneName)) return true;
        for (PoseLayer layer : layers) {
            if (layer.affects(boneName)) return true;
        }
        return false;
    }

    public Matrix4f global(String nodeName) {
        return global(nodeName, BoneVisibility.NONE);
    }

    public Matrix4f global(String nodeName, BoneVisibility visibility) {
        requireCpuEvaluation();
        if (!animated()) return bindGlobal(nodeName);
        Matrix4f cached = visibility == BoneVisibility.NONE ? animatedGlobals.get(nodeName) : null;
        if (cached != null) return cached;
        GltfModelCache.NodeInfo info = model.nodeInfo(nodeName);
        if (info == null) return new Matrix4f();
        Matrix4f local = visibility == BoneVisibility.NONE ? cachedLocal(info, nodeName) : local(info, nodeName, visibility);
        Matrix4f global = info.parent() == null || info.parent().isBlank()
                ? new Matrix4f(local)
                : new Matrix4f(global(info.parent(), visibility)).mul(local);
        if (visibility == BoneVisibility.NONE) {
            animatedGlobals.put(nodeName, global);
        }
        return global;
    }

    public Matrix4f bindGlobal(String nodeName) {
        requireCpuEvaluation();
        GltfModelCache.NodeInfo info = model.nodeInfo(nodeName);
        return info == null ? new Matrix4f() : new Matrix4f(info.globalTransform());
    }

    public Matrix4f local(GltfModelCache.NodeInfo info, String nodeName) {
        return local(info, nodeName, BoneVisibility.NONE);
    }

    public Matrix4f local(GltfModelCache.NodeInfo info, String nodeName, BoneVisibility visibility) {
        requireCpuEvaluation();
        Matrix4f result = new Matrix4f(cachedLocal(info, nodeName));
        return visibility.hidden(nodeName) ? scaleLocalToZero(result) : result;
    }
    public boolean baseLoop() { return baseLoop; }

    private void requireCpuEvaluation() {
        if (nativeEvaluationRequired) throw new IllegalStateException(
                "Protected pose requires native evaluation; Java bone queries and bind fallback are unavailable");
    }

    private Matrix4f cachedLocal(GltfModelCache.NodeInfo info, String nodeName) {
        LocalSample sample = sampledLocals.get(nodeName);
        if (sample == null) {
            sample = new LocalSample(hasStaticLocal(nodeName));
            sampledLocals.put(nodeName, sample);
        }
        if (sample.matrix == null || !sample.constant && sample.revision != revision) {
            sample.matrix = sourcePose == null ? sampleLocal(info, nodeName, BoneVisibility.NONE) : attachmentLocal(info, nodeName);
            sample.revision = revision;
        }
        return sample.matrix;
    }

    private boolean hasStaticLocal(String nodeName) {
        if (sourcePose != null) return nodeName.equals(attachmentRoot);
        for (PoseLayer layer : layers) {
            if (layer.boneMask(nodeName) != 0) return false;
        }
        var base = clip == null ? null : clip.bones().get(nodeName);
        return base == null || channelSamples.computeIfAbsent(base, ChannelSample::new).singleKey;
    }

    private static final class LocalSample {
        final boolean constant;
        long revision;
        Matrix4f matrix;

        LocalSample(boolean constant) {
            this.constant = constant;
        }
    }

    private Matrix4f attachmentLocal(GltfModelCache.NodeInfo target, String name) {
        if (name.equals(attachmentRoot)) return target.localTransform(); // The graph already follows the mount.
        LocalBinding binding = localBindings.computeIfAbsent(name, key -> bindAttachmentJoint(target, key));
        if (binding == null) return target.localTransform();
        Matrix4f animated = new Matrix4f(sourcePose.cachedLocal(binding.source, binding.name));
        return convertTranslation(animated, binding.units).mul(binding.bindOffset);
    }

    private LocalBinding bindAttachmentJoint(GltfModelCache.NodeInfo target, String name) {
        String sourceName = name + sourceSuffix;
        var source = sourcePose.model.nodeInfo(sourceName);
        if (source == null || source.parent() == null || target.parent() == null) return null;
        var sourceParent = sourcePose.model.nodeInfo(source.parent());
        var targetParent = model.nodeInfo(target.parent());
        if (sourceParent == null || targetParent == null) return null;
        float units = sourceParent.globalTransform().getScale(new Vector3f()).x
                / targetParent.globalTransform().getScale(new Vector3f()).x;
        Matrix4f rest = convertTranslation(new Matrix4f(source.localTransform()), units);
        if (!Float.isFinite(units) || Math.abs(rest.determinant()) < 1.0E-8F) return null;
        return new LocalBinding(source, sourceName, units, rest.invert().mul(target.localTransform()));
    }

    private static Matrix4f convertTranslation(Matrix4f matrix, float units) {
        return matrix.setTranslation(matrix.m30() * units, matrix.m31() * units, matrix.m32() * units);
    }

    private Matrix4f sampleLocal(GltfModelCache.NodeInfo info, String nodeName, BoneVisibility visibility) {
        if (layers.isEmpty()) {
            return singleClipLocal(info, nodeName, visibility);
        }
        LocalPose mixed = sampleLocalPose(clip, timeSeconds, info, nodeName, baseLoop);
        LocalPose baseReference = mixed;
        LocalPose bindReference = sampleLocalPose(null, 0.0F, info, nodeName);
        float authoredActionWeight = 0.0F;
        for (PoseLayer layer : layers) {
            if (!layer.affects(nodeName)
                    || ("ammo_state".equals(layer.graphLayer) && chamberOwnership.computeIfAbsent(nodeName,
                            name -> AmmoPoseLayerOwnership.actionOwnsChamberRound(model, "ammo_state", name)))) continue;
            boolean loopOverride = layer.channel == null || layer.channel.loop();
            float sampleTime = layer.timeSeconds();
            if ("ammo_state".equals(layer.graphLayer) && !layer.magazinePoseRoot.isBlank()) {
                String current = nodeName;
                for (int guard = 0; guard < 256 && current != null; guard++) {
                    if (layer.magazinePoseRoot.equals(current)) {
                        sampleTime = layer.magazinePoseTime;
                        break;
                    }
                    var parentInfo = model.nodeInfo(current);
                    current = parentInfo == null ? null : parentInfo.parent();
                }
            }
            LocalPose overlay = sampleLocalPose(layer.clip(), sampleTime, info, nodeName, loopOverride);
            if (layer.pairedClip != null && layer.pairedWeight > 0.0F) {
                LocalPose paired = sampleLocalPose(layer.pairedClip, layer.pairedTimeSeconds,
                        info, nodeName, loopOverride);
                overlay = overlay.blend(paired, Math.clamp(layer.pairedWeight, 0.0F, 1.0F));
            }
            if ("action".equals(layer.graphLayer) && layer.clip != null
                    && !layer.preserveAmmo
                    && layer.clip.bones().containsKey(nodeName)) {
                authoredActionWeight = Math.max(authoredActionWeight, layer.weight());
            }
            if ("clip_start_additive".equals(layer.blend)) {
                var references = clipStartReferences.computeIfAbsent(layer.clip, ignored -> new HashMap<>());
                LocalPose reference = references.computeIfAbsent(nodeName,
                        ignored -> sampleLocalPose(layer.clip, 0.0F, info, nodeName, false));
                float weight = layer.weight() * ("ammo_state".equals(layer.graphLayer)
                        ? 1.0F - Math.clamp(authoredActionWeight, 0.0F, 1.0F) : 1.0F);
                mixed = mixed.additiveFrom(reference, overlay, weight);
            } else if (layer.bindAdditive()) {
                mixed = mixed.additiveFrom(bindReference, overlay, layer.weight());
            } else if (layer.deltaAdditive()) {
                mixed = mixed.deltaAdditiveFrom(overlay, layer.weight());
            } else if (layer.additive()) {
                mixed = mixed.additiveFrom(baseReference, overlay, layer.weight());
            } else {
                mixed = mixed.blend(overlay, layer.weight());
            }
        }
        if (visibility.hidden(nodeName)) {
            mixed = mixed.hidden();
        }
        return mixed.matrix();
    }

    private Matrix4f singleClipLocal(GltfModelCache.NodeInfo info, String nodeName, BoneVisibility visibility) {
        if (clip == null || !clip.bones().containsKey(nodeName)) {
            Matrix4f local = new Matrix4f(info.localTransform());
            return visibility.hidden(nodeName) ? scaleLocalToZero(local) : local;
        }
        LocalPose local = sampleLocalPose(clip, timeSeconds, info, nodeName, baseLoop);
        return visibility.hidden(nodeName) ? local.hidden().matrix() : local.matrix();
    }

    private LocalPose sampleLocalPose(GunAnimationCache.Clip clip, float timeSeconds,
                                             GltfModelCache.NodeInfo info, String nodeName) {
        return sampleLocalPose(clip, timeSeconds, info, nodeName, clip != null && clip.loop());
    }

    private LocalPose sampleLocalPose(GunAnimationCache.Clip clip, float timeSeconds,
                                             GltfModelCache.NodeInfo info, String nodeName,
                                             boolean loopOverride) {
        LocalPose bind = bindSamples.computeIfAbsent(info, node -> new LocalPose(
                node.localTransform().getTranslation(new Vector3f()),
                node.localTransform().getUnnormalizedRotation(new Quaternionf()).normalize(),
                node.localTransform().getScale(new Vector3f())));
        var channel = clip == null ? null : clip.bones().get(nodeName);
        if (channel == null) return bind;
        ChannelSample sample = channelSamples.computeIfAbsent(channel, ChannelSample::new);
        return sample.at(channel, clip.sampleTime(timeSeconds, loopOverride), bind);
    }

    public static AnimationPose resolve(ItemStackLike stack, GltfModelCache.BakedGltfModel model,
        GunDefinition definition,
        ItemDisplayContext context) {
        return resolve(stack, model, definition, context, GunAnimationSetCache.resolve(model, definition));
    }

    public static AnimationPose resolve(ItemStackLike stack, GltfModelCache.BakedGltfModel model,
        GunDefinition definition, ItemDisplayContext context,
        GunAnimationCache.AnimationSet animationSet) {
        if (context == ItemDisplayContext.FIXED) {
            return bindPose(model);
        }
        GunAnimationStateMachine.Sample sample = GunAnimationStateMachine.sample(stack.itemStack(), context);
        if (!isFirstPerson(context)) {
            GunAnimationCache.Clip clip = animationSet.clip(definition.animationClip(sample.clipName()));
            return new AnimationPose(model, clip, sample.timeSeconds());
        }
        GunDefinition.AnimationChannel channel = definition.animationController().channel(sample.clipName());
        if (channel != null && !channel.matches(GunStateViewer.view(stack.itemStack(), definition).asMap())) {
            channel = null;
        }
        if (channel == null || "idle".equals(sample.clipName())) {
            GunAnimationCache.Clip clip = animationSet.clip(definition.animationClip(sample.clipName()));
            return new AnimationPose(model, clip, sample.timeSeconds());
        }
        String baseState = "idle";
        GunAnimationCache.Clip baseClip = animationSet.clip(definition.animationClip(baseState));
        GunAnimationCache.Clip actionClip = animationSet.clip(definition.animationClip(channel.clip()));
        List<PoseLayer> layers = new ArrayList<>();
        if (actionClip != null) {
            layers.add(new PoseLayer(channel.layer(), actionClip, sample.timeSeconds(),
                    channelWeight(channel, actionClip, sample.timeSeconds()),
                    channel, null, "override", 0, null, 0.0F, 0.0F,
                    AmmoPoseLayerOwnership.preservesAmmoDuringAction(null, channel), "", 0.0F));
        }
        return new AnimationPose(model, baseClip, GunAnimationStateMachine.worldSeconds(), layers,
                definition == null ? null : definition.cantedAim(), 0.0F);
    }

    private static boolean isFirstPerson(ItemDisplayContext context) {
        return context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
    }

    private static float channelWeight(GunDefinition.AnimationChannel channel,
                                       GunAnimationCache.Clip clip, float timeSeconds) {
        float weight = 1.0F;
        if (channel.fadeIn() > 0.0F) {
            weight = Math.min(weight, timeSeconds / channel.fadeIn());
        }
        if (!channel.loop() && channel.fadeOut() > 0.0F && clip.length() > 0.0F) {
            float remaining = clip.length() - timeSeconds;
            if (remaining < channel.fadeOut()) {
                weight = Math.min(weight, Math.max(0.0F, remaining / channel.fadeOut()));
            }
        }
        return Math.max(0.0F, Math.min(1.0F, weight));
    }

    public static Quaternionf rotationQuaternion(float[] rotation) {
        if (rotation.length >= 4) {
            return new Quaternionf(rotation[0], rotation[1], rotation[2], rotation[3]).normalize();
        }
        return new Quaternionf().rotationXYZ(
                (float) Math.toRadians(rotation[0]),
                (float) Math.toRadians(rotation[1]),
                (float) Math.toRadians(rotation[2]));
    }

    private static Matrix4f scaleLocalToZero(Matrix4f local) {
        Vector3f position = local.getTranslation(new Vector3f());
        Quaternionf rotation = local.getUnnormalizedRotation(new Quaternionf());
        return new Matrix4f().translation(position).rotate(rotation).scale(0.0F);
    }

    public interface BoneVisibility {
        BoneVisibility NONE = boneName -> false;

        boolean hidden(String boneName);
    }

    @FunctionalInterface
    public interface ItemStackLike {
        net.minecraft.world.item.ItemStack itemStack();
    }

    private static final class PoseLayer {
        private final String graphLayer;
        private final boolean preserveAmmo;
        private final String magazinePoseRoot;
        private final float magazinePoseTime;
        private final GunAnimationCache.Clip clip;
        private float timeSeconds;
        private float weight;
        private final GunDefinition.AnimationChannel channel;
        private final GunDefinition.PoseGraphLayer graphSettings;
        private final String blend;
        private final int sourceIndex;
        private final GunAnimationCache.Clip pairedClip;
        private float pairedTimeSeconds;
        private float pairedWeight;
        private PoseLayer(String graphLayer, GunAnimationCache.Clip clip, float timeSeconds, float weight,
                GunDefinition.AnimationChannel channel, GunDefinition.PoseGraphLayer graphSettings,
                String blend, int sourceIndex, GunAnimationCache.Clip pairedClip,
                float pairedTimeSeconds, float pairedWeight, boolean preserveAmmo,
                String magazinePoseRoot, float magazinePoseTime) {
            this.graphLayer = graphLayer;
            this.magazinePoseRoot = magazinePoseRoot;
            this.magazinePoseTime = magazinePoseTime;
            this.preserveAmmo = preserveAmmo;
            this.clip = clip; this.timeSeconds = timeSeconds; this.weight = weight; this.channel = channel;
            this.graphSettings = graphSettings; this.blend = blend; this.sourceIndex = sourceIndex;
            this.pairedClip = pairedClip;
            this.pairedTimeSeconds = pairedTimeSeconds; this.pairedWeight = pairedWeight;
        }
        private GunAnimationCache.Clip clip() { return clip; }
        private float timeSeconds() { return timeSeconds; }
        private float weight() { return weight; }
        private final Map<String, Integer> boneMasks = new HashMap<>();
        private boolean affects(String boneName) {
            if (!(weight > 0.0F)) return false;
            Integer mask = boneMasks.get(boneName);
            if (mask == null) {
                mask = boneMask(boneName);
                boneMasks.put(boneName, mask);
            }
            return (mask & 1) != 0 || (pairedWeight > 0.0F && (mask & 2) != 0);
        }
        private int boneMask(String boneName) {
            if ((channel != null && !channel.affects(boneName))
                    || (graphSettings != null && !graphSettings.affects(boneName))) return 0;
            int mask = clip != null && clip.bones().containsKey(boneName) ? 1 : 0;
            if (pairedClip != null && pairedClip.bones().containsKey(boneName)) mask |= 2;
            return mask;
        }

        private boolean additive() {
            return "additive".equalsIgnoreCase(blend);
        }
        private boolean bindAdditive() {
            return "bind_additive".equalsIgnoreCase(blend);
        }
        private boolean deltaAdditive() {
            return "delta_additive".equalsIgnoreCase(blend);
        }
    }

    private static final class ChannelSample {
        private final GunAnimationCache.MutableBoneTransform transform = new GunAnimationCache.MutableBoneTransform();
        private final boolean singleKey;
        private LocalPose lastBind;
        private LocalPose pose;
        private float time;

        ChannelSample(GunAnimationCache.BoneAnimation channel) {
            singleKey = (!channel.positionAnimated() || channel.position().singleKey())
                    && (!channel.rotationAnimated() || channel.rotation().singleKey())
                    && (!channel.scaleAnimated() || channel.scale().singleKey());
        }

        LocalPose at(GunAnimationCache.BoneAnimation channel, float nextTime, LocalPose bind) {
            boolean changed = pose == null || !singleKey && Float.compare(time, nextTime) != 0;
            if (changed) {
                channel.sampleInto(nextTime, transform);
                time = nextTime;
            }
            if (changed || lastBind != bind) {
                // Partial tracks inherit this model's bind pose. Published samples must survive resampling.
                pose = new LocalPose(
                        transform.positionAnimated ? new Vector3f(transform.position) : bind.position,
                        transform.rotationAnimated ? rotationQuaternion(transform.rotation) : bind.rotation,
                        transform.scaleAnimated ? new Vector3f(transform.scale) : bind.scale);
                lastBind = bind;
            }
            return pose;
        }
    }

    private record LocalPose(Vector3f position, Quaternionf rotation, Vector3f scale) {
        private LocalPose blend(LocalPose overlay, float weight) {
            if (weight <= 0.0F) return this;
            if (weight >= 1.0F) return overlay;
            return new LocalPose(
                    new Vector3f(position).lerp(overlay.position, weight),
                    new Quaternionf(rotation).slerp(overlay.rotation, weight),
                    new Vector3f(scale).lerp(overlay.scale, weight));
        }

        private LocalPose additiveFrom(LocalPose base, LocalPose overlay, float weight) {
            if (weight <= 0.0F) return this;
            Vector3f addedPosition = new Vector3f(
                    additiveComponent(position.x, base.position.x, overlay.position.x, weight),
                    additiveComponent(position.y, base.position.y, overlay.position.y, weight),
                    additiveComponent(position.z, base.position.z, overlay.position.z, weight));
            Quaternionf delta = new Quaternionf(base.rotation).invert().mul(overlay.rotation).normalize();
            if (weight < 1.0F) delta = new Quaternionf().slerp(delta, weight).normalize();
            Quaternionf addedRotation = new Quaternionf(rotation).mul(delta).normalize();
            Vector3f addedScale = new Vector3f(
                    scale.x * lerp(1.0F, safeRatio(overlay.scale.x, base.scale.x), weight),
                    scale.y * lerp(1.0F, safeRatio(overlay.scale.y, base.scale.y), weight),
                    scale.z * lerp(1.0F, safeRatio(overlay.scale.z, base.scale.z), weight));
            return new LocalPose(addedPosition, addedRotation, addedScale);
        }

        private LocalPose deltaAdditiveFrom(LocalPose delta, float weight) {
            if (weight <= 0.0F) return this;
            Vector3f addedPosition = new Vector3f(position).fma(weight, delta.position);
            Quaternionf deltaRotation = weight >= 1.0F
                    ? new Quaternionf(delta.rotation)
                    : new Quaternionf().slerp(delta.rotation, weight);
            return new LocalPose(addedPosition,
                    new Quaternionf(rotation).mul(deltaRotation.normalize()).normalize(),
                    new Vector3f(scale));
        }

        private static float additiveComponent(float current, float base, float overlay, float weight) {
            return current + (overlay - base) * weight;
        }

        private static float safeRatio(float value, float base) {
            return Math.abs(base) <= 1.0E-6F ? 1.0F : value / base;
        }

        private static float lerp(float a, float b, float amount) {
            return a + (b - a) * amount;
        }

        private LocalPose hidden() {
            return new LocalPose(position, rotation, new Vector3f(0.0F, 0.0F, 0.0F));
        }

        private Matrix4f matrix() {
            return new Matrix4f().translation(position).rotate(rotation).scale(scale);
        }
    }
}
