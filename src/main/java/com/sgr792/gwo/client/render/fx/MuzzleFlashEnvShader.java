package com.sgr792.gwo.client.render.fx;

import com.sgr792.gwo.GwoMod;
import com.mojang.logging.LogUtils;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import static org.lwjgl.opengl.GL20.GL_COMPILE_STATUS;
import static org.lwjgl.opengl.GL20.GL_FRAGMENT_SHADER;
import static org.lwjgl.opengl.GL20.GL_LINK_STATUS;
import static org.lwjgl.opengl.GL20.GL_VERTEX_SHADER;
import static org.lwjgl.opengl.GL20.glAttachShader;
import static org.lwjgl.opengl.GL20.glCompileShader;
import static org.lwjgl.opengl.GL20.glCreateProgram;
import static org.lwjgl.opengl.GL20.glCreateShader;
import static org.lwjgl.opengl.GL20.glDeleteShader;
import static org.lwjgl.opengl.GL20.glGetProgramInfoLog;
import static org.lwjgl.opengl.GL20.glGetProgrami;
import static org.lwjgl.opengl.GL20.glGetShaderInfoLog;
import static org.lwjgl.opengl.GL20.glGetShaderi;
import static org.lwjgl.opengl.GL20.glGetUniformLocation;
import static org.lwjgl.opengl.GL20.glLinkProgram;
import static org.lwjgl.opengl.GL20.glShaderSource;

public final class MuzzleFlashEnvShader {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static int programId = -1;
    public static int gdepthLoc = -1;
    public static int flashIntensityLoc = -1;
    public static int minDepthLoc = -1;
    public static int maxDepthLoc = -1;
    public static int cameraNFLoc = -1;
    public static int cameraN_FLoc = -1;
    public static int cameraNFDistLoc = -1;
    public static int aspectRatioLoc = -1;
    public static int texelSizeLoc = -1;
    public static int lightRadiusLoc = -1;
    public static int isFabulousModeLoc = -1;
    public static int vaoId = -1;
    public static int vboId = -1;
    public static int posLoc = -1;
    public static int uvLoc = -1;
    private static boolean ok;

    private MuzzleFlashEnvShader() {
    }

    public static void init() {
        ResourceManager manager = Minecraft.getInstance().getResourceManager();
        String vshSource = load(manager, id("shaders/core/muzzle_flash_env.vsh"));
        String fshSource = load(manager, id("shaders/core/muzzle_flash_env.fsh"));
        if (vshSource == null || fshSource == null) {
            LOGGER.warn("gwo failed to load muzzle flash env shader.");
            return;
        }
        int vsh = compile(GL_VERTEX_SHADER, vshSource, "muzzle_flash_env.vsh");
        if (vsh == -1) return;
        int fsh = compile(GL_FRAGMENT_SHADER, fshSource, "muzzle_flash_env.fsh");
        if (fsh == -1) {
            glDeleteShader(vsh);
            return;
        }
        programId = link(vsh, fsh, "muzzle_flash_env");
        glDeleteShader(vsh);
        glDeleteShader(fsh);
        if (programId == -1) return;

        gdepthLoc = glGetUniformLocation(programId, "gdepth");
        flashIntensityLoc = glGetUniformLocation(programId, "flashIntensity");
        minDepthLoc = glGetUniformLocation(programId, "minDepth");
        maxDepthLoc = glGetUniformLocation(programId, "maxDepth");
        cameraNFLoc = glGetUniformLocation(programId, "cameraNF");
        cameraN_FLoc = glGetUniformLocation(programId, "cameraN_F");
        cameraNFDistLoc = glGetUniformLocation(programId, "cameraFNDist");
        aspectRatioLoc = glGetUniformLocation(programId, "aspectRatio");
        texelSizeLoc = glGetUniformLocation(programId, "texelSize");
        lightRadiusLoc = glGetUniformLocation(programId, "lightRadius");
        isFabulousModeLoc = glGetUniformLocation(programId, "isFabulousMode");
        initQuad();
        ok = programId != -1 && vaoId != -1;
    }

    public static boolean isOK() {
        return ok;
    }

    static int compile(int type, String source, String name) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            LOGGER.warn("gwo failed to compile {}: {}", name, glGetShaderInfoLog(shader, 1024));
            glDeleteShader(shader);
            return -1;
        }
        return shader;
    }

    static int link(int vsh, int fsh, String name) {
        int program = glCreateProgram();
        glAttachShader(program, vsh);
        glAttachShader(program, fsh);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == GL11.GL_FALSE) {
            LOGGER.warn("gwo failed to link {}: {}", name, glGetProgramInfoLog(program, 1024));
            return -1;
        }
        return program;
    }

    static void initQuad() {
        posLoc = GL20.glGetAttribLocation(programId, "Position");
        uvLoc = GL20.glGetAttribLocation(programId, "UV0");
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

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(GwoMod.MOD_ID, path);
    }

    static String load(ResourceManager manager, ResourceLocation path) {
        return manager.getResource(path).map(res -> {
            try (InputStream in = res.open()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception ignored) {
                return null;
            }
        }).orElse(null);
    }
}
