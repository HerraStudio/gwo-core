package com.sgr792.gwo.client.render.gpu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.function.Predicate;
import com.sgr792.gwo.client.GltfModelCache;
import com.sgr792.gwo.client.render.GwoRenderPass;
import com.sgr792.gwo.client.render.IrisExtendRT;
import com.sgr792.gwo.client.render.context.*;
import com.sgr792.gwo.compat.IrisCompat;
import com.sgr792.gwo.mixin.VertexBufferAccessor;
import java.nio.FloatBuffer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.*;

/** Static geometry/weights shared by every instance; only the used joint palette changes. */
public final class WeightedGltfMeshRenderer {

    private static final Map<GltfModelCache.BakedGltfModel, List<Mesh>> CACHE = new IdentityHashMap<>();
    private static final Map<GltfModelCache.BakedGltfModel, Set<String>> DEFORMING = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final FloatBuffer PALETTE = BufferUtils.createFloatBuffer(256 * 32);
    private static final Map<Integer, Map<String,Integer>> LOCATIONS = new HashMap<>();
    private static int ubo;
    private static boolean irisLayout;
    private WeightedGltfMeshRenderer() {}

    static void clearShaderBindings() {
        LOCATIONS.clear();
        PreparedWeightedRenderer.clearShaderBindings();
    }

    public static void clear() {
        if (!RenderSystem.isOnRenderThread()) { RenderSystem.recordRenderCall(WeightedGltfMeshRenderer::clear); return; }
        CACHE.values().forEach(list -> list.forEach(Mesh::close));
        CACHE.clear();
        PreparedWeightedRenderer.clear();
        DEFORMING.clear();
        LOCATIONS.clear();
        if (ubo != 0) GL15.glDeleteBuffers(ubo);
        ubo = 0;
    }

    public static boolean hasOpaque(GunRenderContext context) {
        for (String name : deformingMeshes(context.model())) {
            if (com.sgr792.gwo.client.arm.SkinnedPlayerArmRenderer.isArmMesh(name)) continue;
            if (!context.visualState().transparent(name, name)) return true;
        }
        return false;
    }

    public static boolean renderOpaque(GunRenderContext context, GltfRenderMaterial material,
                                       Predicate<String> hiddenBone) {
        Set<String> names = new HashSet<>(deformingMeshes(context.model()));
        names.removeIf(com.sgr792.gwo.client.arm.SkinnedPlayerArmRenderer::isArmMesh);
        names.removeIf(name -> context.visualState().transparent(name, name));
        if (names.isEmpty()) return true;
        var selection = new GunVisualState.TransparentEntry(List.of(), material,
                material.forShaderPack(false), Set.copyOf(names), true);
        return render(context, selection, hiddenBone);
    }

    public static Set<String> deformingMeshes(GltfModelCache.BakedGltfModel model) {
        if(!model.nativeDeformingMeshes().isEmpty())return model.nativeDeformingMeshes();
        return DEFORMING.computeIfAbsent(model, key -> key.nodeMeshes().stream()
                .filter(WeightedGltfMeshRenderer::deforms)
                .map(GltfModelCache.NodeMesh::nodeName)
                .collect(java.util.stream.Collectors.toUnmodifiableSet()));
    }

    public static boolean render(GunRenderContext context, GunVisualState.TransparentEntry entry,
                                 Predicate<String> hiddenBone) {
        return renderMeshes(context.model(), context, entry.material(true), context.texture(),
                name -> entry.matches(name, name) && !com.sgr792.gwo.client.arm.SkinnedPlayerArmRenderer.isArmMesh(name),
                context.poseSampler()::global, (bone, mesh) -> hiddenBone.test(bone),
                BufferedGltfModelRenderer.renderPass() == GwoRenderPass.MODIFY_SCREEN);
    }

    public static boolean renderMeshes(GltfModelCache.BakedGltfModel model, GunRenderContext context,
                                       GltfRenderMaterial authored, net.minecraft.resources.ResourceLocation texture,
                                       Predicate<String> selected,
                                       java.util.function.Function<String, Matrix4f> globalPose,
                                       java.util.function.BiPredicate<String, String> hiddenBone, boolean modifyScreen) {

            return renderMeshesInternal(model, context, authored, texture, selected, globalPose, hiddenBone, modifyScreen);

    }

    private static boolean renderMeshesInternal(GltfModelCache.BakedGltfModel model, GunRenderContext context,
                                       GltfRenderMaterial authored, net.minecraft.resources.ResourceLocation texture,
                                       Predicate<String> selected,
                                       java.util.function.Function<String, Matrix4f> globalPose,
                                       java.util.function.BiPredicate<String, String> hiddenBone, boolean modifyScreen) {
        if (deformingMeshes(model).stream().noneMatch(selected)) return true;
        boolean iris = IrisCompat.isShaderPackInUse();
        if (irisLayout != iris) { clear(); irisLayout = iris; }
        var pass = modifyScreen ? GwoRenderPass.MODIFY_SCREEN : context.firstPerson() ? GwoRenderPass.FIRST_PERSON
                : context.displayContext() == net.minecraft.world.item.ItemDisplayContext.GUI ? GwoRenderPass.GUI_ITEM : GwoRenderPass.WORLD_ITEM;
        var material = PbrBindingPolicy.route(authored, iris);
        ShaderInstance shader = GltfShaderResolver.resolve(material, pass, iris);
        if (shader == null) {

            return renderCpu(model, context, material, texture, selected, globalPose, hiddenBone);
        }
        int program = shader.getId();
        if (!model.hasNativeWeightedDrawable() && PreparedWeightedRenderer.render(model, context, material, texture, selected, globalPose,
                hiddenBone, pass, iris, shader)) return true;
        int jointsAttribute = location(program, "GwoSkinJoints", true);
        int weightsAttribute = location(program, "GwoSkinWeights", true);
        int enabled = location(program, "GwoUseSkinning", false);
        int block = LOCATIONS.computeIfAbsent(program, key -> new HashMap<>()).computeIfAbsent("block", key -> GL31.glGetUniformBlockIndex(program, "GwoBoneUBO"));
        if (jointsAttribute < 0 || weightsAttribute < 0 || enabled < 0 || block == GL31.GL_INVALID_INDEX) {

            return renderCpu(model, context, material, texture, selected, globalPose, hiddenBone);
        }
        List<Mesh> meshes = CACHE.computeIfAbsent(model, WeightedGltfMeshRenderer::upload);
        if (meshes == null) return renderCpu(model, context, material, texture, selected, globalPose, hiddenBone);
        // The caller has already drained the DIRECT interval. Never enter its legacy queue.
        BufferedGltfModelRenderer.invalidateBatchAdjacency();
        int previousUbo = GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING, 7);
        int previousBuffer = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);
        int previousArray = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        RenderType type = material.transparent() ? RenderType.entityTranslucent(texture)
                : RenderType.entityCutout(texture);
        boolean previousCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean previousDepthWrite = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        boolean previousDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        type.setupRenderState();
        RenderSystem.depthMask(material.depthWrite());
        if (material.depthTest()) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        if (material.doubleSided()) RenderSystem.disableCull();
        try {
            if (PbrBindingPolicy.usesShaderPackMaterial(pass, iris)) PbrTextureBinder.bindTrackedMaterial(material, texture);
            else for (int unit : new int[]{0,1,3,4,5,6})
                RenderSystem.setShaderTexture(unit, material.textureOrDefault(unit, texture));
            if (ubo == 0) {
                ubo = GL15.glGenBuffers();
                GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, ubo);
                GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, 256L * 128, GL15.GL_STREAM_DRAW);
            }
            GL31.glUniformBlockBinding(program, block, 7);
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, 7, ubo);
            for (Mesh mesh : meshes) {
                if (!selected.test(mesh.name)) continue;

                PALETTE.clear();
                boolean anyVisible = false;
                byte[] nativeVisibility=mesh.nativeDrawable==null?null:new byte[mesh.joints.length];
                int visibilitySlot=0;
                for (int joint : mesh.joints) {
                    String name = mesh.skin.joints().get(joint);
                    boolean visible = !hiddenBone.test(name, mesh.name);
                    anyVisible |= visible;
                    if(nativeVisibility!=null)nativeVisibility[visibilitySlot++]=(byte)(visible?1:0);
                    Matrix4f global = globalPose.apply(name);
                    Matrix4f transform = new Matrix4f(context.poseStack().last().pose()).mul(global)
                            .mul(mesh.skin.inverseBindMatrices().get(joint));
                    Matrix4f normal = Math.abs(transform.determinant()) > 1e-12F ? new Matrix4f(transform).invert().transpose() : new Matrix4f();
                    normal.m03(0).m13(0).m23(0).m30(context.packedLight() & 65535)
                            .m31((context.packedLight() >>> 16) & 65535).m32(visible ? 1 : 0).m33(0);
                    int offset = PALETTE.position(); transform.get(offset, PALETTE); normal.get(offset+16, PALETTE);
                    PALETTE.position(offset+32);
                }
                if (!anyVisible) continue;
                PALETTE.flip();
                GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER,ubo);
                GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER,0,PALETTE);

                if(mesh.nativeDrawable==null) {
                mesh.vertices.bind();
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,mesh.weights);
                GL20.glEnableVertexAttribArray(jointsAttribute);
                GL20.glEnableVertexAttribArray(weightsAttribute);
                GL20.glVertexAttribPointer(jointsAttribute,4,GL11.GL_FLOAT,false,32,0L);
                GL20.glVertexAttribPointer(weightsAttribute,4,GL11.GL_FLOAT,false,32,16L);
                }
                IrisTransparentBlendState.Scope transparentBlend = null;
                try {
                    var accessor = (VertexBufferAccessor) mesh.vertices;
                    var projection = RenderSystem.getProjectionMatrix();
                    if (IrisCompat.isRenderingShadowPass()) projection = IrisCompat.shadowProjectionMatrix(projection);
                    shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES,RenderSystem.getModelViewMatrix(),projection,
                            Minecraft.getInstance().getWindow());
                    shader.apply();
                    setInt(program,"GwoUseWeaponRoot",0);
                    setInt(program,"GwoBoneBase",0);
                    setInt(program,"GwoUseInstanceBoneSlot",0);
                    setInt(program,"GwoDoTransformOverride",1);
                    GL20.glUniform1i(enabled,1);
                    GltfMaterialUniformUploader.upload(shader,material,1,false);
                    if (PbrBindingPolicy.usesExtendedTargets(pass,iris,IrisCompat.isRenderingShadowPass())) IrisExtendRT.setUpDrawBuffers();
                    // ExtendedShader.apply() resets blend state and PBR samplers. Restore the
                    // transparent contract only after Iris selects its framebuffer/draw buffers.
                    if (PbrBindingPolicy.usesTransparentBlend(material, pass, iris,
                            IrisCompat.isRenderingShadowPass())) {
                        if (TransparencyPolicy.usesNeutralIrisPbr(true, material.opticalSurface())) {
                            IrisCompat.bindNeutralPbrTextures();
                            transparentBlend = IrisTransparentBlendState.begin(context.firstPerson());
                        }
                    }
                    if (transparentBlend == null && PbrBindingPolicy.usesExtendedTargets(pass,iris,IrisCompat.isRenderingShadowPass())) {
                        transparentBlend = IrisTransparentBlendState.beginEmissionOnly(material.transparent());
                    }
                    if(mesh.nativeDrawable!=null) {
                        try{com.sgr792.gwo.compat.IrisCompat.drawNative(mesh.nativeDrawable,mesh.nativeSegment,nativeVisibility);}
                        catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}
                    } else GL11.glDrawElements(GL11.GL_TRIANGLES,mesh.count,accessor.gwo$getIndexType().asGLType,0L);

                } finally {
                    if (transparentBlend != null) transparentBlend.close();
                    GL20.glUniform1i(enabled,0);
                    setInt(program,"GwoDoTransformOverride",0);
                    shader.clear();
                    if(mesh.nativeDrawable==null) {
                        GL20.glDisableVertexAttribArray(jointsAttribute);
                        GL20.glDisableVertexAttribArray(weightsAttribute);
                    }
                }
            }
        } finally {
            VertexBuffer.unbind();
            type.clearRenderState();
            RenderSystem.depthMask(previousDepthWrite);
            if (previousDepthTest) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (previousCull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            GL30.glBindBufferBase(GL31.GL_UNIFORM_BUFFER,7,previousUbo);
            GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER,previousBuffer);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,previousArray);
            BufferedGltfModelRenderer.invalidateBatchAdjacency();
        }
        return true;
    }

    /** Preserve weighted geometry when an optional shader (notably Iris shadows) has no skin inputs. */
    private static boolean renderCpu(GltfModelCache.BakedGltfModel model, GunRenderContext context,
                                     GltfRenderMaterial material, net.minecraft.resources.ResourceLocation texture,
                                     Predicate<String> selected,
                                     java.util.function.Function<String, Matrix4f> globalPose,
                                     java.util.function.BiPredicate<String, String> hiddenBone) {

            return renderCpuInternal(model,context,material,texture,selected,globalPose,hiddenBone);

    }

    private static boolean renderCpuInternal(GltfModelCache.BakedGltfModel model, GunRenderContext context,
                                     GltfRenderMaterial material, net.minecraft.resources.ResourceLocation texture,
                                     Predicate<String> selected,
                                     java.util.function.Function<String, Matrix4f> globalPose,
                                     java.util.function.BiPredicate<String, String> hiddenBone) {
        if(model.hasNativeWeightedDrawable())throw new IllegalStateException("Native weighted shader unavailable; CPU geometry fallback is prohibited");

        var type = material.transparent() ? RenderType.entityTranslucent(texture)
                : material.doubleSided() ? RenderType.entityCutoutNoCull(texture) : RenderType.entityCutout(texture);
        BufferedGltfModelRenderer.invalidateBatchAdjacency();
        var consumer = context.buffers().getBuffer(type);
        for (var mesh : model.nodeMeshes()) {
            if (!deforms(mesh) || !selected.test(mesh.nodeName())) continue;
            var skin = model.skin(mesh.skinIndex());
            if (skin == null) continue;
            Matrix4f[] matrices = new Matrix4f[skin.joints().size()];
            boolean[] hidden = new boolean[matrices.length];
            for (int i = 0; i < matrices.length; i++) {
                String name = skin.joints().get(i);
                matrices[i] = new Matrix4f(globalPose.apply(name)).mul(skin.inverseBindMatrices().get(i));
                hidden[i] = hiddenBone.test(name, mesh.nodeName());
            }
            Map<GltfModelCache.Vertex, GltfModelCache.Vertex> transformed = new IdentityHashMap<>();
            int alpha = Math.round(material.alpha() * 255);
            for (var triangle : mesh.triangles()) {
                if (hidden(triangle.a(), hidden) || hidden(triangle.b(), hidden) || hidden(triangle.c(), hidden)) continue;
                for (var vertex : List.of(triangle.a(), triangle.b(), triangle.c(), triangle.c())) {
                    var result = transformed.computeIfAbsent(vertex,
                            value -> com.sgr792.gwo.client.DeformableModuleRenderer.skin(value, matrices));
                    GltfCpuTriangleRenderer.emit(consumer, context.poseStack().last(), result,
                            context.packedLight(), context.packedOverlay(), 255, 255, 255, alpha);
                }
            }
        }
        if (context.buffers() instanceof net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers) buffers.endBatch(type);
        BufferedGltfModelRenderer.invalidateBatchAdjacency();
        return true;
    }

    private static boolean hidden(GltfModelCache.Vertex vertex, boolean[] hidden) {
        for (int i = 0; i < vertex.weights().length; i++) {
            int joint = vertex.joints()[i];
            if (vertex.weights()[i] > 0 && joint >= 0 && joint < hidden.length && hidden[joint]) return true;
        }
        return false;
    }

    public static boolean deforms(GltfModelCache.NodeMesh mesh) {
        if (mesh.skinIndex() < 0) return false;
        for (var triangle : mesh.triangles()) {
            int a = rigidJoint(triangle.a()), b = rigidJoint(triangle.b()), c = rigidJoint(triangle.c());
            if (a == -2 || b == -2 || c == -2 || a != b || b != c) return true;
        }
        return false;
    }

    /** -1 is unweighted, -2 requires blending; dominant-joint metadata is not authoritative. */
    private static int rigidJoint(GltfModelCache.Vertex vertex) {
        int joint = -1;
        for (int i = 0; i < vertex.weights().length; i++) {
            if (vertex.weights()[i] <= 0) continue;
            if (joint >= 0 && joint != vertex.joints()[i]) return -2;
            joint = vertex.joints()[i];
        }
        return joint;
    }

    public static boolean deforms(GltfModelCache.BakedGltfModel model, String meshName) {
        return deformingMeshes(model).contains(meshName);
    }

    private static int location(int shader, String name, boolean attribute) {
        return LOCATIONS.computeIfAbsent(shader, key -> new HashMap<>()).computeIfAbsent(name,
                key -> attribute ? GL20.glGetAttribLocation(shader,name) : GL20.glGetUniformLocation(shader,name));
    }

    private static void setInt(int shader,String name,int value) {
        int location=location(shader,name,false);
        if(location>=0) GL20.glUniform1i(location,value);
    }

    private static List<Mesh> upload(GltfModelCache.BakedGltfModel model) {
        if(model.hasNativeWeightedDrawable())return uploadNative(model);
        List<Mesh> result=new ArrayList<>();
        for(var mesh:model.nodeMeshes()) {
            if(!deforms(mesh)) continue;
            var skin=model.skin(mesh.skinIndex());
            LinkedHashMap<Integer,Integer> palette=new LinkedHashMap<>();
            for(var triangle:mesh.triangles()) for(var vertex:List.of(triangle.a(),triangle.b(),triangle.c()))
                for(int i=0;i<4;i++) if(vertex.weights()[i]>0) palette.computeIfAbsent(vertex.joints()[i],key->palette.size());
            if(palette.size()>256) { result.forEach(Mesh::close); return null; }
            int count=mesh.triangles().size()*3;
            FloatBuffer weights=BufferUtils.createFloatBuffer(count*8);
            VertexBuffer vertices=new VertexBuffer(VertexBuffer.Usage.STATIC);
            try(ByteBufferBuilder bytes=new ByteBufferBuilder(count*DefaultVertexFormat.NEW_ENTITY.getVertexSize())) {
                BufferBuilder builder=new BufferBuilder(bytes,VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.NEW_ENTITY);
                for(var triangle:mesh.triangles()) for(var vertex:List.of(triangle.a(),triangle.b(),triangle.c())) {
                    builder.addVertex(vertex.position().x,vertex.position().y,vertex.position().z)
                            .setColor(255,255,255,255).setUv(vertex.uv().x,vertex.uv().y)
                            .setOverlay(0).setLight(0).setNormal(vertex.normal().x,vertex.normal().y,vertex.normal().z);
                    for(int i=0;i<4;i++) weights.put(palette.getOrDefault(vertex.joints()[i],0));
                    for(int i=0;i<4;i++) weights.put(vertex.weights()[i]);
                }
                vertices.bind(); vertices.upload(builder.buildOrThrow()); VertexBuffer.unbind();
            }
            weights.flip();
            int old=GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            int buffer=GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,buffer);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER,weights,GL15.GL_STATIC_DRAW);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER,old);
            result.add(new Mesh(mesh.nodeName(),skin,palette.keySet().stream().mapToInt(Integer::intValue).toArray(),vertices,buffer,count,null,-1));
        }
        return List.copyOf(result);
    }

    private static List<Mesh> uploadNative(GltfModelCache.BakedGltfModel model) {
        var drawable=model.openNativeWeightedDrawable();
        try {
            List<Mesh> result=new ArrayList<>();Set<String> names=new HashSet<>();
            for(int slot=0;slot<drawable.segments().size();slot++) {
                var segment=drawable.segments().get(slot);var skin=model.skin(segment.boneId());
                if(skin==null||segment.joints().isEmpty()||!deformingMeshes(model).contains(segment.meshName())||!names.add(segment.meshName()))
                    throw new IllegalArgumentException("Native weighted routing mismatch");
                for(int joint:segment.joints())if(joint<0||joint>=skin.joints().size())throw new IllegalArgumentException("Native skin joint mismatch");
                var node=model.nodeMeshes().stream().filter(m->m.nodeName().equals(segment.meshName())).findFirst().orElseThrow();
                if(node.skinIndex()!=segment.boneId())throw new IllegalArgumentException("Native mesh skin mismatch");
                result.add(new Mesh(segment.meshName(),skin,segment.joints().stream().mapToInt(Integer::intValue).toArray(),
                        null,0,segment.vertexCount(),drawable,slot));
            }
            if(!names.equals(deformingMeshes(model)))throw new IllegalArgumentException("Incomplete native weighted meshes");
            return List.copyOf(result);
        } catch(RuntimeException|Error failure) {
            try{drawable.close();}catch(java.io.IOException cleanup){failure.addSuppressed(cleanup);}throw failure;
        }
    }

    private record Mesh(String name,GltfModelCache.Skin skin,int[] joints,VertexBuffer vertices,int weights,int count,
                        com.sgr792.gwo.media.RuntimeDrawable nativeDrawable,int nativeSegment) {
        void close() {
            if(nativeDrawable!=null) {try{nativeDrawable.close();}catch(java.io.IOException failure){throw new java.io.UncheckedIOException(failure);}}
            else {vertices.close();GL15.glDeleteBuffers(weights);}
        }
    }
}
