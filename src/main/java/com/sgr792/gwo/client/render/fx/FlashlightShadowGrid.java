package com.sgr792.gwo.client.render.fx;
import java.util.function.ToDoubleFunction;
import org.joml.Vector3f;

final class FlashlightShadowGrid {
    private FlashlightShadowGrid() {}
    static boolean poseChanged(double distanceSquared, Vector3f previous, Vector3f current) {
        // Two-degree capture padding covers sub-threshold rotation without clipping the visible cone.
        return distanceSquared>0.0025 || previous.dot(current)<Math.cos(Math.toRadians(0.5));
    }
    static float[] trace(int size, Vector3f forward, Vector3f right, Vector3f up,
                         float tangent, float range, ToDoubleFunction<Vector3f> ray) {
        float[] depth=new float[size*size];
        for(int y=0;y<size;y++) for(int x=0;x<size;x++) {
            Vector3f direction=new Vector3f(forward)
                    .fma((2f*x/(size-1)-1)*tangent,right)
                    .fma((2f*y/(size-1)-1)*tangent,up).normalize();
            double hit=ray.applyAsDouble(direction);
            depth[y*size+x]=Double.isFinite(hit)?Math.clamp((float)hit,0,range):0;
        }
        return depth;
    }
}
