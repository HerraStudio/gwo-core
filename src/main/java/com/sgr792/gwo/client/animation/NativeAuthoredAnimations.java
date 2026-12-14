package com.sgr792.gwo.client.animation;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Copies only already-public author tracks into the native evaluator; never reads protected tracks. */
public final class NativeAuthoredAnimations {
    private static final int LIMIT = 64 * 1024 * 1024;
    private NativeAuthoredAnimations() {}

    public static byte[] encode(Map<String, GunAnimationCache.Clip> clips) throws IOException {
        if (clips.isEmpty()) return null;
        if (clips.size() > 10000) throw new IOException("Too many authored clips");
        var bytes = new ByteArrayOutputStream();
        var out = new DataOutputStream(bytes);
        out.writeInt(0x47574155); out.writeInt(1); out.writeInt(clips.size());
        long bindings = 0;
        for (var entry : clips.entrySet()) {
            var clip = entry.getValue();
            if (clip.nativeOnly() || clip.nativeSource() != null) throw new IOException("Cannot export protected animation");
            text(out, entry.getKey()); number(out, clip.length());
            if (clip.length() < 0 || (bindings += clip.bones().size()) > 1000000)
                throw new IOException("Authored animation exceeds binding budget");
            out.writeInt(clip.bones().size());
            for (var item : clip.bones().entrySet()) {
                text(out, item.getKey()); var bone = item.getValue();
                int flags = (bone.positionAnimated() ? 1 : 0) | (bone.rotationAnimated() ? 2 : 0) | (bone.scaleAnimated() ? 4 : 0);
                out.writeInt(flags);
                if (bone.positionAnimated()) track(out, bytes, bone.position(), 3);
                if (bone.rotationAnimated()) track(out, bytes, bone.rotation(), 4);
                if (bone.scaleAnimated()) track(out, bytes, bone.scale(), 3);
            }
            if (bytes.size() > LIMIT) throw new IOException("Authored animation exceeds byte budget");
        }
        return bytes.toByteArray();
    }

    private static void track(DataOutputStream out, ByteArrayOutputStream bytes,
                              GunAnimationCache.Track track, int components) throws IOException {
        if (track == null || track.keyframes().isEmpty()) throw new IOException("Missing authored channel keys");
        var keys = track.keyframes();
        if (keys.size() > 2000000 || bytes.size() + 4L + keys.size() * (components + 1L) * 4 > LIMIT)
            throw new IOException("Authored track exceeds budget");
        out.writeInt(keys.size()); float previous = Float.NEGATIVE_INFINITY;
        for (var key : keys.entrySet()) {
            float time = key.getKey();
            if (!(time > previous)) throw new IOException("Unsorted authored track");
            number(out, time); previous = time;
            float[] value = key.getValue();
            if (value == null || value.length != components) throw new IOException("Invalid authored channel shape");
            for (float component : value) number(out, component);
        }
    }
    private static void text(DataOutputStream out, String text) throws IOException {
        if (text == null || text.isEmpty() || text.indexOf('\0') >= 0) throw new IOException("Invalid authored name");
        byte[] value = text.getBytes(StandardCharsets.UTF_8);
        if (value.length > 4096 || out.size() + 4L + value.length > LIMIT) throw new IOException("Authored name exceeds budget");
        out.writeInt(value.length); out.write(value);
    }
    private static void number(DataOutputStream out, float value) throws IOException {
        if (!Float.isFinite(value)) throw new IOException("Non-finite authored animation");
        out.writeFloat(value);
    }
}
