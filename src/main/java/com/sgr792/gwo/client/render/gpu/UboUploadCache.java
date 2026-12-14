package com.sgr792.gwo.client.render.gpu;

import java.util.IdentityHashMap;
import java.util.Map;

final class UboUploadCache {
    private final Map<Object, Long> hashes = new IdentityHashMap<>();

    boolean isReusable(Object buffer, long hash) {
        Long previous = hashes.get(buffer);
        return previous != null && previous == hash;
    }

    void markUploaded(Object buffer, long hash) {
        hashes.put(buffer, hash);
    }

    void clear() {
        hashes.clear();
    }
}
