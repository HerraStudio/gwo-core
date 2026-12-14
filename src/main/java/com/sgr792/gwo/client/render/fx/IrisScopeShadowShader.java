package com.sgr792.gwo.client.render.fx;

import com.mojang.logging.LogUtils;
import java.nio.FloatBuffer;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;

/** Draws the moving exit-pupil shadow without sampling or replacing world color. */
public final class IrisScopeShadowShader {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static int program = -1;
    private static int vao = -1;
    private static int vbo = -1;
    private static boolean failed;

    private IrisScopeShadowShader() {}

    public static boolean render(float[] vertices, Params params) {
        if (vertices == null || vertices.length < 15 || params == null || !ensureInitialized()) return false;
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int sourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int destinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int sourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int destinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL20.glUseProgram(program);
            uniform4f("ScopeExitPupil", params.pupilX(), params.pupilY(),
                    params.pupilRadiusX(), params.pupilRadiusY());
            uniform1f("ScopeBlackout", params.blackout());

            FloatBuffer data = BufferUtils.createFloatBuffer(vertices.length);
            data.put(vertices).flip();
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STREAM_DRAW);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertices.length / 5);
            return true;
        } finally {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
            GL30.glBindVertexArray(previousVao);
            GL20.glUseProgram(previousProgram);
            GL14.glBlendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
            if (depth) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (blend) GL11.glEnable(GL11.GL_BLEND); else GL11.glDisable(GL11.GL_BLEND);
            if (cull) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDepthMask(depthMask);
        }
    }

    private static boolean ensureInitialized() {
        if (program != -1 && vao != -1 && vbo != -1) return true;
        if (failed) return false;
        String vertexSource = MuzzleFlashEnvShader.load(Minecraft.getInstance().getResourceManager(),
                MuzzleFlashEnvShader.id("shaders/core/scope_optical.vsh"));
        String fragmentSource = MuzzleFlashEnvShader.load(Minecraft.getInstance().getResourceManager(),
                MuzzleFlashEnvShader.id("shaders/core/scope_shadow.fsh"));
        if (vertexSource == null || fragmentSource == null) {
            failed = true;
            LOGGER.warn("gwo failed to load standalone scope shadow shader");
            return false;
        }
        int vertex = MuzzleFlashEnvShader.compile(GL20.GL_VERTEX_SHADER, vertexSource,
                "iris_scope_shadow.vsh");
        int fragment = MuzzleFlashEnvShader.compile(GL20.GL_FRAGMENT_SHADER, fragmentSource,
                "iris_scope_shadow.fsh");
        if (vertex == -1 || fragment == -1) {
            if (vertex != -1) GL20.glDeleteShader(vertex);
            if (fragment != -1) GL20.glDeleteShader(fragment);
            failed = true;
            return false;
        }
        program = MuzzleFlashEnvShader.link(vertex, fragment, "iris_scope_shadow");
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(fragment);
        if (program == -1) {
            failed = true;
            return false;
        }
        int position = GL20.glGetAttribLocation(program, "Position");
        int uv = GL20.glGetAttribLocation(program, "UV0");
        vao = GL30.glGenVertexArrays();
        vbo = GL15.glGenBuffers();
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        int stride = 5 * Float.BYTES;
        GL20.glVertexAttribPointer(position, 3, GL11.GL_FLOAT, false, stride, 0L);
        GL20.glEnableVertexAttribArray(position);
        GL20.glVertexAttribPointer(uv, 2, GL11.GL_FLOAT, false, stride, 3L * Float.BYTES);
        GL20.glEnableVertexAttribArray(uv);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(0);
        LOGGER.info("gwo standalone scope shadow shader initialized");
        return true;
    }

    private static void uniform1f(String name, float value) {
        int location = GL20.glGetUniformLocation(program, name);
        if (location >= 0) GL20.glUniform1f(location, value);
    }

    private static void uniform4f(String name, float x, float y, float z, float w) {
        int location = GL20.glGetUniformLocation(program, name);
        if (location >= 0) GL20.glUniform4f(location, x, y, z, w);
    }

    public record Params(float pupilX, float pupilY, float pupilRadiusX, float pupilRadiusY,
                         float blackout) {}
}
