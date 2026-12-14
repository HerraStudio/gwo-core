package com.sgr792.gwo.client.render.gpu;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.FloatBuffer;
import org.lwjgl.opengl.*;

/** GL 3.2 transform feedback: skin once without relying on a shader pack's vertex program. */
final class GpuSkinningPass implements AutoCloseable {
    static final int OUTPUT_STRIDE = 10 * Float.BYTES;
    private final int program, palette;

    GpuSkinningPass() {
        int vertex = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
        int linked = 0;
        try {
            try (var stream = net.minecraft.client.Minecraft.getInstance().getResourceManager().open(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("gwo", "shaders/core/weighted_preskin.vsh"))) {
                GL20.glShaderSource(vertex, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            }
            GL20.glCompileShader(vertex);
            if (GL20.glGetShaderi(vertex, GL20.GL_COMPILE_STATUS) == 0)
                throw new IllegalStateException(GL20.glGetShaderInfoLog(vertex));
            linked = GL20.glCreateProgram();
            GL20.glAttachShader(linked, vertex);
            String[] inputs = {"Position", "Normal", "Tangent", "Joints", "Weights"};
            for (int i = 0; i < inputs.length; i++) GL20.glBindAttribLocation(linked, i, inputs[i]);
            GL30.glTransformFeedbackVaryings(linked, new CharSequence[]{"SkinnedPosition", "SkinnedNormal", "SkinnedTangent"}, GL30.GL_INTERLEAVED_ATTRIBS);
            GL20.glLinkProgram(linked);
            if (GL20.glGetProgrami(linked, GL20.GL_LINK_STATUS) == 0)
                throw new IllegalStateException(GL20.glGetProgramInfoLog(linked));
            GL31.glUniformBlockBinding(linked, GL31.glGetUniformBlockIndex(linked, "SkinPalette"), 6);
            program = linked;
        } catch (IOException | RuntimeException failure) {
            if (linked != 0) GL20.glDeleteProgram(linked);
            throw new IllegalStateException("GPU pre-skin program failed", failure);
        } finally { GL20.glDeleteShader(vertex); }
        palette = GL15.glGenBuffers();
        int old = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, palette);
        GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, 256L * 128, GL15.GL_STREAM_DRAW);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, old);
    }

    void upload(FloatBuffer matrices) {
        int old = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, palette);
        GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, 0, matrices);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, old);
    }

    void skin(int vao, int count, int output) {
        int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int oldUbo = GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, 6);
        int oldGenericUbo = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        int oldFeedback = GL30.glGetIntegeri(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING, 0);
        int oldGenericFeedback = GL11.glGetInteger(GL30.GL_TRANSFORM_FEEDBACK_BUFFER_BINDING);
        boolean discard = GL11.glIsEnabled(GL30.GL_RASTERIZER_DISCARD);
        try {
            // Raw bind + exact restore deliberately leaves Minecraft's program cache untouched.
            GL20.glUseProgram(program);
            GL30.glBindVertexArray(vao);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 6, palette);
            GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, output);
            GL11.glEnable(GL30.GL_RASTERIZER_DISCARD);
            GL30.glBeginTransformFeedback(GL11.GL_POINTS);
            GL11.glDrawArrays(GL11.GL_POINTS, 0, count);
            GL30.glEndTransformFeedback();
        } finally {
            if (!discard) GL11.glDisable(GL30.GL_RASTERIZER_DISCARD);
            GL30.glBindBufferBase(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, 0, oldFeedback);
            GL15.glBindBuffer(GL30.GL_TRANSFORM_FEEDBACK_BUFFER, oldGenericFeedback);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 6, oldUbo);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, oldGenericUbo);
            GL30.glBindVertexArray(oldVao);
            GL20.glUseProgram(oldProgram);
        }
    }

    @Override public void close() { GL20.glDeleteProgram(program); GL15.glDeleteBuffers(palette); }
}
