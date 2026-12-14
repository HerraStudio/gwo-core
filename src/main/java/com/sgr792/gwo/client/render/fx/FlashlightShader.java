package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import java.nio.FloatBuffer;

/** Reuses the game's environment-light shader infrastructure; owns a separate program. */
final class FlashlightShader {
    private static int program = -1, vao = -1, vbo = -1;
    private static boolean attempted;
    private static int blockShadowTexture = -1;
    private static final float[] SHADOW_ATLAS=new float[FlashlightBlockShadows.SIZE*FlashlightBlockShadows.SIZE*8];
    private static final FlashlightBlockShadows.MapData[] UPLOADED_SHADOWS=new FlashlightBlockShadows.MapData[8];
    private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final String VERTEX = """
            #version 150
            in vec3 Position;
            in vec2 UV0;
            out vec2 texCoord;
            void main() { gl_Position=vec4(Position,1.0); texCoord=UV0; }
            """;
    private FlashlightShader() {}
    private static boolean init() {
        if (attempted) return program != -1;
        attempted = true;
        var manager = Minecraft.getInstance().getResourceManager();
        String source = MuzzleFlashEnvShader.load(manager, MuzzleFlashEnvShader.id("shaders/core/flashlight.fsh"));
        if (source == null) return false;
        int vs = MuzzleFlashEnvShader.compile(GL20.GL_VERTEX_SHADER, VERTEX, "flashlight.vsh");
        if (vs == -1) return false;
        int fs = MuzzleFlashEnvShader.compile(GL20.GL_FRAGMENT_SHADER, source, "flashlight.fsh");
        if (fs == -1) { GL20.glDeleteShader(vs); return false; }
        program = MuzzleFlashEnvShader.link(vs, fs, "flashlight");
        GL20.glDeleteShader(vs); GL20.glDeleteShader(fs);
        if (program == -1) return false;
        vao = GL30.glGenVertexArrays(); vbo = GL15.glGenBuffers();
        int previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        GL30.glBindVertexArray(vao); GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[]{-1,-1,0,0,0,1,-1,0,1,0,-1,1,0,0,1,1,1,0,1,1}, GL15.GL_STATIC_DRAW);
        int pos = GL20.glGetAttribLocation(program,"Position"), uv = GL20.glGetAttribLocation(program,"UV0");
        GL20.glVertexAttribPointer(pos,3,GL11.GL_FLOAT,false,20,0); GL20.glEnableVertexAttribArray(pos);
        GL20.glVertexAttribPointer(uv,2,GL11.GL_FLOAT,false,20,12); GL20.glEnableVertexAttribArray(uv);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,previousBuffer); GL30.glBindVertexArray(previousVao);
        return true;
    }
    static boolean draw(TextureTarget world, Matrix4f projection, FlashlightLightBudget lights,
                        int limit, int samples, int handDepth, TextureTarget material) {
        if (world == null || lights.size() == 0 || !init()) return false;
        int prevProgram=GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), prevVao=GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST), blend=GL11.glIsEnabled(GL11.GL_BLEND);
        boolean stencil=GL11.glIsEnabled(GL11.GL_STENCIL_TEST), scissor=GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE);
        var colorMask=BufferUtils.createByteBuffer(4); GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK,colorMask);
        boolean mask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int srcRgb=GL11.glGetInteger(GL14Constants.SRC_RGB), dstRgb=GL11.glGetInteger(GL14Constants.DST_RGB);
        int srcAlpha=GL11.glGetInteger(GL14Constants.SRC_ALPHA), dstAlpha=GL11.glGetInteger(GL14Constants.DST_ALPHA);
        GL13.glActiveTexture(GL13.GL_TEXTURE0); int texture0=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL13.glActiveTexture(GL13.GL_TEXTURE1); int texture1=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL13.glActiveTexture(GL13.GL_TEXTURE2); int texture2=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int[] extraTextures = new int[3];
        for(int i=0;i<3;i++) { GL13.glActiveTexture(GL13.GL_TEXTURE3+i); extraTextures[i]=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D); }
        int eqRgb=GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_BLEND_EQUATION_RGB);
        int eqAlpha=GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_BLEND_EQUATION_ALPHA);
        try {
            GL11.glDisable(GL11.GL_STENCIL_TEST); GL11.glDisable(GL11.GL_SCISSOR_TEST);
            RenderSystem.disableCull(); RenderSystem.colorMask(true,true,true,true);
            RenderSystem.enableBlend();
            org.lwjgl.opengl.GL20.glBlendEquationSeparate(GL14Constants.ADD, GL14Constants.ADD);
            RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            RenderSystem.disableDepthTest(); RenderSystem.depthMask(false);
            GL20.glUseProgram(program);
            GL13.glActiveTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL11.GL_TEXTURE_2D,world.getDepthTextureId());
            GL20.glUniform1i(loc("DepthSampler"),0);
            GL13.glActiveTexture(GL13.GL_TEXTURE1); GL11.glBindTexture(GL11.GL_TEXTURE_2D,world.getColorTextureId());
            GL20.glUniform1i(loc("SceneSampler"),1);
            GL13.glActiveTexture(GL13.GL_TEXTURE2); GL11.glBindTexture(GL11.GL_TEXTURE_2D,handDepth);
            GL20.glUniform1i(loc("HandDepthSampler"),2);
            GL20.glUniform1i(loc("UseHandMask"),handDepth==0?0:1);
            MATRIX.clear(); INVERSE.set(projection).invert().get(MATRIX); GL20.glUniformMatrix4fv(loc("InverseProjection"),false,MATRIX);
            MATRIX.clear(); projection.get(MATRIX); GL20.glUniformMatrix4fv(loc("Projection"),false,MATRIX);
            int count = Math.min(lights.size(), limit);
            uploadBlockShadows(lights, count);
            GL13.glActiveTexture(GL13.GL_TEXTURE4); GL11.glBindTexture(GL11.GL_TEXTURE_2D, material==null?0:material.getColorTextureId());
            GL20.glUniform1i(loc("MaterialSampler"),4);
            GL13.glActiveTexture(GL13.GL_TEXTURE5); GL11.glBindTexture(GL11.GL_TEXTURE_2D, material==null?0:material.getDepthTextureId());
            GL20.glUniform1i(loc("MaterialDepthSampler"),5);
            GL20.glUniform1i(loc("UseMaterial"),material==null?0:1);
            GL20.glUniform1i(loc("LightCount"),count);
            GL20.glUniform1i(loc("ShadowSamples"),samples);
            for (int i=0;i<count;i++) {
                var light=lights.get(i); String suffix="["+i+"]";
                GL20.glUniform3f(loc("LightPosition"+suffix),light.position().x,light.position().y,light.position().z);
                GL20.glUniform3f(loc("LightDirection"+suffix),light.direction().x,light.direction().y,light.direction().z);
                GL20.glUniform1f(loc("Range"+suffix),light.range());
                GL20.glUniform1f(loc("Intensity"+suffix),light.intensity());
                GL20.glUniform2f(loc("ConeCos"+suffix),(float)Math.cos(Math.toRadians(light.outer())),(float)Math.cos(Math.toRadians(light.inner())));
                GL20.glUniform3f(loc("LightColor"+suffix),((light.color()>>16)&255)/255F,((light.color()>>8)&255)/255F,(light.color()&255)/255F);
                GL20.glUniform3f(loc("LightShape"+suffix),light.hotspot(),light.softness(),light.falloff());
            }
            boolean timing=beginTiming();
            GL30.glBindVertexArray(vao); GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP,0,4);
            if(timing) org.lwjgl.opengl.GL33.glEndQuery(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED);
        } finally {
            GL30.glBindVertexArray(prevVao); GL20.glUseProgram(prevProgram);
            GL13.glActiveTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture0);
            GL13.glActiveTexture(GL13.GL_TEXTURE1); GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture1);
            GL13.glActiveTexture(GL13.GL_TEXTURE2); GL11.glBindTexture(GL11.GL_TEXTURE_2D,texture2);
            for(int i=0;i<3;i++) { GL13.glActiveTexture(GL13.GL_TEXTURE3+i); GL11.glBindTexture(GL11.GL_TEXTURE_2D,extraTextures[i]); }
            GL13.glActiveTexture(active);
            org.lwjgl.opengl.GL20.glBlendEquationSeparate(eqRgb,eqAlpha);
            RenderSystem.blendFuncSeparate(srcRgb,dstRgb,srcAlpha,dstAlpha);
            if (!blend) RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            RenderSystem.depthMask(mask);
            if(stencil) GL11.glEnable(GL11.GL_STENCIL_TEST);
            if(scissor) GL11.glEnable(GL11.GL_SCISSOR_TEST);
            if(cull) RenderSystem.enableCull();
            RenderSystem.colorMask(colorMask.get(0)!=0,colorMask.get(1)!=0,colorMask.get(2)!=0,colorMask.get(3)!=0);
        }
        return true;
    }
    private static void uploadBlockShadows(FlashlightLightBudget lights, int count) {
        var maps=FlashlightBlockShadows.prepare(lights,count);
        int size=FlashlightBlockShadows.SIZE;
        boolean changed=blockShadowTexture==-1;
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
        var inverse=new org.joml.Quaternionf(camera.rotation()).conjugate();
        for(int i=0;i<count;i++) {
            var map=maps[i]; String suffix="["+i+"]";
            GL20.glUniform1i(loc("UseBlockShadow"+suffix),map==null?0:1);
            if(map==null) continue;
            if(UPLOADED_SHADOWS[i]!=map) {
                System.arraycopy(map.depth(),0,SHADOW_ATLAS,i*size*size,size*size);
                UPLOADED_SHADOWS[i]=map; changed=true;
            }
            var offset=map.origin().subtract(camera.getPosition());
            vector3fUniform("ShadowPosition"+suffix,new org.joml.Vector3f((float)offset.x,(float)offset.y,(float)offset.z).rotate(inverse));
            vector3fUniform("ShadowForward"+suffix,new org.joml.Vector3f(map.forward()).rotate(inverse));
            vector3fUniform("ShadowRight"+suffix,new org.joml.Vector3f(map.right()).rotate(inverse));
            vector3fUniform("ShadowUp"+suffix,new org.joml.Vector3f(map.up()).rotate(inverse));
            GL20.glUniform1f(loc("ShadowTangent"+suffix),map.tangent());
        }
        GL13.glActiveTexture(GL13.GL_TEXTURE3);
        if(changed) try(var ignored=new FlashlightPixelUnpackState()) {
        if(blockShadowTexture==-1) {
            blockShadowTexture=GL11.glGenTextures(); GL11.glBindTexture(GL11.GL_TEXTURE_2D,blockShadowTexture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D,0,GL30.GL_R32F,size,size*8,0,GL11.GL_RED,GL11.GL_FLOAT,(java.nio.FloatBuffer)null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MIN_FILTER,GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_MAG_FILTER,GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_S,org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D,GL11.GL_TEXTURE_WRAP_T,org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        } else GL11.glBindTexture(GL11.GL_TEXTURE_2D,blockShadowTexture);
        if(changed) GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D,0,0,0,size,size*8,GL11.GL_RED,GL11.GL_FLOAT,SHADOW_ATLAS);
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D,blockShadowTexture);
        GL20.glUniform1i(loc("BlockShadowSampler"),3);
    }
    private static void vector3fUniform(String name, org.joml.Vector3f value) {
        GL20.glUniform3f(loc(name),value.x,value.y,value.z);
    }
    private static final java.util.Map<String,Integer> LOCATIONS = new java.util.HashMap<>();
    private static int loc(String name) { return LOCATIONS.computeIfAbsent(name,key -> GL20.glGetUniformLocation(program,key)); }
    private static int timer=-1;
    private static boolean timerPending;
    private static long timingLogTime;
    private static boolean beginTiming() {
        if(!com.sgr792.gwo.config.GwoClientConfig.FLASHLIGHT_DIAGNOSTICS.get()) return false;
        if(timerPending) {
            if(org.lwjgl.opengl.GL33.glGetQueryObjecti(timer,org.lwjgl.opengl.GL33.GL_QUERY_RESULT_AVAILABLE)==0) return false;
            long ns=org.lwjgl.opengl.GL33.glGetQueryObjectui64(timer,org.lwjgl.opengl.GL33.GL_QUERY_RESULT);
            timerPending=false;
            if(System.nanoTime()-timingLogTime>5_000_000_000L) {
                timingLogTime=System.nanoTime();
                org.slf4j.LoggerFactory.getLogger(FlashlightShader.class).info("GWO flashlight GPU draw: {} ms",ns/1_000_000.0);
            }
        }
        // Do not interfere with another renderer's elapsed-time query.
        if(org.lwjgl.opengl.GL15.glGetQueryi(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED,org.lwjgl.opengl.GL15.GL_CURRENT_QUERY)!=0) return false;
        if(timer==-1) timer=org.lwjgl.opengl.GL15.glGenQueries();
        org.lwjgl.opengl.GL33.glBeginQuery(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED,timer);
        timerPending=true; return true;
    }
    static void reset() {
        if(blockShadowTexture!=-1) GL11.glDeleteTextures(blockShadowTexture);
        blockShadowTexture=-1; java.util.Arrays.fill(UPLOADED_SHADOWS,null); FlashlightBlockShadows.clear();
        if (program != -1) GL20.glDeleteProgram(program);
        if (vao != -1) GL30.glDeleteVertexArrays(vao);
        if (vbo != -1) GL15.glDeleteBuffers(vbo);
        if(timer!=-1) org.lwjgl.opengl.GL15.glDeleteQueries(timer);
        timer=-1;timerPending=false;LOCATIONS.clear();
        program=vao=vbo=-1; attempted=false;
    }
    private static final class GL14Constants {
        static final int ADD=0x8006;
        static final int SRC_RGB=0x80C9,DST_RGB=0x80C8,SRC_ALPHA=0x80CB,DST_ALPHA=0x80CA;
    }
}
