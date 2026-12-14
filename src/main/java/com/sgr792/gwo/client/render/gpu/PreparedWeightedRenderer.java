package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.*;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.compat.IrisCompat;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

/** Material-independent GPU deformation reused by opaque, translucent and shadow programs. */
final class PreparedWeightedRenderer {
    private static final Map<GltfModelCache.BakedGltfModel,PreparedWeightedModel> MODELS = new IdentityHashMap<>();
    private static final Set<GltfModelCache.BakedGltfModel> UNSUPPORTED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<Integer,Attributes> ATTRIBUTES = new HashMap<>();
    private static final FloatBuffer ROOT = BufferUtils.createFloatBuffer(32);
    private static final Matrix4f NORMAL = new Matrix4f();
    private static GpuSkinningPass skinning;
    private static boolean failed;
    private static int rootUbo;

    static void clearShaderBindings() {
        ATTRIBUTES.clear();
    }

    static void clear() {
        MODELS.values().forEach(PreparedWeightedModel::close);
        MODELS.clear(); UNSUPPORTED.clear(); ATTRIBUTES.clear();
        if (skinning != null) skinning.close();
        skinning = null; failed = false;
        if (rootUbo != 0) GL15.glDeleteBuffers(rootUbo);
        rootUbo = 0;

    }

    static boolean render(GltfModelCache.BakedGltfModel model, GunRenderContext context,
                          GltfRenderMaterial material, ResourceLocation texture, Predicate<String> selected,
                          Function<String,Matrix4f> globalPose, BiPredicate<String,String> hidden,
                          GwoRenderPass pass, boolean iris, ShaderInstance shader) {
        if (failed || UNSUPPORTED.contains(model) || Boolean.getBoolean("gwo.disablePreparedSkinning")) return false;
        Attributes attributes = ATTRIBUTES.computeIfAbsent(shader.getId(), Attributes::new);
        if (attributes.position < 0) return false;
        PreparedWeightedModel prepared;
        try {
            if (skinning == null) skinning = new GpuSkinningPass();
            prepared = MODELS.computeIfAbsent(model, PreparedWeightedModel::new);
        } catch (RuntimeException failure) {
            com.mojang.logging.LogUtils.getLogger().error("GPU pre-skin initialization failed; retaining weighted fallback", failure);
            if (skinning == null) failed = true; else UNSUPPORTED.add(model);
            return false;
        }
        boolean shadow = IrisCompat.isRenderingShadowPass();
        boolean boneProgram = attributes.block != GL31.GL_INVALID_INDEX;
        int oldVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int oldArray = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int oldUbo = GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING,7);
        int oldGeneric = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        BufferedGltfModelRenderer.invalidateBatchAdjacency();
        try {
            // Complete deformation before material setup, so the independent program never disturbs Iris.apply().
            for (var palette : prepared.palettes) {
                boolean needed = false;
                for (var mesh : prepared.meshes) if (mesh.palette == palette && selected.test(mesh.name)) { needed = true; break; }
                if (!needed) continue;

                    palette.update(context.stack(),globalPose,boneProgram ? null : context.poseStack().last().pose());

                boolean uploaded = false;
                for (var mesh : prepared.meshes) {
                    if (mesh.palette != palette || !selected.test(mesh.name)) continue;
                    mesh.updateVisibility(hidden);
                    if (mesh.count == 0) continue;
                    if (mesh.generation != palette.generation) {
                        if (!uploaded) {
                            skinning.upload(palette.data); uploaded = true;

                        }
                        skinning.skin(mesh.vao,mesh.source.size(),mesh.output);
                        mesh.generation = palette.generation;

                    }
                }
            }
            if (boneProgram) uploadRoot(context,attributes,shader.getId());
            draw(prepared,context,material,texture,selected,pass,iris,shadow,shader,attributes);
        } finally {
            GL30.glBindVertexArray(oldVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,oldArray);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER,7,oldUbo);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER,oldGeneric);
            BufferedGltfModelRenderer.invalidateBatchAdjacency();
        }
        return true;
    }

    private static void uploadRoot(GunRenderContext context,Attributes attributes,int program) {
        ROOT.clear();
        Matrix4f root = context.poseStack().last().pose();
        root.get(0,ROOT);
        NORMAL.identity();
        if (Math.abs(root.determinant()) > 1e-12F) NORMAL.set(root).invert().transpose();
        NORMAL.m03(0).m13(0).m23(0).m30(context.packedLight() & 65535)
                .m31((context.packedLight() >>> 16) & 65535).m32(1).m33(0).get(16,ROOT);
        if (rootUbo == 0) {
            rootUbo = GL15.glGenBuffers();
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER,rootUbo);
            GL15.glBufferData(GL31.GL_UNIFORM_BUFFER,256L*128,GL15.GL_STREAM_DRAW);
        }
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER,rootUbo);
        GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER,0,ROOT);
        GL31.glUniformBlockBinding(program,attributes.block,7);
        GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER,7,rootUbo);

    }

    private static void draw(PreparedWeightedModel prepared,GunRenderContext context,GltfRenderMaterial material,
                             ResourceLocation texture,Predicate<String> selected,GwoRenderPass pass,boolean iris,
                             boolean shadow,ShaderInstance shader,Attributes attributes) {
        RenderType type = material.transparent() ? RenderType.entityTranslucent(texture) : RenderType.entityCutout(texture);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean write = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        var previousLight = org.lwjgl.system.MemoryStack.stackPush();
        var lightValue = previousLight.mallocInt(4);
        if (attributes.light >= 0) GL30.glGetVertexAttribIiv(attributes.light,GL20.GL_CURRENT_VERTEX_ATTRIB,lightValue);
        IrisTransparentBlendState.Scope blend = null;
        type.setupRenderState();
        try {
            RenderSystem.depthMask(material.depthWrite());
            if (material.depthTest()) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (material.doubleSided()) RenderSystem.disableCull();
            if (PbrBindingPolicy.usesShaderPackMaterial(pass,iris)) PbrTextureBinder.bindTrackedMaterial(material,texture);
            else for (int unit : new int[]{0,1,3,4,5,6}) RenderSystem.setShaderTexture(unit,material.textureOrDefault(unit,texture));
            var projection = RenderSystem.getProjectionMatrix();
            if (shadow) projection = IrisCompat.shadowProjectionMatrix(projection);
            shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES,RenderSystem.getModelViewMatrix(),projection,Minecraft.getInstance().getWindow());
            shader.apply();

            attributes.set("GwoUseSkinning",0);
            attributes.set("GwoUseWeaponRoot",0);
            attributes.set("GwoBoneBase",0);
            attributes.set("GwoUseInstanceBoneSlot",0);
            attributes.set("GwoDoTransformOverride",attributes.block != GL31.GL_INVALID_INDEX ? 1 : 0);
            GltfMaterialUniformUploader.upload(shader,material,1,false);
            if (PbrBindingPolicy.usesExtendedTargets(pass,iris,shadow)) IrisExtendRT.setUpDrawBuffers();
            if (PbrBindingPolicy.usesTransparentBlend(material,pass,iris,shadow)
                    && TransparencyPolicy.usesNeutralIrisPbr(true,material.opticalSurface())) {
                IrisCompat.bindNeutralPbrTextures();
                blend = IrisTransparentBlendState.begin(context.firstPerson());
            }
            if (blend == null && PbrBindingPolicy.usesExtendedTargets(pass,iris,shadow)) {
                blend = IrisTransparentBlendState.beginEmissionOnly(material.transparent());
            }
            for (var mesh : prepared.meshes) {
                if (!selected.test(mesh.name) || mesh.count == 0) continue;
                mesh.bindOutput(attributes.position,attributes.normal,attributes.tangent);
                if (attributes.light >= 0) {
                    GL20.glDisableVertexAttribArray(attributes.light);
                    GL30.glVertexAttribI2i(attributes.light,context.packedLight() & 65535,context.packedLight() >>> 16);
                }
                GL11.glDrawElements(GL11.GL_TRIANGLES,mesh.count,GL11.GL_UNSIGNED_INT,0L);

            }
        } finally {
            if (blend != null) blend.close();
            attributes.set("GwoDoTransformOverride",0);
            shader.clear();
            VertexBuffer.unbind();
            type.clearRenderState();
            RenderSystem.depthMask(write);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (attributes.light >= 0) GL30.glVertexAttribI4iv(attributes.light,lightValue);
            previousLight.close();
        }
    }

    private static final class Attributes {
        final int position,normal,tangent,light,block,program;
        final Map<String,Integer> uniforms = new HashMap<>();
        Attributes(int program) {
            this.program=program;
            position=find("Position","iris_Position","vaPosition");
            normal=find("Normal","iris_Normal","vaNormal");
            tangent=find("at_tangent","iris_Tangent");
            light=find("UV2","iris_UV2","vaUV2");
            block=GL31.glGetUniformBlockIndex(program,"GwoBoneUBO");
        }
        int find(String... names) {
            for (String name : names) { int location=GL20.glGetAttribLocation(program,name); if(location>=0)return location; }
            return -1;
        }
        void set(String name,int value) {
            int location=uniforms.computeIfAbsent(name,key->GL20.glGetUniformLocation(program,key));
            if(location>=0)GL20.glUniform1i(location,value);
        }
    }
}
