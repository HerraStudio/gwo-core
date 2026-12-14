package com.sgr792.gwo.content;

import com.mojang.logging.LogUtils;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.slf4j.Logger;

/** Canonical gameplay identity; only explicitly supported presentation fields may differ. */
public final class ContentManifest {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile String cachedDigest;
    private static volatile long revision;
    private static final java.util.Set<String> RUNTIME_EXTENSIONS = java.util.Set.of(
            ".json", ".mcmeta", ".glb", ".gltf", ".bin", ".png", ".jpg", ".jpeg", ".tga", ".ogg");

    private ContentManifest() {
    }

    public static String digest() {
        String cached = cachedDigest;
        if (cached != null) return cached;
        synchronized (ContentManifest.class) {
            if (cachedDigest == null) cachedDigest = calculate();
            return cachedDigest;
        }
    }

    public static synchronized void invalidate() {
        cachedDigest = null;
        revision++;
    }

    /** Preparation may run on the IO executor. Only the current connection may publish the result. */
    public static ClientCheck prepareClient(boolean integrated) throws java.io.IOException {
        long before = revision;
        if (integrated) {
            String cached = cachedDigest;
            return new ClientCheck(before, null, cached == null ? calculate() : cached);
        }
        ContentReload.Snapshot snapshot = ContentReload.read();
        return new ClientCheck(before, snapshot, calculate());
    }

    public static final class ClientCheck {
        private final long version;
        private final ContentReload.Snapshot snapshot;
        private final String digest;

        private ClientCheck(long version, ContentReload.Snapshot snapshot, String digest) {
            this.version = version;
            this.snapshot = snapshot;
            this.digest = digest;
        }

        /** A concurrent reload superseded this result if the return value is null. */
        public String publishIfCurrent() {
            synchronized (ContentManifest.class) {
                if (revision != version) return null;
                if (digest.matches("[0-9a-f]{64}")) {
                    if (snapshot != null) snapshot.install();
                    cachedDigest = digest;
                }
                return digest;
            }
        }
    }

    /** A failed command reload must not replace the live registries or start a new verification round. */
    static synchronized int installVerified(ContentReload.Snapshot candidate) {
        String digest = calculate();
        if (!digest.matches("[0-9a-f]{64}")) {
            throw new IllegalStateException("Content verification failed (" + digest + "). Check the server log.");
        }
        int count = candidate.install();
        cachedDigest = digest;
        return count;
    }

    private static String calculate() {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update("GWO gameplay manifest v2\0".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            // Revalidate current files before considering the independent loader diagnostics.
            ExternalContentPacks.updateManifestDigest(digest, RUNTIME_EXTENSIONS);
            for (var failure : ContentPackDiagnostics.snapshot().failures()) {
                if (failure.stage() == ContentPackDiagnostics.Stage.DEFINITION
                        || failure.stage() == ContentPackDiagnostics.Stage.METADATA) {
                    LOGGER.error("Cannot verify content while {} has a loading error in {}", failure.pack(), failure.resource());
                    return failureDigest(failure.kind());
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception exception) {
            LOGGER.error("Failed to calculate gwo content manifest", exception);
            return exception instanceof ContentManifestRules.InvalidConfiguration
                    ? "manifest-config-error" : failureDigest(ContentPackDiagnostics.kindOf(exception));
        }
    }

    private static String failureDigest(ContentPackDiagnostics.Kind kind) {
        return switch (kind) {
            case AUTHENTICATION, CLIENT_MATERIAL_MISSING, UNSUPPORTED_FORMAT -> "manifest-protected-error";
            case INVALID_CONTENT -> "manifest-config-error";
            default -> "manifest-error";
        };
    }

}
