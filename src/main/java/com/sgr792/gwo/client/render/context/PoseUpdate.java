package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.runtime.RuntimeAnimationSnapshot;
import com.sgr792.gwo.client.runtime.RuntimeBaseSample;
import com.sgr792.gwo.client.runtime.RuntimePoseGraph;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Slot-owned per-frame numeric pose values with persistent primitive backing. */
public final class PoseUpdate {
    public interface LayerWriter { void write(int index,float time,float weight,float pairedTime,
                                               float pairedWeight,boolean primaryAction); }
    private float baseTime, actionTime, actionWeight, partialTick, aimProgress, recoilProgress, actionProgress;
    private boolean empty;
    private float[] layerTimes, layerWeights, pairedTimes, pairedWeights;
    private int layerCount;
    private Map<String, String> variables;
    private int storageGeneration = 1;
    private boolean sampleChanged;

    boolean sampleChanged() { return sampleChanged; }
    private final LayerWriter writer=this::writeBoundLayer;

    public PoseUpdate(float baseTime, float actionTime, float actionWeight, List<Float> layerTimes,
            List<Float> layerWeights, List<Float> pairedTimes, List<Float> pairedWeights, float partialTick,
            float aimProgress, float recoilProgress, float actionProgress, boolean empty, Map<String, String> variables) {
        this(Math.max(Math.max(size(layerTimes), size(layerWeights)), Math.max(size(pairedTimes), size(pairedWeights))));
        set(baseTime, actionTime, actionWeight, layerTimes, layerWeights, pairedTimes, pairedWeights,
                partialTick, aimProgress, recoilProgress, actionProgress, empty, variables);
    }

    private PoseUpdate(int capacity) {
        layerTimes = new float[capacity]; layerWeights = new float[capacity];
        pairedTimes = new float[capacity]; pairedWeights = new float[capacity];
        variables = Map.of();
    }

    private static PoseUpdate mutable(int layerCapacity) { return new PoseUpdate(Math.max(0, layerCapacity)); }

    private PoseUpdate updateFrom(RuntimeAnimationSnapshot snapshot, RuntimeBaseSample base,
            float aim, float recoil, float progress, Map<String, String> runtimeVariables) {
        RuntimePoseGraph.Graph graph = snapshot == null ? null : snapshot.poseGraph();
        List<RuntimePoseGraph.LayerNode> layers = graph == null ? List.of() : graph.layers();
        ensureCapacity(layers.size()); layerCount = layers.size();
        for (int i = 0; i < layerCount; i++) {
            RuntimePoseGraph.LayerNode layer = layers.get(i);
            layerTimes[i] = layer.timeSeconds(); layerWeights[i] = layer.weight();
            pairedTimes[i] = layer.pairedTimeSeconds(); pairedWeights[i] = layer.pairedWeight();
        }
        RuntimeAnimationSnapshot.ActionLayer action = snapshot == null ? null : snapshot.actionLayer();
        baseTime = base == null ? 0 : base.timeSeconds();
        actionTime = action == null ? 0 : action.timeSeconds(); actionWeight = action == null ? 0 : action.weight();
        partialTick = base == null ? 1 : base.partialTick(); aimProgress = aim; recoilProgress = recoil;
        actionProgress = progress; empty = base != null && base.empty();
        variables = runtimeVariables == null || runtimeVariables.isEmpty() ? Map.of() : Map.copyOf(runtimeVariables);
        return this;
    }

    public static PoseUpdate from(RuntimeAnimationSnapshot snapshot, RuntimeBaseSample base,
            float aim, float recoil, float progress, Map<String, String> variables) {
        int count = snapshot == null || snapshot.poseGraph() == null ? 0 : snapshot.poseGraph().layers().size();
        return mutable(count).updateFrom(snapshot, base, aim, recoil, progress, variables);
    }

    /** Render-slot ownership boundary; reuses only the buffer explicitly supplied by that unleased slot. */
    static PoseUpdate captureForSlot(PoseUpdate slotBuffer, RuntimeAnimationSnapshot snapshot,
            RuntimeBaseSample base, float aim, float recoil, float progress, Map<String, String> variables) {
        int count = snapshot == null || snapshot.poseGraph() == null ? 0 : snapshot.poseGraph().layers().size();
        PoseUpdate target = slotBuffer == null ? mutable(count) : slotBuffer;
        return target.updateFrom(snapshot, base, aim, recoil, progress, variables);
    }

    /** Coordinator hot path: overwrite primitive numeric values without rebuilding graph/layers. */
    static PoseUpdate refreshBound(PoseUpdate buffer, int layers, RuntimeBaseSample base,
            float aim, float recoil, float progress, Map<String, String> variables) {
        PoseUpdate target = buffer == null ? mutable(layers) : buffer;
        float time = base == null ? 0 : base.timeSeconds();
        float partial = base == null ? 1 : base.partialTick();
        boolean empty = base != null && base.empty();
        Map<String, String> next = variables == null || variables.isEmpty() ? Map.of() : Map.copyOf(variables);
        target.sampleChanged = buffer == null || target.layerCount != layers || target.baseTime != time
                || target.partialTick != partial || target.empty != empty || target.aimProgress != aim
                || target.recoilProgress != recoil || target.actionProgress != progress || !target.variables.equals(next);
        target.ensureCapacity(layers); target.layerCount = layers;
        target.baseTime = time;
        target.partialTick = partial;
        target.empty = empty; target.aimProgress = aim;
        target.recoilProgress = recoil; target.actionProgress = progress;
        target.variables = next;
        target.actionTime = 0; target.actionWeight = 0;
        return target;
    }

    private void writeBoundLayer(int index, float time, float weight, float pairedTime, float pairedWeight,
            boolean primaryAction) {
        if (!sampleChanged && (layerTimes[index] != time || layerWeights[index] != weight
                || pairedTimes[index] != pairedTime || pairedWeights[index] != pairedWeight)) sampleChanged = true;
        layerTimes[index] = time; layerWeights[index] = weight;
        pairedTimes[index] = pairedTime; pairedWeights[index] = pairedWeight;
        if (primaryAction) { actionTime = time; actionWeight = weight; }
    }
    LayerWriter layerWriter(){return writer;}

    private void set(float base, float actionTime, float actionWeight, List<Float> times, List<Float> weights,
            List<Float> pairTimes, List<Float> pairWeights, float partial, float aim, float recoil, float progress,
            boolean empty, Map<String, String> variables) {
        layerCount = Math.max(Math.max(size(times), size(weights)), Math.max(size(pairTimes), size(pairWeights)));
        for (int i=0;i<layerCount;i++) { layerTimes[i]=value(times,i); layerWeights[i]=value(weights,i);
            pairedTimes[i]=value(pairTimes,i); pairedWeights[i]=value(pairWeights,i); }
        this.baseTime=base; this.actionTime=actionTime; this.actionWeight=actionWeight; this.partialTick=partial;
        this.aimProgress=aim; this.recoilProgress=recoil; this.actionProgress=progress; this.empty=empty;
        this.variables=variables == null ? Map.of() : Map.copyOf(variables);
    }

    private void ensureCapacity(int capacity) {
        if (capacity <= layerTimes.length) return;
        layerTimes = new float[capacity]; layerWeights = new float[capacity]; pairedTimes = new float[capacity]; pairedWeights = new float[capacity];
        storageGeneration++;
    }
    private static int size(List<?> list) { return list == null ? 0 : list.size(); }
    private static float value(List<Float> list,int i) { return list != null && i<list.size() ? list.get(i) : 0; }
    public float baseTime(){return baseTime;} public float actionTime(){return actionTime;} public float actionWeight(){return actionWeight;}
    /** Diagnostic/snapshot boundary; production render code must use primitive indexed accessors. */
    public List<Float> layerTimes(){return snapshot(layerTimes);} public List<Float> layerWeights(){return snapshot(layerWeights);}
    public List<Float> pairedTimes(){return snapshot(pairedTimes);} public List<Float> pairedWeights(){return snapshot(pairedWeights);}
    public float layerTime(int i){return layerTimes[i];} public float layerWeight(int i){return layerWeights[i];}
    public float pairedTime(int i){return pairedTimes[i];} public float pairedWeight(int i){return pairedWeights[i];}
    public int layerCount(){return layerCount;} public int storageGeneration(){return storageGeneration;}
    public float partialTick(){return partialTick;} public float aimProgress(){return aimProgress;} public float recoilProgress(){return recoilProgress;}
    public float actionProgress(){return actionProgress;} public boolean empty(){return empty;} public Map<String,String> variables(){return variables;}

    private List<Float> snapshot(float[] source) {
        if (layerCount == 0) return List.of();
        List<Float> copy = new ArrayList<>(layerCount);
        for (int i = 0; i < layerCount; i++) copy.add(source[i]);
        return List.copyOf(copy);
    }
}
