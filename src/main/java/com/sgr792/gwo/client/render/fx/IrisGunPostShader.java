package com.sgr792.gwo.client.render.fx;

import com.mojang.logging.LogUtils;
import java.nio.FloatBuffer;
import org.slf4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

public final class IrisGunPostShader {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static int programId = -1;
    public static int muzzleLightContributionSamplerLoc = -1;
    public static int vaoId = -1;
    public static int vboId = -1;
    private static boolean ok;

    private IrisGunPostShader() {}

    public static void init() {
        String vshSource = MuzzleFlashEnvShader.load(net.minecraft.client.Minecraft.getInstance().getResourceManager(),
                MuzzleFlashEnvShader.id("shaders/core/iris_gun_post.vsh"));
        String fshSource = MuzzleFlashEnvShader.load(net.minecraft.client.Minecraft.getInstance().getResourceManager(),
                MuzzleFlashEnvShader.id("shaders/core/iris_gun_post.fsh"));
        if (vshSource == null || fshSource == null) {
            LOGGER.warn("gwo failed to load Iris gun post shader.");
            return;
        }
        int vsh = MuzzleFlashEnvShader.compile(GL20.GL_VERTEX_SHADER, vshSource, "iris_gun_post.vsh");
        if (vsh == -1) return;
        int fsh = MuzzleFlashEnvShader.compile(GL20.GL_FRAGMENT_SHADER, fshSource, "iris_gun_post.fsh");
        if (fsh == -1) {
            GL20.glDeleteShader(vsh);
            return;
        }
        programId = MuzzleFlashEnvShader.link(vsh, fsh, "iris_gun_post");
        GL20.glDeleteShader(vsh);
        GL20.glDeleteShader(fsh);
        if (programId == -1) return;
        muzzleLightContributionSamplerLoc = GL20.glGetUniformLocation(programId, "MuzzleLightContributionSampler");
        initQuad();
        ok = programId != -1 && vaoId != -1;
    }

    public static boolean isOK() {
        return ok;
    }

    private static void initQuad() {
        int posLoc = GL20.glGetAttribLocation(programId, "Position");
        int uvLoc = GL20.glGetAttribLocation(programId, "UV0");
        float[] vertices = {
                -1.0F, -1.0F, 0.0F, 0.0F, 0.0F,
                1.0F, -1.0F, 0.0F, 1.0F, 0.0F,
                -1.0F, 1.0F, 0.0F, 0.0F, 1.0F,
                1.0F, 1.0F, 0.0F, 1.0F, 1.0F
        };
        FloatBuffer vertexBuffer = BufferUtils.createFloatBuffer(vertices.length);
        vertexBuffer.put(vertices).flip();
        vaoId = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vaoId);
        vboId = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vboId);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertexBuffer, GL15.GL_STATIC_DRAW);
        int stride = 5 * Float.BYTES;
        GL20.glVertexAttribPointer(posLoc, 3, GL11.GL_FLOAT, false, stride, 0);
        GL20.glEnableVertexAttribArray(posLoc);
        GL20.glVertexAttribPointer(uvLoc, 2, GL11.GL_FLOAT, false, stride, 3L * Float.BYTES);
        GL20.glEnableVertexAttribArray(uvLoc);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(0);
    }
}
