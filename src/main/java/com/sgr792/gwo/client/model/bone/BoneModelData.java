package com.sgr792.gwo.client.model.bone;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class BoneModelData {
    private final int id;
    private final String name;
    private final String parentName;
    private final Matrix4f bindLocal;
    private final Matrix4f bindGlobal;
    private final Matrix4f inverseBindGlobal;
    private final Matrix3f inverseBindNormal;
    private final List<BoneVertex> vertices = new ArrayList<>();
    private final Map<String, BoneModelData> children = new LinkedHashMap<>();
    private BoneModelData parent;

    public BoneModelData(int id, String name, String parentName, Matrix4f bindLocal, Matrix4f bindGlobal) {
        this.id = id;
        this.name = name;
        this.parentName = parentName;
        this.bindLocal = new Matrix4f(bindLocal);
        this.bindGlobal = new Matrix4f(bindGlobal);
        this.inverseBindGlobal = new Matrix4f(bindGlobal).invert();
        this.inverseBindNormal = new Matrix3f();
        this.inverseBindGlobal.normal(this.inverseBindNormal);
    }
    private BoneModelData(int id,String name,String parentName) {
        this.id=id;this.name=name;this.parentName=parentName;
        this.bindLocal=null;this.bindGlobal=null;this.inverseBindGlobal=null;this.inverseBindNormal=null;
    }
    public static BoneModelData nativeRouting(int id,String name,String parentName){return new BoneModelData(id,name,parentName);}
    private void requirePublicBind(){if(bindLocal==null)throw new IllegalStateException("Protected bind pose is native-only");}

    public int id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String parentName() {
        return parentName;
    }

    public Matrix4f bindLocal() {
        requirePublicBind();
        return new Matrix4f(bindLocal);
    }

    public Matrix4f bindGlobal() {
        requirePublicBind();
        return new Matrix4f(bindGlobal);
    }

    public Matrix4f inverseBindGlobal() {
        requirePublicBind();
        return new Matrix4f(inverseBindGlobal);
    }

    public Matrix3f inverseBindNormal() {
        requirePublicBind();
        return new Matrix3f(inverseBindNormal);
    }

    public BoneModelData parent() {
        return parent;
    }

    public void addChild(BoneModelData child) {
        children.put(child.name(), child);
        child.parent = this;
    }

    public Map<String, BoneModelData> children() {
        return Map.copyOf(children);
    }

    public List<BoneVertex> vertices() {
        return List.copyOf(vertices);
    }

    public void pushVertex(float x, float y, float z, float u, float v,
                           float normalX, float normalY, float normalZ,
                           int sourceIndex, String meshName) {
        vertices.add(new BoneVertex(x, y, z, u, v, normalX, normalY, normalZ, sourceIndex, meshName));
    }

    public void depthFirst(Visitor visitor) {
        visitor.visit(this);
        for (BoneModelData child : children.values()) {
            child.depthFirst(visitor);
        }
    }

    public interface Visitor {
        void visit(BoneModelData bone);
    }
}
