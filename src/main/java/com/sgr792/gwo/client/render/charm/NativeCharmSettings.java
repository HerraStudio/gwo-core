package com.sgr792.gwo.client.render.charm;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.joml.Vector3f;

/** Public tuning only; chain rest transforms are resolved inside the signed native model. */
final class NativeCharmSettings {
    private NativeCharmSettings() {}
    static byte[] encode(CharmPhysicsSettings settings) throws IOException {
        if (settings.bones().isEmpty() || settings.bones().size() > 64 || settings.colliders().size() > 128
                || settings.collisionProbes().size() > 128) throw new IOException("Charm configuration exceeds budget");
        var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
        out.writeInt(0x47574348); out.writeInt(1); text(out, settings.rootBone());
        out.writeInt(settings.bones().size()); for (String bone : settings.bones()) text(out, bone);
        for (float value : new float[]{settings.gravity(),settings.velocityDamping(),settings.linearInertia(),
                settings.angularInertia(),(float)Math.toRadians(settings.maxAngleDegrees()),settings.distanceCompliance(),
                settings.bendCompliance(),settings.terminalMass(),settings.collisionFriction(),settings.collisionRestitution(),settings.resetDistance()}) out.writeFloat(value);
        for (int i=0;i<settings.bones().size();i++) out.writeFloat(settings.collisionRadius(i));
        out.writeInt(settings.colliders().size());
        for (var collider : settings.colliders()) {
            if (collider instanceof CharmPhysicsSettings.Plane plane) {out.writeInt(0);vector(out,plane.point());vector(out,plane.normal());out.writeFloat(0);}
            else if (collider instanceof CharmPhysicsSettings.Sphere sphere) {out.writeInt(1);vector(out,sphere.center());vector(out,new Vector3f());out.writeFloat(sphere.radius());}
            else if (collider instanceof CharmPhysicsSettings.Capsule capsule) {out.writeInt(2);vector(out,capsule.from());vector(out,capsule.to());out.writeFloat(capsule.radius());}
            else if (collider instanceof CharmPhysicsSettings.Box box) {out.writeInt(3);vector(out,box.min());vector(out,box.max());out.writeFloat(0);}
            else throw new IOException("Unknown charm collider");
        }
        out.writeInt(settings.collisionProbes().size());
        for (var probe : settings.collisionProbes()) {int index=settings.bones().indexOf(probe.bone());if(index<0)throw new IOException("Unknown charm probe bone");out.writeInt(index);vector(out,probe.offset());out.writeFloat(probe.radius());}
        if (bytes.size()>65536)throw new IOException("Charm settings exceed byte budget");
        return bytes.toByteArray();
    }
    private static void vector(DataOutputStream out,Vector3f v)throws IOException{out.writeFloat(v.x);out.writeFloat(v.y);out.writeFloat(v.z);}
    private static void text(DataOutputStream out,String name)throws IOException{
        byte[] bytes=name.getBytes(StandardCharsets.UTF_8);if(bytes.length==0||bytes.length>1024||name.indexOf('\0')>=0)throw new IOException("Invalid charm name");out.writeInt(bytes.length);out.write(bytes);
    }
}
