package com.sgr792.gwo.client.model.bone;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BoneMeshModel {
    private final BoneModelData root;
    private final List<BoneModelData> bonesByIndex;
    private final Map<String, BoneModelData> bonesByName;
    private final Map<Integer, BoneModelData> bonesById;
    private final List<Segment> renderableSegments;
    private final int vertexCount;
    private final boolean nativeOnly;

    public BoneMeshModel(BoneModelData root, List<BoneModelData> bones) {
        this(root, bones, null);
    }

    public static BoneMeshModel nativeDescription(BoneModelData root, List<BoneModelData> bones, List<Segment> segments) {
        return new BoneMeshModel(root, bones, List.copyOf(segments));
    }

    private BoneMeshModel(BoneModelData root, List<BoneModelData> bones, List<Segment> nativeSegments) {
        this.nativeOnly = nativeSegments != null;
        this.root = root;
        this.bonesByIndex = bones.stream()
                .sorted(Comparator.comparingInt(BoneModelData::id))
                .toList();
        Map<String, BoneModelData> byName = new HashMap<>();
        Map<Integer, BoneModelData> byId = new HashMap<>();
        List<Segment> segments = new ArrayList<>();
        int vertexCursor = 0;
        for (BoneModelData bone : bonesByIndex) {
            byName.put(bone.name(), bone);
            byId.put(bone.id(), bone);
            Map<String, List<BoneVertex>> verticesByMesh = new LinkedHashMap<>();
            for (BoneVertex vertex : bone.vertices()) {
                String meshName = vertex.meshName() == null ? "" : vertex.meshName();
                verticesByMesh.computeIfAbsent(meshName, ignored -> new ArrayList<>()).add(vertex);
            }
            for (Map.Entry<String, List<BoneVertex>> entry : verticesByMesh.entrySet()) {
                int start = vertexCursor;
                vertexCursor += entry.getValue().size();
                int end = vertexCursor;
                if (end > start) {
                    segments.add(new Segment(bone.id(), bone.name(), entry.getKey(), start, end,
                            List.copyOf(entry.getValue())));
                }
            }
        }
        this.bonesByName = Map.copyOf(byName);
        this.bonesById = Map.copyOf(byId);
        if (nativeOnly) {
            if (vertexCursor != 0 || nativeSegments.size() > 256) throw new IllegalArgumentException("Invalid native geometry description");
            for (Segment segment : nativeSegments) {
                BoneModelData bone = byId.get(segment.boneId());
                if (bone == null || !bone.name().equals(segment.boneName()) || !segment.vertices().isEmpty()
                        || segment.vertexStart() != vertexCursor || segment.vertexCount() <= 0
                        || segment.vertexCount() % 3 != 0 || segment.vertexEnd() > 2_000_000)
                    throw new IllegalArgumentException("Invalid native segment description");
                vertexCursor = segment.vertexEnd();
            }
        }
        this.renderableSegments = List.copyOf(nativeOnly ? nativeSegments : segments);
        this.vertexCount = vertexCursor;
    }

    public BoneModelData root() {
        return root;
    }

    public List<BoneModelData> bonesByIndex() {
        return bonesByIndex;
    }

    public BoneModelData bone(String name) {
        return bonesByName.get(name);
    }

    public BoneModelData bone(int id) {
        return bonesById.get(id);
    }

    public List<Segment> renderableSegments() {
        return renderableSegments;
    }

    public int vertexCount() {
        return vertexCount;
    }

    public boolean isEmpty() {
        return vertexCount == 0 || renderableSegments.isEmpty();
    }

    public boolean nativeOnly() { return nativeOnly; }

    public record Segment(int boneId, String boneName, String meshName, int vertexStart, int vertexEnd,
                          List<BoneVertex> vertices, ModelBounds bounds) {
        public Segment(int boneId, String boneName, String meshName, int vertexStart, int vertexEnd,
                       List<BoneVertex> vertices) {
            this(boneId, boneName, meshName, vertexStart, vertexEnd, vertices, ModelBounds.of(vertices));
        }
        public int vertexCount() {
            return vertexEnd - vertexStart;
        }
    }
}
