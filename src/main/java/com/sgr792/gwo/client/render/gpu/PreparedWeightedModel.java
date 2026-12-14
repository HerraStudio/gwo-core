package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.vertex.*;
import com.sgr792.gwo.client.GltfModelCache;
import java.nio.*;
import java.util.*;
import java.util.function.*;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryUtil;

/** Immutable indexed input geometry plus one bounded, pose-versioned GPU output per mesh. */
final class PreparedWeightedModel implements AutoCloseable {
    final List<WeightedPosePalette> palettes = new ArrayList<>();
    final List<Mesh> meshes = new ArrayList<>();

    PreparedWeightedModel(GltfModelCache.BakedGltfModel model) {
        try {
            Map<Integer, LinkedHashSet<Integer>> used = new LinkedHashMap<>();
            for (var mesh : model.nodeMeshes()) if (WeightedGltfMeshRenderer.deforms(mesh)) {
                var joints = used.computeIfAbsent(mesh.skinIndex(), ignored -> new LinkedHashSet<>());
                for (var triangle : mesh.triangles())
                    for (var vertex : List.of(triangle.a(), triangle.b(), triangle.c()))
                        for (int i = 0; i < 4; i++) if (vertex.weights()[i] > 0) joints.add(vertex.joints()[i]);
            }
            Map<Integer, WeightedPosePalette> bySkin = new HashMap<>();
            used.forEach((skinIndex, joints) -> {
                if (joints.size() > 256) throw new IllegalArgumentException("Skin exceeds 256 used joints");
                var palette = new WeightedPosePalette(model.skin(skinIndex), joints.stream().mapToInt(Integer::intValue).toArray());
                palettes.add(palette);
                bySkin.put(skinIndex, palette);
            });
            for (var mesh : model.nodeMeshes()) if (WeightedGltfMeshRenderer.deforms(mesh))
                meshes.add(new Mesh(mesh, bySkin.get(mesh.skinIndex())));
        } catch (RuntimeException failure) { close(); throw failure; }
    }

    @Override public void close() { meshes.forEach(Mesh::close); meshes.clear(); }

    static final class Mesh implements AutoCloseable {
        final String name;
        final WeightedPosePalette palette;
        final VertexBuffer vertices = new VertexBuffer(VertexBuffer.Usage.STATIC);
        final List<GltfModelCache.Vertex> source;
        final int[] indices;
        final IntBuffer visibleIndices;
        final BitSet hidden = new BitSet();
        final BitSet nextHidden = new BitSet();
        int input, vao, output, elements;
        int count;
        long generation = -1;
        boolean visibilityInitialized;

        Mesh(GltfModelCache.NodeMesh mesh, WeightedPosePalette palette) {
            name = mesh.nodeName();
            this.palette = palette;
            List<GltfModelCache.Vertex> corners = new ArrayList<>(mesh.triangles().size() * 3);
            for (var triangle : mesh.triangles()) { corners.add(triangle.a()); corners.add(triangle.b()); corners.add(triangle.c()); }
            int oldArray = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            try (ByteBufferBuilder bytes = new ByteBufferBuilder(Math.max(256, corners.size() * 64))) {
                var builder = new BufferBuilder(bytes, VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.NEW_ENTITY);
                for (var v : corners) builder.addVertex(v.position().x, v.position().y, v.position().z)
                        .setColor(255,255,255,255).setUv(v.uv().x,v.uv().y).setOverlay(0).setLight(0)
                        .setNormal(v.normal().x,v.normal().y,v.normal().z);
                try (MeshData expanded = builder.buildOrThrow()) {
                    VertexFormat format = expanded.drawState().format();
                    ByteBuffer raw = expanded.vertexBuffer().order(ByteOrder.nativeOrder());
                    int stride = format.getVertexSize();
                    // Vanilla NEW_ENTITY ends in three normal bytes and one unwritten padding byte.
                    // Padding is not a vertex attribute and must not split otherwise identical corners.
                    if (format == DefaultVertexFormat.NEW_ENTITY && stride == 36) {
                        for (int i = 0; i < corners.size(); i++) raw.put(i * stride + 35, (byte) 0);
                    }
                    var indexed = WeightedMeshIndex.build(corners, raw, stride);
                    source = indexed.vertices();
                    indices = indexed.indices();
                    visibleIndices = BufferUtils.createIntBuffer(indices.length);
                    try (ByteBufferBuilder compact = new ByteBufferBuilder(source.size() * stride)) {
                        long address = compact.reserve(source.size() * stride);
                        for (int i = 0; i < source.size(); i++) MemoryUtil.memCopy(
                                MemoryUtil.memAddress(raw) + (long) indexed.sourceCorners()[i] * stride,
                                address + (long) i * stride, stride);
                        vertices.bind();
                        vertices.upload(new MeshData(compact.build(), new MeshData.DrawState(format,
                                source.size(), source.size(), VertexFormat.Mode.TRIANGLES, VertexFormat.IndexType.INT)));
                    }
                    Map<Integer,Integer> slots = new HashMap<>();
                    for (int i = 0; i < palette.joints.length; i++) slots.put(palette.joints[i], i);
                    VertexFormatElement tangent = format.getElementMapping().get("at_tangent");
                    FloatBuffer inputData = BufferUtils.createFloatBuffer(source.size() * 18);
                    for (int i = 0; i < source.size(); i++) {
                        var v = source.get(i);
                        inputData.put(v.position().x).put(v.position().y).put(v.position().z)
                                .put(v.normal().x).put(v.normal().y).put(v.normal().z);
                        int offset = indexed.sourceCorners()[i] * stride;
                        for (int component = 0; component < 4; component++) inputData.put(tangent == null
                                ? (component == 0 || component == 3 ? 1 : 0)
                                : tangentComponent(raw, offset + format.getOffset(tangent), tangent, component));
                        for (int j = 0; j < 4; j++) inputData.put(slots.getOrDefault(v.joints()[j], 0));
                        for (int j = 0; j < 4; j++) inputData.put(v.weights()[j]);
                    }
                    inputData.flip();
                    input = GL15.glGenBuffers();
                    vao = GL30.glGenVertexArrays();
                    GL30.glBindVertexArray(vao);
                    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, input);
                    GL15.glBufferData(GL15.GL_ARRAY_BUFFER,inputData,GL15.GL_STATIC_DRAW);
                    int[] sizes = {3,3,4,4,4};
                    int offset = 0;
                    for (int i = 0; i < sizes.length; i++) {
                        GL20.glEnableVertexAttribArray(i);
                        GL20.glVertexAttribPointer(i,sizes[i],GL11.GL_FLOAT,false,72,offset);
                        offset += sizes[i] * 4;
                    }
                    output = GL15.glGenBuffers();
                    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,output);
                    GL15.glBufferData(GL15.GL_ARRAY_BUFFER,(long)source.size()*GpuSkinningPass.OUTPUT_STRIDE,GL15.GL_STREAM_DRAW);
                    elements = GL15.glGenBuffers();
                }
            } catch (RuntimeException failure) { close(); throw failure; }
            finally { GL30.glBindVertexArray(oldVao); GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,oldArray); }
        }

        private static float tangentComponent(ByteBuffer data, int offset, VertexFormatElement element, int i) {
            return switch (element.type()) {
                case BYTE -> Math.max(-1, data.get(offset+i)/127F);
                case SHORT -> Math.max(-1, data.getShort(offset+i*2)/32767F);
                case FLOAT -> data.getFloat(offset+i*4);
                default -> throw new IllegalArgumentException("Unsupported tangent format " + element);
            };
        }

        void updateVisibility(BiPredicate<String,String> hiddenBone) {
            nextHidden.clear();
            for (int joint : palette.joints) if (hiddenBone.test(palette.skin.joints().get(joint), name)) nextHidden.set(joint);
            if (visibilityInitialized && hidden.equals(nextHidden)) return;
            hidden.clear(); hidden.or(nextHidden);
            visibleIndices.clear();
            for (int i = 0; i < indices.length; i += 3) {
                if (isHidden(source.get(indices[i])) || isHidden(source.get(indices[i+1])) || isHidden(source.get(indices[i+2]))) continue;
                visibleIndices.put(indices[i]).put(indices[i+1]).put(indices[i+2]);
            }
            visibleIndices.flip(); count = visibleIndices.remaining();
            vertices.bind();
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER,elements);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER,visibleIndices,GL15.GL_DYNAMIC_DRAW);
            visibilityInitialized = true;
        }

        private boolean isHidden(GltfModelCache.Vertex v) {
            for (int i = 0; i < 4; i++) if (v.weights()[i] > 0 && hidden.get(v.joints()[i])) return true;
            return false;
        }

        void bindOutput(int position, int normal, int tangent) {
            vertices.bind();
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER,elements);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,output);
            attribute(position,3,0); attribute(normal,3,12); attribute(tangent,4,24);
        }

        private void attribute(int location,int size,int offset) {
            if (location < 0) return;
            GL20.glEnableVertexAttribArray(location);
            GL20.glVertexAttribPointer(location,size,GL11.GL_FLOAT,false,GpuSkinningPass.OUTPUT_STRIDE,offset);
        }

        @Override public void close() {
            vertices.close();
            if (vao != 0) GL30.glDeleteVertexArrays(vao);
            if (input != 0) GL15.glDeleteBuffers(input);
            if (output != 0) GL15.glDeleteBuffers(output);
            if (elements != 0) GL15.glDeleteBuffers(elements);
        }
    }
}
