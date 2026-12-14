package com.sgr792.gwo.client.render.fx;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Prune only between frames, after every light batch had a chance to use its entry. */
final class FlashlightShadowCache<T> {
    private final Map<String,T> entries=new HashMap<>();
    private final Set<String> used=new HashSet<>();
    void beginFrame() { entries.keySet().retainAll(used); used.clear(); }
    T get(String key) { used.add(key); return entries.get(key); }
    void put(String key,T value) { used.add(key); entries.put(key,value); }
    void clear() { entries.clear(); used.clear(); }
}
