package com.sgr792.gwo.client.render.context;

import com.sgr792.gwo.client.runtime.RuntimeBoneRenderStatus;
import com.sgr792.gwo.client.jme.JmeBonePoseSampler;
import org.joml.Matrix4f;

public final class GunRenderStatusCache {
    private final BoneIndexTable boneIndex;
    private final JmeBonePoseSampler nativeSampler;
    private final Matrix4f[] indexedTransforms;
    private final RuntimeBoneRenderStatus[] indexedStatuses;
    private final boolean ownsIndexedStatuses;

    public GunRenderStatusCache(BoneIndexTable boneIndex) {
        this.nativeSampler = null;
        this.boneIndex = boneIndex == null ? BoneIndexTable.EMPTY : boneIndex;
        this.indexedTransforms = this.boneIndex.empty() ? null : new Matrix4f[this.boneIndex.size()];
        this.indexedStatuses = this.boneIndex.empty() ? null : new RuntimeBoneRenderStatus[this.boneIndex.size()];
        this.ownsIndexedStatuses = true;
    }

    private GunRenderStatusCache(BoneIndexTable boneIndex, RuntimeBoneRenderStatus[] indexedStatuses,
                                 boolean ownsIndexedStatuses) {
        this.nativeSampler = null;
        this.boneIndex = boneIndex == null ? BoneIndexTable.EMPTY : boneIndex;
        this.indexedTransforms = null;
        this.indexedStatuses = indexedStatuses;
        this.ownsIndexedStatuses = ownsIndexedStatuses;
    }

    private GunRenderStatusCache(JmeBonePoseSampler sampler) {
        nativeSampler = java.util.Objects.requireNonNull(sampler);
        boneIndex = BoneIndexTable.EMPTY;
        indexedTransforms = null;
        indexedStatuses = null;
        ownsIndexedStatuses = false;
    }

    /** Borrows the frame-owned opaque pose; never materializes protected bone matrices. */
    public static GunRenderStatusCache fromSampler(BoneIndexTable index, JmeBonePoseSampler sampler) {
        if (sampler == null) return new GunRenderStatusCache(index);
        return sampler.nativeBacked() ? new GunRenderStatusCache(sampler)
                : wrap(index, sampler.flattened().statuses());
    }

    /** Purpose-limited replacement for marker consumers, never a CPU bone-status lookup. */
    public Matrix4f marker(String name) {
        return nativeSampler == null ? get(name) : NativeMarkerResolver.resolve(nativePose(), name, true, false);
    }

    public boolean nativeBacked() { return nativeSampler != null; }

    public com.sgr792.gwo.media.RuntimePose nativePose() {
        if (nativeSampler == null) throw new IllegalStateException("Java pose has no native handle");
        return nativeSampler.nativePose();
    }

    public void refreshFrom(JmeBonePoseSampler sampler) {
        if (nativeSampler != null) {
            if (nativeSampler != sampler) throw new IllegalArgumentException("Native frame pose owner changed");
            nativePose(); // Validate lifetime without requesting any bone data.
        } else {
            if (sampler.nativeBacked()) throw new IllegalArgumentException("Frame pose backend changed");
            refresh(sampler.flattened().statuses());
        }
    }

    private void requireJavaStatuses() {
        if (nativeSampler != null) throw new IllegalStateException(
                "Protected frame owns an opaque native pose; CPU bone-status consumer must be migrated");
    }

    public static GunRenderStatusCache wrap(BoneIndexTable boneIndex, RuntimeBoneRenderStatus[] indexedStatuses) {
        BoneIndexTable resolvedIndex = boneIndex == null ? BoneIndexTable.EMPTY : boneIndex;
        if (resolvedIndex.empty() || indexedStatuses == null || indexedStatuses.length == 0) {
            return new GunRenderStatusCache(resolvedIndex);
        }
        if (indexedStatuses.length == resolvedIndex.size()) {
            return new GunRenderStatusCache(resolvedIndex, indexedStatuses, false);
        }
        RuntimeBoneRenderStatus[] resized = new RuntimeBoneRenderStatus[resolvedIndex.size()];
        System.arraycopy(indexedStatuses, 0, resized, 0, Math.min(indexedStatuses.length, resized.length));
        return new GunRenderStatusCache(resolvedIndex, resized, true);
    }

    public void put(String boneName, Matrix4f transform) {
        requireJavaStatuses();
        if (boneName != null && !boneName.isBlank() && transform != null) {
            Matrix4f copy = new Matrix4f(transform);
            int index = boneIndex.indexOf(boneName);
            if (index >= 0 && indexedTransforms != null) {
                indexedTransforms[index] = copy;
            }
        }
    }

    public void put(String boneName, RuntimeBoneRenderStatus status) {
        requireJavaStatuses();
        if (boneName != null && !boneName.isBlank() && status != null) {
            int index = boneIndex.indexOf(boneName);
            if (index >= 0 && indexedStatuses != null) {
                indexedStatuses[index] = status;
            }
        }
    }

    public void put(int index, RuntimeBoneRenderStatus status) {
        requireJavaStatuses();
        if (status == null || indexedStatuses == null || index < 0 || index >= indexedStatuses.length) {
            return;
        }
        indexedStatuses[index] = status;
    }

    public Matrix4f get(String boneName) {
        requireJavaStatuses();
        RuntimeBoneRenderStatus status = status(boneName);
        if (status != null) return JmeBonePoseSampler.correctMarkerMatrix(status.global());
        int index = boneIndex.indexOf(boneName);
        if (index >= 0) {
            Matrix4f indexedTransform = indexedTransforms == null ? null : indexedTransforms[index];
            if (indexedTransform != null) {

                return JmeBonePoseSampler.correctMarkerMatrix(indexedTransform);
            }
            return null;
        }
        return null;
    }

    public RuntimeBoneRenderStatus status(String boneName) {
        requireJavaStatuses();
        int index = boneIndex.indexOf(boneName);
        if (index >= 0) {
            return status(index);
        }

        return null;
    }

    public RuntimeBoneRenderStatus status(int index) {
        requireJavaStatuses();
        if (indexedStatuses == null || index < 0 || index >= indexedStatuses.length) {

            return null;
        }
        RuntimeBoneRenderStatus indexedStatus = indexedStatuses[index];
        if (indexedStatus != null) {

            return indexedStatus;
        }

        return null;
    }

    public boolean contains(String boneName) {
        requireJavaStatuses();
        int index = boneIndex.indexOf(boneName);
        if (index >= 0) {
            return (indexedStatuses != null && indexedStatuses[index] != null)
                    || (indexedTransforms != null && indexedTransforms[index] != null);
        }
        return false;
    }

    public void clear() {
        if (indexedTransforms != null) {
            java.util.Arrays.fill(indexedTransforms, null);
        }
        if (ownsIndexedStatuses && indexedStatuses != null) {
            java.util.Arrays.fill(indexedStatuses, null);
        }
    }
    public void refresh(RuntimeBoneRenderStatus[] statuses) {
        requireJavaStatuses();
        if (indexedStatuses == null || statuses == null) return;
        System.arraycopy(statuses, 0, indexedStatuses, 0, Math.min(statuses.length, indexedStatuses.length));
    }
}
