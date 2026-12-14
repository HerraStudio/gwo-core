package com.sgr792.gwo.client.render.gpu;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

/** One shader implementation shared by vanilla and the Iris injected material pass. */
public final class AnimatedSurfaceShader {
    private AnimatedSurfaceShader() {}
    private static final class Source {
        static final String TEXT = read();
        private static String read() {
            try (var in = AnimatedSurfaceShader.class.getResourceAsStream("/assets/gwo/shaders/include/animated_surface.glsl")) {
                if (in == null) throw new IllegalStateException("Missing animated surface shader");
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) { throw new IllegalStateException(e); }
        }
    }
    public static String source() { return Source.TEXT; }

    public static float phase(double seconds, float speed) {
        if (!Double.isFinite(seconds) || !Float.isFinite(speed)) return 0;
        double cycles = seconds * speed;
        return (float)(cycles - Math.floor(cycles));
    }

    public static void upload(ShaderInstance shader, GltfRenderMaterial material) {
        int program = shader.getId();
        var effect = material.animatedSurface();
        int enabled = GL20.glGetUniformLocation(program, "GwoSurfaceMode");
        if (enabled < 0) return;
        GL20.glUniform1i(enabled, effect == null ? 0 : effect.mode());
        if (effect == null) return;
        Minecraft mc = Minecraft.getInstance();
        double seconds = mc.level == null ? 0 : (mc.level.getGameTime()
                + (double)mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20.0;
        var s = effect.screen(); var e = effect.energy();
        vec4(program, "GwoSurfaceTiming", phase(seconds, s.flowSpeed()), phase(seconds, e.scanSpeed()),
                phase(seconds, e.sparkleSpeed()), effect.parallax());
        vec4(program, "GwoSurfaceScreen", s.tiling0(), s.tiling1(), s.tiling2(), effect.strength());
        vec4(program, "GwoSurfaceSparkle", e.sparkleTiling(), e.sparkleHeight(), e.sparkleStrength(), e.scanWidth());
        vec4(program, "GwoSurfaceEnergy", e.patternIntensity(), e.lineIntensity(), e.patternPower(), e.linePower());
        vec4(program, "GwoSurfaceEdge", e.energyWidth(), e.hardness(), 0, 0);
        vec4(program, "GwoSurfaceTint", e.red(), e.green(), e.blue(), 1);
        int view = GL20.glGetUniformLocation(program, "GwoSurfaceViewMatrix");
        if (view >= 0) try (var stack = MemoryStack.stackPush()) {
            GL20.glUniformMatrix4fv(view, false, RenderSystem.getModelViewMatrix().get(stack.mallocFloat(16)));
        }
        boolean iris = com.sgr792.gwo.compat.IrisCompat.isShaderPackInUse();
        bind(shader, "GwoSurfaceMask", effect.mask(), 7, iris);
        bind(shader, "GwoSurfaceLayer1", effect.layer1(), 8, iris);
        bind(shader, "GwoSurfaceLayer2", effect.layer2(), 9, iris);
    }

    private static void vec4(int program, String name, float x, float y, float z, float w) {
        int location = GL20.glGetUniformLocation(program, name);
        if (location >= 0) GL20.glUniform4f(location, x, y, z, w);
    }
    private static void bind(ShaderInstance shader, String name, ResourceLocation texture, int vanillaUnit, boolean iris) {
        int location = GL20.glGetUniformLocation(shader.getId(), name);
        if (location < 0) return;
        int unit = iris ? GL20.glGetUniformi(shader.getId(), location) : vanillaUnit;
        if (iris && unit < 3) return; // Never overwrite Iris's unallocated/default sampler.
        int id = Minecraft.getInstance().getTextureManager().getTexture(texture).getId();
        if (!iris) { shader.setSampler(name, id); GL20.glUniform1i(location, unit); }
        int previous = GlStateManager._getActiveTexture();
        try {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(id);
        } finally { GlStateManager._activeTexture(previous); }
    }
}
