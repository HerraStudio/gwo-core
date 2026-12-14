package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.client.GltfModelCache;
import java.nio.FloatBuffer;
import java.util.function.Function;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;

/** Model-space palette. Exact matrix comparison makes reuse safe across passes and instances. */
final class WeightedPosePalette {
    private static final Matrix4f IDENTITY = new Matrix4f();
    final GltfModelCache.Skin skin;
    final int[] joints;
    final FloatBuffer data;
    private final Matrix4f[] globals;
    private final Matrix4f transform = new Matrix4f(), normal = new Matrix4f();
    private Object owner;
    private final Matrix4f root = new Matrix4f();
    long generation;

    WeightedPosePalette(GltfModelCache.Skin skin, int[] joints) {
        this.skin = skin;
        this.joints = joints;
        data = BufferUtils.createFloatBuffer(joints.length * 32);
        globals = new Matrix4f[joints.length];
        for (int i = 0; i < joints.length; i++) globals[i] = new Matrix4f();
    }

    boolean update(Object instance, Function<String, Matrix4f> pose) {
        return update(instance, pose, null);
    }

    boolean update(Object instance, Function<String, Matrix4f> pose, Matrix4f bakedRoot) {
        boolean dirty = generation == 0 || owner != instance;
        if (!root.equals(bakedRoot == null ? IDENTITY : bakedRoot)) {
            if (bakedRoot == null) root.identity(); else root.set(bakedRoot);
            dirty = true;
        }
        for (int i = 0; i < joints.length; i++) {
            Matrix4f value = pose.apply(skin.joints().get(joints[i]));
            if (!globals[i].equals(value)) { globals[i].set(value); dirty = true; }
        }
        if (!dirty) return false;
        owner = instance;
        data.clear();
        for (int i = 0; i < joints.length; i++) {
            transform.set(root).mul(globals[i]).mul(skin.inverseBindMatrices().get(joints[i]));
            normal.identity();
            if (Math.abs(transform.determinant()) > 1e-12F) normal.set(transform).invert().transpose();
            transform.get(i * 32, data);
            normal.get(i * 32 + 16, data);
        }
        generation++;
        return true;
    }
}
