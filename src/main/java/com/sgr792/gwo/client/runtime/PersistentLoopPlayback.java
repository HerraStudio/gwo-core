package com.sgr792.gwo.client.runtime;

import com.sgr792.gwo.content.AnimationLoopSettings;
import java.util.HashMap;
import java.util.Map;

/** Independent mechanical clocks survive action replacement and hold while their driver is idle. */
final class PersistentLoopPlayback {
    private Map<String, AnimationLoopSettings> settings = Map.of();
    private final Map<String, Double> phases = new HashMap<>();
    void configure(Map<String, AnimationLoopSettings> value) {
        if (settings == value) return;
        settings = value; phases.clear();
    }
    boolean enabled() { return !settings.isEmpty(); }
    void advance(String state, double from, double to) {
        if (to <= from) return;
        settings.forEach((name, loop) -> {
            var curve = loop.drivers().get(state);
            if (curve != null) phases.merge(name, curve.phase(to)-curve.phase(from), Double::sum);
        });
    }
    float time(String name, float length) {
        double phase = phases.getOrDefault(name, 0.0);
        return (float)(length > 0 ? phase % length : 0);
    }
    void clear() { settings = Map.of(); phases.clear(); }
}
