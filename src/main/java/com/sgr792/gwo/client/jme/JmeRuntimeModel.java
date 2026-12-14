package com.sgr792.gwo.client.jme;

import com.jme3.anim.Armature;
import com.jme3.anim.Joint;
import com.jme3.anim.SkinningControl;
import com.jme3.scene.Spatial;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;

public final class JmeRuntimeModel {
    private final Spatial spatial;
    private final SkinningControl skinningControl;
    private final Armature armature;
    private final List<Bone> bones;
    private final Map<String, Bone> bonesByName;
    private final Map<Integer, Bone> bonesById;

    public JmeRuntimeModel(Spatial spatial, SkinningControl skinningControl, List<Bone> bones) {
        this.spatial = spatial;
        this.skinningControl = skinningControl;
        this.armature = skinningControl.getArmature();
        this.bones = List.copyOf(bones);
        Map<String, Bone> byName = new HashMap<>();
        Map<Integer, Bone> byId = new HashMap<>();
        for (Bone bone : bones) {
            byName.put(bone.name(), bone);
            byId.put(bone.id(), bone);
        }
        this.bonesByName = Map.copyOf(byName);
        this.bonesById = Map.copyOf(byId);
    }

    public Spatial spatial() {
        return spatial;
    }

    public SkinningControl skinningControl() {
        return skinningControl;
    }

    public Armature armature() {
        return armature;
    }

    public List<Bone> bones() {
        return bones;
    }

    public Bone bone(String name) {
        return bonesByName.get(name);
    }

    public Bone bone(int id) {
        return bonesById.get(id);
    }

    public Joint joint(String name) {
        Bone bone = bone(name);
        return bone == null ? null : joint(bone.id());
    }

    public Joint joint(int id) {
        List<Joint> joints = armature.getJointList();
        return id < 0 || id >= joints.size() ? null : joints.get(id);
    }

    public Matrix4f bindLocal(String name) {
        Bone bone = bone(name);
        return bone == null ? null : new Matrix4f(bone.bindLocal());
    }

    public Matrix4f bindGlobal(String name) {
        Bone bone = bone(name);
        return bone == null ? null : new Matrix4f(bone.bindGlobal());
    }

    public record Bone(int id, String name, String parentName, Matrix4f bindLocal, Matrix4f bindGlobal) {
        public Bone {
            bindLocal = new Matrix4f(bindLocal);
            bindGlobal = new Matrix4f(bindGlobal);
        }
    }
}
