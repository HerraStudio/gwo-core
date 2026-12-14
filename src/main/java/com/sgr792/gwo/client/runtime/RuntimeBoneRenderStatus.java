package com.sgr792.gwo.client.runtime;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class RuntimeBoneRenderStatus {
    private final String boneName;
    private final Matrix4f global = new Matrix4f();
    private final Matrix4f bindGlobal = new Matrix4f();
    private final Matrix3f normal = new Matrix3f();
    private boolean visible = true;

    public RuntimeBoneRenderStatus(String boneName) {
        this.boneName = boneName;
    }

    public String boneName() {
        return boneName;
    }

    public Matrix4f global() {
        return global;
    }

    public Matrix4f bindGlobal() {
        return bindGlobal;
    }

    public Matrix3f normal() {
        return normal;
    }

    public boolean visible() {
        return visible;
    }

    public void update(Matrix4f global, Matrix4f bindGlobal, boolean visible) {
        this.global.set(global);
        this.bindGlobal.set(bindGlobal);
        this.normal.set(global).normal();
        this.visible = visible;
    }

}
