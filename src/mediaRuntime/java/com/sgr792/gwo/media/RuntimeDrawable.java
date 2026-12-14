package com.sgr792.gwo.media;

import java.io.IOException;

/** Render-thread-owned native mesh. No vertex buffers, GPU IDs or memory addresses are exposed. */
public interface RuntimeDrawable extends AutoCloseable {
    /** Whole visible static display envelope; native rejects running clocks and nonzero clip times. */
    default float[] previewBounds(RuntimePose pose,float[] root,byte[][] visible)throws IOException {
        throw new IOException("Native display envelope unavailable");
    }
    /** Static signed optical surfaces only: two aperture summaries, ray displacement and point coverage. */
    default float[] opticalStats(int[] front,int[] rear,float[] view,float[] projection,float pupilScale,float x,float y)throws IOException {
        throw new IOException("Native optical statistics unavailable");
    }
    /** Public font triangles fitted and transformed entirely against the private signed surface. */
    default void drawNameGlyphs(RuntimePose pose, int segment, float[] root, int light, float[] glyphs,
            float fontWidth, float fontHeight, float widthFactor, float heightFactor, float scale, float offset) throws IOException {
        throw new IOException("Native fitted text unavailable");
    }
    /** Fitted static instrument plane; axes are signed X/Y/Z (1/2/3), never a bone query. */
    default void drawScreenGlyphs(RuntimePose pose, int[] segments, float[] root, int light, float[] glyphs,
            float fontWidth, float fontHeight, int rightAxis, int downAxis) throws IOException {
        throw new IOException("Native instrument text unavailable");
    }
    default void drawArms(RuntimePose target, RuntimePose owner, int segment, float[] root,
                          int light, byte[] visible, boolean slim, int entity, int blockEntity, int item) throws IOException {
        throw new IOException("Native arm drawing unavailable");
    }
    record Segment(int boneId, int vertexStart, int vertexCount, String boneName, String meshName,
                   java.util.List<Integer> joints) {
        public Segment { joints = java.util.List.copyOf(joints); }
        public Segment(int boneId, int vertexStart, int vertexCount, String boneName, String meshName) {
            this(boneId, vertexStart, vertexCount, boneName, meshName, java.util.List.of());
        }
    }
    /** Immutable draw routing information, without positions, UVs, normals or GPU IDs. */
    java.util.List<Segment> segments();
    void draw(int segment) throws IOException;
    default void drawPosed(RuntimePose pose,int segment,float[] modelRoot,int packedLight,byte[] visible,
                           int entity,int blockEntity,int item) throws IOException {
        throw new IOException("Native pose drawing unavailable");
    }
    /** Detached rigid fragment: source bone-local coordinates, with no sampled matrix returned. */
    default void drawLocalRigid(RuntimePose pose,int segment,float[] modelRoot,int packedLight,byte[] visible,
                                int entity,int blockEntity,int item) throws IOException {
        throw new IOException("Native detached drawing unavailable");
    }
    default void draw(int segment, int entity, int blockEntity, int item) throws IOException {
        throw new IOException("Native entity drawing unavailable");
    }
    default void drawWeighted(int segment, byte[] visible, int entity, int blockEntity, int item) throws IOException {
        throw new IOException("Native weighted entity drawing unavailable");
    }
    default void drawWeighted(int segment, byte[] visible) throws IOException {
        throw new IOException("Weighted native drawing unavailable");
    }
    @Override void close() throws IOException;
}
