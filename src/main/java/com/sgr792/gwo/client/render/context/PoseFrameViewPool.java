package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.render.context.PoseUpdate;
import com.sgr792.gwo.client.runtime.RuntimeAnimationSnapshot;
import com.sgr792.gwo.client.runtime.RuntimeBaseSample;
import com.sgr792.gwo.content.GunDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Render-thread-confined pool for generation-private dynamic pose views. */
public final class PoseFrameViewPool {
    private final List<PoseFrameView> views = new ArrayList<>();
    private Thread ownerThread;

    public PoseFrameView.Lease acquire(FirstPersonPoseFrame owner, PoseUpdate update) {
        return acquire(owner, update, null, owner.baseSample(), owner.animationSnapshot());
    }

    public PoseFrameView.Lease acquire(FirstPersonPoseFrame owner, PoseUpdate update,
                                       GunDefinition definition, RuntimeBaseSample base,
                                       RuntimeAnimationSnapshot snapshot) {
        if (owner == null) throw new IllegalArgumentException("owner");
        if (update == null) throw new IllegalArgumentException("update");
        assertOwnerThread();

        PoseFrameView slot = selectSlot(owner);
        if (slot.reusableFor(owner)) {
            slot.update(update, definition, base, snapshot);
        } else {
            initialize(slot,owner,update,definition,base,snapshot);
        }
        return slot.lease();
    }

    public PoseFrameView.Lease acquireDynamic(FirstPersonPoseFrame owner, GunDefinition definition,
            RuntimeBaseSample base, RuntimeAnimationSnapshot snapshot, float aim, float recoil,
            float actionProgress, Map<String, String> variables) {
        if (owner == null || snapshot == null) throw new IllegalArgumentException("owner/snapshot");
        assertOwnerThread();
        PoseFrameView slot = selectSlot(owner);
        PoseUpdate update = slot.captureUpdate(snapshot, base, aim, recoil, actionProgress, variables);
        if (slot.reusableFor(owner)) slot.update(update, definition, base, snapshot);
        else initialize(slot, owner, update, definition, base, snapshot);
        return slot.lease();
    }

    public PoseFrameView.Lease acquireDynamic(FirstPersonPoseFrame owner, GunDefinition definition,
            RuntimeBaseSample base, RuntimeAnimationSnapshot snapshot,
            com.sgr792.gwo.client.runtime.PoseStructureCoordinator coordinator, float aim, float recoil,
            float actionProgress, Map<String,String> variables) {
        if(owner==null||snapshot==null||coordinator==null) throw new IllegalArgumentException("owner/snapshot/coordinator");
        assertOwnerThread();
        PoseFrameView slot = selectSlot(owner);
        boolean reusable = slot.reusableFor(owner);
        boolean sameSnapshot = reusable && slot.beginBoundSample(snapshot);
        PoseUpdate update = slot.captureUpdate(coordinator, base, aim, recoil, actionProgress, variables);
        if (!reusable) initialize(slot, owner, update, definition, base, snapshot);
        else if (!sameSnapshot || update.sampleChanged()) slot.update(update, definition, base, snapshot);
        slot.finishBoundSample(snapshot);
        return slot.lease();
    }

    private PoseFrameView selectSlot(FirstPersonPoseFrame owner) {
        PoseFrameView available = null;
        for (int i = 0; i < views.size(); i++) {
            PoseFrameView view = views.get(i);
            if (!view.available()) continue;
            if (view.reusableFor(owner)) return view;
            if (available == null) available = view;
        }
        if (available != null) return available;
        PoseFrameView created = new PoseFrameView(this); views.add(created); return created;
    }

    private void initialize(PoseFrameView slot, FirstPersonPoseFrame owner, PoseUpdate update,
            GunDefinition definition, RuntimeBaseSample base, RuntimeAnimationSnapshot snapshot) {
        AnimationPose pose = owner.poseTemplate().fork(); pose.update(update);
        // This slot has no leases: release its old receiver and attachment group before allocating another.
        slot.releaseForReuse();
        JmeBonePoseSampler sampler = owner.model() == null ? null : definition == null
                ? JmeBonePoseSampler.createIsolated(owner.model(), pose)
                : JmeBonePoseSampler.createPersistentRuntime(owner.model(), definition, owner.animationSet(), base, snapshot);
        try {
            if (sampler != null && sampler.persistentRuntimeBacked()) sampler.updatePersistent(update);
            BoneIndexTable boneIndex = owner.renderObject() == null ? BoneIndexTable.EMPTY : owner.renderObject().modularModel().boneIndex();
            GunRenderStatusCache status = GunRenderStatusCache.fromSampler(boneIndex, sampler);
            slot.initialize(owner, pose, sampler, status, update);
        }catch(RuntimeException|Error failure){if(sampler!=null)try{sampler.close();}catch(RuntimeException cleanup){failure.addSuppressed(cleanup);}throw failure;}
    }
    public void clear() {
        assertOwnerThread();var retired=List.copyOf(views);views.clear();
        RuntimeException failure=null;
        for(var view:retired)try{view.retire();}catch(RuntimeException caught){if(failure==null)failure=caught;else failure.addSuppressed(caught);}
        if(failure!=null)throw failure;
    }

    public void endFrame() {
        assertOwnerThread();
        for (var view : views) view.endFrame();
    }

    void assertOwnerThread() {
        Thread current = Thread.currentThread();
        if (ownerThread != null && ownerThread != current) {
            throw new IllegalStateException("Pose frame views must remain render-thread confined");
        }
        if (ownerThread == null) ownerThread = current;
    }
}
