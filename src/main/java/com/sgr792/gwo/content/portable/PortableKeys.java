package com.sgr792.gwo.content.portable;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Properties;

/** Offline client material is extractable. Signing private keys never belong here. */
public record PortableKeys(byte[] master, PublicKey verificationKey) {
    public static final String RESOURCE = "/gwo/portable/client.properties";
    public PortableKeys {
        if (master.length != 32) throw new IllegalArgumentException("AES master must be 32 bytes");
        master = master.clone();
        java.util.Objects.requireNonNull(verificationKey);
    }
    @Override public byte[] master() { return master.clone(); }

    public static PortableKeys bundled() throws IOException {
        try (InputStream input = PortableKeys.class.getResourceAsStream(RESOURCE)) {
            if (input == null) throw new IOException("This client has no portable pack keys; use the matching client release");
            return read(input);
        }
    }

    public static PortableKeys read(InputStream input) throws IOException {
        try {
            Properties properties = new Properties();
            properties.load(input);
            if (properties.containsKey("private")) throw new IOException("Private signing material must not be shipped to clients");
            Base64.Decoder decoder = Base64.getDecoder();
            return new PortableKeys(decoder.decode(properties.getProperty("master", "")),
                    KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(
                            decoder.decode(properties.getProperty("public", "")))));
        } catch (GeneralSecurityException | IllegalArgumentException failure) {
            throw new IOException("Invalid portable client keys", failure);
        }
    }
}
