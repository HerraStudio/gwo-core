package com.sgr792.gwo.client;

import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.sgr792.gwo.client.animation.GunAnimationCache;
import com.sgr792.gwo.client.model.bone.BoneMeshModel;
import com.sgr792.gwo.client.model.bone.BoneModelData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

/** Turns a rigid scene hierarchy into the same immutable render data used by skinned models. */
final class RigidModelBaker {
    private final List<BoneModelData> bones = new ArrayList<>();
    private final Map<String, GltfModelCache.NodeInfo> nodes = new LinkedHashMap<>();
    private final Map<String, Vector3f> anchors = new LinkedHashMap<>();
    private final List<GltfModelCache.Triangle> triangles = new ArrayList<>();
    private final List<GltfModelCache.NodeMesh> meshes = new ArrayList<>();

    static GltfModelCache.BakedGltfModel bake(Spatial scene, GunAnimationCache.AnimationSet animations,
                                              Predicate<Spatial> excluded) {
        RigidModelBaker baker = new RigidModelBaker();
        baker.visit(scene, null, List.of(), excluded);
        List<String> names = baker.bones.stream().map(BoneModelData::name).toList();
        List<Matrix4f> inverses = baker.bones.stream().map(BoneModelData::inverseBindGlobal).toList();
        BoneMeshModel mesh = baker.bones.isEmpty() ? null : new BoneMeshModel(baker.bones.getFirst(), baker.bones);
        return new GltfModelCache.BakedGltfModel(List.copyOf(baker.triangles), List.copyOf(baker.meshes),
                Map.copyOf(baker.anchors), Map.copyOf(baker.nodes),
                Map.of(0, new GltfModelCache.Skin(names, inverses)), animations, null, mesh);
    }

    private void visit(Spatial spatial, BoneModelData parent, List<String> ancestors, Predicate<Spatial> excluded) {
        if (excluded.test(spatial)) return;
        String name = spatial.getName();
        if (name == null || name.isBlank()) name = "__gwo_node_" + bones.size();
        // Geometry primitives may share their parent's name after glTF import; their animation belongs to the parent.
        if (nodes.containsKey(name)) {
            if (!(spatial instanceof Geometry)) throw new IllegalArgumentException("Duplicate rigid node name: " + name);
            name = name + "__primitive_" + bones.size();
        }
        var t = spatial.getLocalTransform();
        var p = t.getTranslation();
        var r = t.getRotation();
        var s = t.getScale();
        Matrix4f local = new Matrix4f().translationRotateScale(new Vector3f(p.x, p.y, p.z),
                new Quaternionf(r.getX(), r.getY(), r.getZ(), r.getW()), new Vector3f(s.x, s.y, s.z));
        Matrix4f global = parent == null ? new Matrix4f(local) : parent.bindGlobal().mul(local);
        BoneModelData bone = new BoneModelData(bones.size(), name, parent == null ? null : parent.name(), local, global);
        bones.add(bone);
        if (parent != null) parent.addChild(bone);
        nodes.put(name, new GltfModelCache.NodeInfo(bone.parentName(), local, global));
        anchors.put(name, global.getTranslation(new Vector3f()));
        List<String> path = new ArrayList<>(ancestors);
        path.add(name);
        if (spatial instanceof Geometry geometry) geometry(geometry, bone, path);
        if (spatial instanceof Node node) for (Spatial child : node.getChildren()) visit(child, bone, path, excluded);
    }

    private void geometry(Geometry geometry, BoneModelData bone, List<String> path) {
        var mesh = geometry.getMesh();
        if (mesh == null) return;
        var positions = mesh.getFloatBuffer(VertexBuffer.Type.Position);
        if (positions == null) return;
        var normals = mesh.getFloatBuffer(VertexBuffer.Type.Normal);
        var uvs = mesh.getFloatBuffer(VertexBuffer.Type.TexCoord);
        var indices = mesh.getIndicesAsList();
        Matrix4f global = bone.bindGlobal();
        Matrix3f normalMatrix = global.normal(new Matrix3f());
        String meshName = String.join("/", path);
        List<GltfModelCache.Triangle> faces = new ArrayList<>();
        for (int i = 0; i + 2 < indices.size(); i += 3) {
            boolean mirrored = global.determinant3x3() < 0;
            int[] ids = {indices.get(i), indices.get(i + (mirrored ? 2 : 1)), indices.get(i + (mirrored ? 1 : 2))};
            Vector3f[] points = new Vector3f[3];
            for (int v = 0; v < 3; v++) points[v] = new Vector3f(positions.get(ids[v] * 3),
                    positions.get(ids[v] * 3 + 1), positions.get(ids[v] * 3 + 2));
            Vector3f face = new Vector3f(points[1]).sub(points[0]).cross(new Vector3f(points[2]).sub(points[0]));
            if (face.lengthSquared() < 1e-16F) continue;
            face.normalize();
            GltfModelCache.Vertex[] vertices = new GltfModelCache.Vertex[3];
            for (int v = 0; v < 3; v++) {
                int id = ids[v];
                Vector3f normal = normals == null ? new Vector3f(face) : new Vector3f(normals.get(id * 3),
                        normals.get(id * 3 + 1), normals.get(id * 3 + 2));
                if (!normal.isFinite() || normal.lengthSquared() < 1e-16F) normal.set(face);
                normal.normalize();
                Vector2f uv = uvs == null ? new Vector2f(.5F) : new Vector2f(uvs.get(id * 2), uvs.get(id * 2 + 1));
                Vector3f point = points[v];
                bone.pushVertex(point.x, point.y, point.z, uv.x, uv.y, normal.x, normal.y, normal.z, id, meshName);
                vertices[v] = new GltfModelCache.Vertex(global.transformPosition(new Vector3f(point)),
                        new Vector3f(point), normalMatrix.transform(normal).normalize(), uv,
                        new int[] {bone.id(), 0, 0, 0}, new float[] {1, 0, 0, 0}, bone.id());
            }
            // Mirrored object transforms reverse winding in model space.
            var triangle = new GltfModelCache.Triangle(vertices[0], vertices[1], vertices[2], 0, bone.id());
            faces.add(triangle);
        }
        if (faces.isEmpty()) return;
        triangles.addAll(faces);
        List<GltfModelCache.Triangle> immutable = List.copyOf(faces);
        meshes.add(new GltfModelCache.NodeMesh(meshName, global.getTranslation(new Vector3f()), List.copyOf(path),
                global, 0, immutable, List.of(new GltfModelCache.Section(bone.id(), immutable))));
    }
}
