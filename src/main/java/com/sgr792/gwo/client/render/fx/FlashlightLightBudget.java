package com.sgr792.gwo.client.render.fx;

import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Bounded frame queue; local lights have priority, then nearest lights. */
public final class FlashlightLightBudget {
    public record Light(String key, Vector3f position, Vector3f direction, float range, float intensity,
                        float inner, float outer, int color, float hotspot, float softness, float falloff, boolean local) {}
    private static final Comparator<Light> ORDER = Comparator.comparing((Light light) -> !light.local())
            .thenComparingDouble(light -> light.position().lengthSquared()).thenComparing(Light::key);
    private final List<Light> lights = new ArrayList<>(8);
    public void offer(Light light) {
        if (light.intensity() <= 0) return;
        lights.removeIf(previous -> previous.key().equals(light.key()));
        lights.add(light); lights.sort(ORDER);
        if (lights.size() > 8) lights.removeLast();
    }
    public int size() { return lights.size(); }
    public Light get(int index) { return lights.get(index); }
    public void clear() { lights.clear(); }
    public void removeLocal() { lights.removeIf(Light::local); }
}
