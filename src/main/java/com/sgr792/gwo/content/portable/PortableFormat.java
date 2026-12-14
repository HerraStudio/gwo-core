package com.sgr792.gwo.content.portable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class PortableFormat {
    public static final String HEADER = "META-INF/gwo-portable/v1.bin";
    public static final String BLOBS = "META-INF/gwo-portable/blobs/";
    public static final int MAGIC = 0x47575031;
    public static final int EDITABLE_MAGIC = 0x47575032;
    public static final int MAX_FILES = 10000;
    public static final int MAX_INDEX = 8 * 1024 * 1024;
    public static final int MAX_FILE = 512 * 1024 * 1024;
    public static final int MAX_CONFIG = 16 * 1024 * 1024;
    private PortableFormat() {}

    /** Only configuration text may be marked editable in the signed v2 index. */
    public static boolean editableConfiguration(String path) {
        if (!safePath(path) || path.startsWith("META-INF/")) return false;
        return path.equals("pack.mcmeta") || path.endsWith(".lua")
                || path.endsWith(".json") && (!path.startsWith("assets/")
                || path.matches("assets/[^/]+/sounds\\.json"));
    }

    public static boolean safePath(String path) {
        if (path == null || path.isEmpty() || path.length() > 4096 || path.indexOf('\\') >= 0 || path.indexOf(':') >= 0
                || path.startsWith("/") || path.chars().anyMatch(c -> c < 32 || c == 127)) return false;
        for (String part : path.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }

    public static byte[] derive(byte[] master, byte[] salt) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(master, "HmacSHA256"));
        mac.update("GWO portable v1 pack key\0".getBytes(StandardCharsets.UTF_8));
        return mac.doFinal(salt);
    }

    public static byte[] crypt(int mode, byte[] key, byte[] nonce, String path, byte[] bytes) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            cipher.updateAAD(("GWO portable v1\0" + path).getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(bytes);
        } catch (GeneralSecurityException failure) {
            throw new IOException("Portable pack authentication failed: " + path, failure);
        }
    }
}
