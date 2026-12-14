package com.sgr792.gwo.client.render.fx;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;

import static org.lwjgl.opengl.GL20.GL_FRAGMENT_SHADER;
import static org.lwjgl.opengl.GL20.GL_VERTEX_SHADER;
import static org.lwjgl.opengl.GL20.glDeleteShader;
import static org.lwjgl.opengl.GL20.glGetUniformLocation;

public final class FabulousMergeDepthShader {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static int programId = -1;
    public static int mainDepthLoc = -1;
    public static int translucentDepthLoc = -1;
    public static int itemDepthLoc = -1;
    public static int particlesDepthLoc = -1;
    public static int cloudsDepthLoc = -1;
    public static int weatherDepthLoc = -1;
    public static int vaoId = -1;
    public static int posLoc = -1;
    public static int uvLoc = -1;
    private static boolean ok;

    private FabulousMergeDepthShader() {
    }

    public static void init() {
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        String vshSource = MuzzleFlashEnvShader.load(manager, MuzzleFlashEnvShader.id("shaders/core/muzzle_flash_env.vsh"));
        String fshSource = MuzzleFlashEnvShader.load(manager, MuzzleFlashEnvShader.id("shaders/core/fabulous_merge_depth.fsh"));
        if (vshSource == null || fshSource == null) {
            LOGGER.warn("gwo failed to load fabulous depth merge shader.");
            return;
        }
        int vsh = MuzzleFlashEnvShader.compile(GL_VERTEX_SHADER, vshSource, "fabulous_merge_depth.vsh");
        if (vsh == -1) return;
        int fsh = MuzzleFlashEnvShader.compile(GL_FRAGMENT_SHADER, fshSource, "fabulous_merge_depth.fsh");
        if (fsh == -1) {
            glDeleteShader(vsh);
            return;
        }
        programId = MuzzleFlashEnvShader.link(vsh, fsh, "fabulous_merge_depth");
        glDeleteShader(vsh);
        glDeleteShader(fsh);
        if (programId == -1) return;
        mainDepthLoc = glGetUniformLocation(programId, "MainDepth");
        translucentDepthLoc = glGetUniformLocation(programId, "TranslucentDepth");
        itemDepthLoc = glGetUniformLocation(programId, "ItemDepth");
        particlesDepthLoc = glGetUniformLocation(programId, "ParticlesDepth");
        cloudsDepthLoc = glGetUniformLocation(programId, "CloudsDepth");
        weatherDepthLoc = glGetUniformLocation(programId, "WeatherDepth");
        posLoc = GL20.glGetAttribLocation(programId, "Position");
        uvLoc = GL20.glGetAttribLocation(programId, "UV0");
        initQuad();
        ok = programId != -1 && vaoId != -1;
    }

    public static boolean isOK() {
        return ok;
    }

    private static void initQuad() {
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
        int vboId = GL15.glGenBuffers();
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
