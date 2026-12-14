package com.sgr792.gwo.client.render.gpu;

import com.sgr792.gwo.media.RuntimePose;
import java.util.LinkedHashMap;
import java.util.List;

/** Draw-local collection; animation thresholds are evaluated only inside the native GPU submit. */
public final class NativeMovementVisibility implements AutoCloseable {
    private static final ThreadLocal<NativeMovementVisibility> CURRENT = new ThreadLocal<>();
    private final NativeMovementVisibility previous;
    private final LinkedHashMap<String, Float> rules = new LinkedHashMap<>();
    public NativeMovementVisibility() { previous = CURRENT.get(); CURRENT.set(this); }
    public static void defer(String bone, float distance) {
        var scope = CURRENT.get();
        if (scope == null) throw new IllegalStateException("Native movement visibility requires a draw scope");
        new RuntimePose.MovementRule(bone, distance);
        scope.rules.put(bone, distance);
    }
    public List<RuntimePose.MovementRule> rules() {
        return rules.entrySet().stream().map(e -> new RuntimePose.MovementRule(e.getKey(), e.getValue())).toList();
    }
    public void close() { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
}
