package com.sgr792.gwo.client.runtime;

import org.joml.Matrix4f;

public final class FlattenedBonePose {
    public static final FlattenedBonePose EMPTY = new FlattenedBonePose(
            new String[0], new Matrix4f[0], new Matrix4f[0], new RuntimeBoneRenderStatus[0]);

    private final String[] boneNames;
    private final Matrix4f[] globals;
    private final Matrix4f[] bindGlobals;
    private final RuntimeBoneRenderStatus[] statuses;

    FlattenedBonePose(String[] boneNames, Matrix4f[] globals, Matrix4f[] bindGlobals,
                      RuntimeBoneRenderStatus[] statuses) {
        this.boneNames = boneNames == null ? EMPTY.boneNames : boneNames;
        this.globals = globals == null ? EMPTY.globals : globals;
        this.bindGlobals = bindGlobals == null ? EMPTY.bindGlobals : bindGlobals;
        this.statuses = statuses == null ? EMPTY.statuses : statuses;
    }

    public int size() {
        return boneNames.length;
    }

    public String boneName(int index) {
        return index < 0 || index >= boneNames.length ? null : boneNames[index];
    }

    public Matrix4f global(int index) {
        return index < 0 || index >= globals.length ? null : globals[index];
    }

    public Matrix4f bindGlobal(int index) {
        return index < 0 || index >= bindGlobals.length ? null : bindGlobals[index];
    }

    public RuntimeBoneRenderStatus status(int index) {
        return index < 0 || index >= statuses.length ? null : statuses[index];
    }

    public RuntimeBoneRenderStatus[] statuses() {
        return statuses;
    }
}
