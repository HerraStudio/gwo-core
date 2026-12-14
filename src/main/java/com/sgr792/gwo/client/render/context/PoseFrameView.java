package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.animation.AnimationPose;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import com.sgr792.gwo.client.runtime.RuntimeAnimationSnapshot;

/** Dynamic data published for exactly one first-person pose generation. */
public final class PoseFrameView {
    private final PoseFrameViewPool pool;
    private FirstPersonPoseFrame owner;
    private AnimationPose pose;
    private JmeBonePoseSampler poseSampler;
    private GunRenderStatusCache statusCache;
    private PoseUpdate update;
    private RuntimeAnimationSnapshot sampledSnapshot;

    boolean beginBoundSample(RuntimeAnimationSnapshot snapshot) {
        // Revalidate every dynamic value. A finite action can advance within one render frame.
        boolean same = sampledSnapshot == snapshot && (poseSampler == null || poseSampler.persistentRuntimeBacked());
        sampledSnapshot = null;
        return same;
    }

    void finishBoundSample(RuntimeAnimationSnapshot snapshot) { sampledSnapshot = snapshot; }
    private int leaseCount;
    private boolean retired;
    private int idleFrames;

    PoseFrameView(PoseFrameViewPool pool) {
        this.pool = pool;
    }

    void initialize(FirstPersonPoseFrame owner, AnimationPose pose, JmeBonePoseSampler poseSampler,
                    GunRenderStatusCache statusCache, PoseUpdate update) {
        if (leaseCount != 0) throw new IllegalStateException("Cannot overwrite a leased pose frame view");
        if(retired)throw new IllegalStateException("Cannot initialize a retired pose view");
        if(this.poseSampler!=null&&this.poseSampler!=poseSampler)this.poseSampler.close();
        this.owner = owner;
        this.pose = pose;
        this.poseSampler = poseSampler;
        this.statusCache = statusCache;
        sampledSnapshot = null;
        this.update = update;
    }

    void update(PoseUpdate update, com.sgr792.gwo.content.GunDefinition definition,
                com.sgr792.gwo.client.runtime.RuntimeBaseSample base,
                com.sgr792.gwo.client.runtime.RuntimeAnimationSnapshot snapshot) {
        if (leaseCount != 0) throw new IllegalStateException("Cannot update a leased pose frame view");
        sampledSnapshot = null;
        pose.update(update);
        if (poseSampler != null) {
            if (poseSampler.persistentRuntimeBacked()) poseSampler.updatePersistent(update);
            else poseSampler.updateIsolated(pose, definition, owner.animationSet(), base, snapshot);
            statusCache.refreshFrom(poseSampler);
        }
        sampledSnapshot = null;
        this.update = update;
    }

    PoseUpdate captureUpdate(com.sgr792.gwo.client.runtime.RuntimeAnimationSnapshot snapshot,
            com.sgr792.gwo.client.runtime.RuntimeBaseSample base, float aim, float recoil,
            float actionProgress, java.util.Map<String, String> variables) {
        if (leaseCount != 0) throw new IllegalStateException("Cannot update a leased pose frame view");
        sampledSnapshot = null;
        update = PoseUpdate.captureForSlot(update, snapshot, base, aim, recoil, actionProgress, variables);
        return update;
    }

    PoseUpdate captureUpdate(com.sgr792.gwo.client.runtime.PoseStructureCoordinator coordinator,
            com.sgr792.gwo.client.runtime.RuntimeBaseSample base, float aim, float recoil,
            float actionProgress, java.util.Map<String,String> variables) {
        if (leaseCount != 0) throw new IllegalStateException("Cannot update a leased pose frame view");
        update=PoseUpdate.refreshBound(update,coordinator.layerCount(),base,aim,recoil,actionProgress,variables);
        update = coordinator.refreshInto(update, base, aim, recoil, actionProgress, variables,update.layerWriter());
        return update;
    }

    boolean reusableFor(FirstPersonPoseFrame owner) { return this.owner == owner; }

    Lease lease() {
        if(retired&&leaseCount==0)throw new IllegalStateException("Pose view retired");
        idleFrames = 0;
        leaseCount++;
        return new Lease(this);
    }

    private void release() {
        pool.assertOwnerThread();
        if (leaseCount <= 0) throw new IllegalStateException("Pose frame view lease underflow");
        leaseCount--;
        if(retired&&leaseCount==0)dispose();
    }
    void releaseForReuse() {
        if (leaseCount != 0 || retired) throw new IllegalStateException("Cannot replace an active or retired pose view");
        dispose();
    }
    void retire(){retired=true;if(leaseCount==0)dispose();}
    private void dispose(){sampledSnapshot = null; if(poseSampler!=null)poseSampler.close();poseSampler=null;owner=null;pose=null;statusCache=null;update=null;}

    boolean available() { return leaseCount == 0; }

    void endFrame() {
        sampledSnapshot = null;
        if (available() && ++idleFrames > 2) dispose();
    }

    public static final class Lease implements AutoCloseable {
        private PoseFrameView view;

        private Lease(PoseFrameView view) { this.view = view; }

        public Lease retain() {
            PoseFrameView current = requireOpen();
            current.pool.assertOwnerThread();
            return current.lease();
        }

        public PoseFrameView view() { return requireOpen(); }
        public FirstPersonPoseFrame owner() { return requireOpen().owner; }
        public AnimationPose pose() { return requireOpen().pose; }
        public JmeBonePoseSampler poseSampler() { return requireOpen().poseSampler; }
        public GunRenderStatusCache statusCache() { return requireOpen().statusCache; }
        public PoseUpdate update() { return requireOpen().update; }

        private PoseFrameView requireOpen() {
            if (view == null) throw new IllegalStateException("Pose frame view lease is closed");
            return view;
        }

        @Override public void close() {
            PoseFrameView current = view;
            if (current == null) return;
            current.pool.assertOwnerThread();
            view = null;
            current.release();
        }
    }
}
