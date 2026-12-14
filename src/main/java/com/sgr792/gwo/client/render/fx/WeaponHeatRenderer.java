package com.sgr792.gwo.client.render.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sgr792.gwo.client.render.GwoRenderTypes;
import com.sgr792.gwo.client.render.context.GunRenderContext;
import com.sgr792.gwo.compat.IrisCompat;
import com.sgr792.gwo.item.GunData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3d;
import org.joml.Quaternionf;
import java.util.*;

/** Short world-space vent trails; dedicated shader avoids Iris material framebuffer redirects. */
public final class WeaponHeatRenderer {
    private record Key(UUID owner,String gun,boolean firstPerson) {}
    private static final LinkedHashMap<Key,HeatParticleTrail> TRAILS=new LinkedHashMap<>(16,.75F,true);
    private static final ByteBufferBuilder BUFFER=new ByteBufferBuilder(32768);
    private static Object level;
    private static boolean firstPerson;
    private WeaponHeatRenderer() {}
    public static void clear() { TRAILS.clear();level=null; }
    public static void render(GunRenderContext context,Matrix4f gunPose,UUID owner) {
        if(IrisCompat.isRenderingShadowPass() || owner==null || context.poseSampler()==null) return;
        var mc=Minecraft.getInstance();
        boolean view=mc.options.getCameraType().isFirstPerson();
        if(level!=mc.level || view!=firstPerson) { TRAILS.clear();level=mc.level;firstPerson=view; }
        var config=context.definition().energyEffects().heat();
        if(mc.level==null || !config.enabled())return;
        float heat=WeaponHeatEffects.heat(context,owner);
        double now=(mc.level.getGameTime()+context.partialTick())/20.0;
        var camera=mc.gameRenderer.getMainCamera();var cameraPosition=camera.getPosition();
        Quaternionf toWorld=new Quaternionf(camera.rotation()),toView=new Quaternionf(toWorld).conjugate();
        Matrix4f viewGun=new Matrix4f(RenderSystem.getModelViewMatrix()).mul(gunPose);
        if(!context.firstPerson() && viewGun.getTranslation(new Vector3f()).lengthSquared()>24*24)return;
        var origins=new ArrayList<Vector3d>();var outward=new ArrayList<Vector3f>();
        Vector3f gunUp=viewGun.transformDirection(new Vector3f(0,1,0)).normalize();
        Vector3f gunSide=viewGun.transformDirection(new Vector3f(0,0,1)).normalize();
        int index=0;
        for(String anchor:config.anchors()) {
            var status=context.poseSampler().status(anchor);
            if(status!=null && !status.visible())continue;
            if(!context.poseSampler().hasBone(anchor))continue;
            Matrix4f marker=status==null ? context.poseSampler().global(anchor) : status.global();
            Vector3f vent=new Matrix4f(viewGun).mul(marker).getTranslation(new Vector3f());
            // Start just outside the vent housing, then move away from the receiver.
            Vector3f normal=new Vector3f(gunUp).mul(.85F).add(new Vector3f(gunSide).mul((index++%2==0 ? -1:1)*.5F)).normalize();
            vent.fma(.04F,normal).rotate(toWorld);
            origins.add(new Vector3d(cameraPosition.x+vent.x,cameraPosition.y+vent.y,cameraPosition.z+vent.z));
            outward.add(normal.rotate(toWorld));
        }
        var key=new Key(owner,GunData.identityId(context.stack()),context.firstPerson());
        var trail=TRAILS.computeIfAbsent(key,k->new HeatParticleTrail());
        while(TRAILS.size()>32)TRAILS.remove(TRAILS.keySet().iterator().next());
        trail.update(now,heat,origins,outward,config.smokeSize());
        if(trail.particles.isEmpty())return;
        var particles=new ArrayList<>(trail.particles);
        particles.sort(Comparator.comparingDouble((HeatParticleTrail.Particle p)->p.position(now)
                .distanceSquared(cameraPosition.x,cameraPosition.y,cameraPosition.z)).reversed());
        var buffers=MultiBufferSource.immediate(BUFFER);
        java.nio.ByteBuffer previousMask=org.lwjgl.BufferUtils.createByteBuffer(4);
        org.lwjgl.opengl.GL11.glGetBooleanv(org.lwjgl.opengl.GL11.GL_COLOR_WRITEMASK,previousMask);
        RenderSystem.colorMask(true,true,true,true);
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity();RenderSystem.applyModelViewMatrix();
        try(var capture=IrisLaserLayer.begin()) {
            // Do not fall back into an Iris-owned entity target if depth capture is unavailable.
            if(IrisCompat.isShaderPackInUse() && capture==null) {
                return;
            }
            for(var p:particles) {
                var pos=p.position(now).sub(cameraPosition.x,cameraPosition.y,cameraPosition.z);
                var center=new Vector3f((float)pos.x,(float)pos.y,(float)pos.z).rotate(toView);
                org.joml.Vector4f clip=new org.joml.Vector4f(center,1F).mul(RenderSystem.getProjectionMatrix());
                if(clip.w<=0F)continue;
                float age=(float)((now-p.born())/p.life());
                    var sink=buffers.getBuffer(GwoRenderTypes.WEAPON_HEAT_SMOKE);
                    int frame=java.lang.Math.min(63,(int)((now-p.born())*28));float u=(frame%8)/8F,v=(frame/8)/8F;
                    float radius=p.size()*(.65F+age*.8F);
                    int light=java.lang.Math.max((context.packedLight()>>4)&15,(context.packedLight()>>20)&15);
                    float shade=.6F+.35F*light/15F;
                    quad(sink,center,radius,radius*1.25F,p.rotation()+age*.18F,u,v,u+.125F,v+.125F,
                            shade,shade,shade,p.alpha(now));
            }
            buffers.endBatch();
        } finally {
            RenderSystem.getModelViewStack().popMatrix();RenderSystem.applyModelViewMatrix();
            RenderSystem.colorMask(previousMask.get(0)!=0,previousMask.get(1)!=0,previousMask.get(2)!=0,previousMask.get(3)!=0);
        }
    }
    private static void quad(VertexConsumer out,Vector3f p,float x,float y,float angle,
                             float u0,float v0,float u1,float v1,float r,float g,float b,float a) {
        Matrix4f m=new Matrix4f().translation(p).rotateZ(angle);
        out.addVertex(m,-x,-y,0).setColor(r,g,b,a).setUv(u0,v1).setUv2(240,240);
        out.addVertex(m,x,-y,0).setColor(r,g,b,a).setUv(u1,v1).setUv2(240,240);
        out.addVertex(m,x,y,0).setColor(r,g,b,a).setUv(u1,v0).setUv2(240,240);
        out.addVertex(m,-x,y,0).setColor(r,g,b,a).setUv(u0,v0).setUv2(240,240);
    }
}
