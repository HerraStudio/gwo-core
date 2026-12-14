package com.sgr792.gwo.client.model.bone;

import static com.sgr792.gwo.client.GltfModelCache.bufferInt;
import com.jme3.anim.Armature;
import com.jme3.anim.Joint;
import com.jme3.anim.SkinningControl;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.mesh.IndexBuffer;
import com.sgr792.gwo.client.model.MeshNormalResolver;
import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class BoneGltfModelConverter {
    private BoneGltfModelConverter() {}

    public static BoneMeshModel convert(Spatial spatial, SkinningControl control,
                                        Map<Integer, ? extends BindBone> bindBones) {
        return convert(spatial, control, bindBones, geometry -> false);
    }

    public static BoneMeshModel convert(Spatial spatial, SkinningControl control,
                                        Map<Integer, ? extends BindBone> bindBones,
                                        Predicate<Geometry> geometryFilter) {
        if (spatial == null || control == null || bindBones.isEmpty()) return null;
        Armature armature = control.getArmature();
        Map<Integer, BoneModelData> bones = new HashMap<>();
        BoneModelData root = null;
        for (Joint joint : armature.getJointList()) {
            BindBone bind = bindBones.get(joint.getId());
            if (bind == null) continue;
            BoneModelData bone = new BoneModelData(bind.id(), bind.name(), bind.parentName(),
                    bind.bindLocal(), bind.bindGlobal());
            bones.put(bind.id(), bone);
        }
        List<BoneModelData> parentless = new ArrayList<>();
        for (BoneModelData bone : bones.values()) {
            if (bone.parentName() != null && !bone.parentName().isBlank()) {
                BoneModelData parent = bones.values().stream()
                        .filter(candidate -> bone.parentName().equals(candidate.name()))
                        .findFirst()
                        .orElse(null);
                if (parent != null) {
                    parent.addChild(bone);
                    continue;
                }
            }
            parentless.add(bone);
        }
        if (root == null) {
            root = bones.values().stream()
                    .filter(bone -> "root".equals(bone.name()) || "root_bone".equals(bone.name()))
                    .min((a, b) -> Integer.compare(a.id(), b.id()))
                    .orElse(null);
        }
        if (root == null) {
            root = parentless.stream()
                    .min((a, b) -> Integer.compare(a.id(), b.id()))
                    .orElse(null);
        }
        if (root == null) return null;
        int rootId = root.id();
        spatial.depthFirstTraversal(child -> {
            if (child instanceof Geometry geometry && geometry.getMesh() != null) {
                if (geometryFilter != null && geometryFilter.test(geometry)) return;
                loadMesh(geometry, bones, rootId);
            }
        });
        return new BoneMeshModel(root, new ArrayList<>(bones.values()));
    }

    private static void loadMesh(Geometry geometry, Map<Integer, BoneModelData> bones, int fallbackBoneId) {
        Mesh mesh = geometry.getMesh();
        FloatBuffer positions = mesh.getFloatBuffer(VertexBuffer.Type.Position);
        if (positions == null) return;
        FloatBuffer normals = mesh.getFloatBuffer(VertexBuffer.Type.Normal);
        FloatBuffer uvs = mesh.getFloatBuffer(VertexBuffer.Type.TexCoord);
        IndexBuffer indexBuffer = mesh.getIndexBuffer();
        if (indexBuffer == null) return;
        VertexBuffer boneIndexBuffer = mesh.getBuffer(VertexBuffer.Type.BoneIndex);
        FloatBuffer boneWeights = mesh.getFloatBuffer(VertexBuffer.Type.BoneWeight);
        Buffer boneIndexData = boneIndexBuffer == null ? null : boneIndexBuffer.getDataReadOnly();
        int componentsPerVertex = boneIndexBuffer == null ? 0 : boneIndexBuffer.getNumComponents();
        Vector4f tempPos = new Vector4f();
        Vector3f tempNormal = new Vector3f();
        int[] indices = new int[indexBuffer.size()];
        for (int i = 0; i < indices.length; i++) {
            indices[i] = indexBuffer.get(i);
        }
        String meshName = geometryName(geometry);
        for (int i = 0; i + 2 < indices.length; i += 3) {
            int first = indices[i];
            int second = indices[i + 1];
            int third = indices[i + 2];
            Vector3f face = MeshNormalResolver.faceNormal(positions, first, second, third);
            // Rigid rendering submits one draw segment per bone. Keep every source triangle
            // intact inside exactly one segment: assigning each vertex independently can split
            // a triangle across several bones, leaving incomplete triples and visible holes.
            int triangleBoneId = dominantTriangleBone(boneIndexData, boneWeights,
                    componentsPerVertex, first, second, third, fallbackBoneId);
            if (!bones.containsKey(triangleBoneId)) triangleBoneId = fallbackBoneId;
            pushVertex(first, face, positions, normals, uvs, triangleBoneId,
                    bones, tempPos, tempNormal, meshName);
            pushVertex(second, face, positions, normals, uvs, triangleBoneId,
                    bones, tempPos, tempNormal, meshName);
            pushVertex(third, face, positions, normals, uvs, triangleBoneId,
                    bones, tempPos, tempNormal, meshName);
        }
    }

    private static void pushVertex(int vertexIndex, Vector3f faceNormal,
                                   FloatBuffer positions, FloatBuffer normals, FloatBuffer uvs,
                                   int boneId, Map<Integer, BoneModelData> bones,
                                   Vector4f tempPos, Vector3f tempNormal, String meshName) {
        BoneModelData bone = bones.get(boneId);
        if (bone == null) return;
        float x = positions.get(vertexIndex * 3);
        float y = positions.get(vertexIndex * 3 + 1);
        float z = positions.get(vertexIndex * 3 + 2);
        Vector3f resolvedNormal = MeshNormalResolver.importedOrFace(normals, vertexIndex, faceNormal);
        float u = uvs == null ? 0.5F : uvs.get(vertexIndex * 2);
        float v = uvs == null ? 0.5F : uvs.get(vertexIndex * 2 + 1);
        Matrix4f inverseBind = bone.inverseBindGlobal();
        Matrix3f inverseNormal = bone.inverseBindNormal();
        tempPos.set(x, y, z, 1.0F);
        inverseBind.transform(tempPos);
        tempNormal.set(resolvedNormal);
        inverseNormal.transform(tempNormal);
        if (tempNormal.lengthSquared() > 1.0E-12F) tempNormal.normalize();
        bone.pushVertex(tempPos.x, tempPos.y, tempPos.z, u, v,
                tempNormal.x, tempNormal.y, tempNormal.z, vertexIndex, meshName);
    }

    public static String geometryName(Geometry geometry) {
        if (geometry == null) {
            return "";
        }
        List<String> names = new ArrayList<>();
        Spatial current = geometry;
        while (current != null) {
            String name = current.getName();
            if (name != null && !name.isBlank()) {
                names.add(0, name);
            }
            current = current.getParent();
        }
        return String.join("/", names);
    }

    static int dominantTriangleBone(Buffer boneIndexData, FloatBuffer weights, int components,
                                    int first, int second, int third, int fallbackBoneId) {
        if (boneIndexData == null || weights == null || components <= 0) {
            return fallbackBoneId;
        }
        int dominant = fallbackBoneId;
        float dominantWeight = Float.NEGATIVE_INFINITY;
        for (int vertexOrdinal = 0; vertexOrdinal < 3; vertexOrdinal++) {
            int vertex = triangleVertex(first, second, third, vertexOrdinal);
            for (int influence = 0; influence < components; influence++) {
                int offset = vertex * components + influence;
                int candidate = bufferInt(boneIndexData, offset);
                float total = 0.0F;
                for (int sampledOrdinal = 0; sampledOrdinal < 3; sampledOrdinal++) {
                    int sampledVertex = triangleVertex(first, second, third, sampledOrdinal);
                    for (int sampledInfluence = 0; sampledInfluence < components; sampledInfluence++) {
                        int sampledOffset = sampledVertex * components + sampledInfluence;
                        if (bufferInt(boneIndexData, sampledOffset) == candidate) {
                            total += Math.max(0.0F, weights.get(sampledOffset));
                        }
                    }
                }
                if (total > dominantWeight) {
                    dominantWeight = total;
                    dominant = candidate;
                }
            }
        }
        return dominantWeight > 0.0F ? dominant : fallbackBoneId;
    }

    private static int triangleVertex(int first, int second, int third, int ordinal) {
        return ordinal == 0 ? first : ordinal == 1 ? second : third;
    }

    public interface BindBone {
        int id();

        String name();

        String parentName();

        Matrix4f bindLocal();

        Matrix4f bindGlobal();
    }
}
