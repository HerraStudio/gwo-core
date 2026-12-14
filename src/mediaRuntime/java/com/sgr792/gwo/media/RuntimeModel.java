package com.sgr792.gwo.media;

import java.io.IOException;

/** Authenticated render description and opaque native playback; no geometry or pose export. */
public interface RuntimeModel {
    default RuntimePose openPose(String animationPath,String bank) throws IOException {
        throw new IOException("Native playback is unavailable for this model");
    }
    record ClipSource(String name,String path,String bank,String clip) {}
    record BoundClipSource(String name,RuntimeModel model,String bank,String clip) {}
    default RuntimePose openBoundPose(String targetBank,java.util.List<BoundClipSource> clips)throws IOException {
        throw new IOException("Native bound animation sources unavailable");
    }
    default RuntimePose openMixedPose(String targetBank,java.util.List<BoundClipSource> clips,byte[] authoredTracks)throws IOException {
        throw new IOException("Native authored animation binding unavailable");
    }
    default boolean matchesBoundClip(String targetBank,RuntimeModel source,String bank,String clip)throws IOException {
        throw new IOException("Native bound animation compatibility unavailable");
    }
    default RuntimePose openPose(String targetBank,java.util.List<ClipSource> clips)throws IOException {
        throw new IOException("Native animation source binding unavailable");
    }
    default boolean matchesClip(String targetBank,String path,String sourceBank,String clip)throws IOException {
        throw new IOException("Native animation compatibility unavailable");
    }
    String metadata();
}
