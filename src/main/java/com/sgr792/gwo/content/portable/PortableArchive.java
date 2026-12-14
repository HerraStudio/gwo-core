package com.sgr792.gwo.content.portable;

import java.io.*;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.Cipher;

/** Authenticates the index and protected data; v2 explicitly permits in-place configuration edits. */
public final class PortableArchive implements AutoCloseable {
    private record Entry(String stored, boolean encrypted, boolean compressed, boolean editable, int size, int storedSize, byte[] nonce, byte[] digest) {}
    private final PortableStorage storage;
    private final byte[] key;
    private final Map<String, Entry> entries;
    private boolean closed;

    public static boolean isPortable(Path path) throws IOException {
        if (Files.isDirectory(path)) return Files.exists(path.resolve(PortableFormat.HEADER), LinkOption.NOFOLLOW_LINKS);
        try (ZipFile zip = new ZipFile(path.toFile())) { return zip.getEntry(PortableFormat.HEADER) != null; }
    }
    public static PortableArchive open(Path path) throws IOException { return open(path, PortableKeys.bundled()); }
    public static PortableArchive open(Path path, PortableKeys keys) throws IOException {
        PortableStorage storage = PortableStorage.open(path);
        try { return new PortableArchive(storage, keys); }
        catch (IOException | RuntimeException failure) { storage.close(); throw failure; }
    }
    private PortableArchive(PortableStorage storage, PortableKeys keys) throws IOException {
        this.storage = storage;
        Set<String> storedNames = storage.sizes().keySet();
        byte[] header = raw(PortableFormat.HEADER, PortableFormat.MAX_INDEX + 256);
        if (header.length < 4 + 32 + 12 + 4 + 16 + 64) throw new IOException("Truncated portable header");
        int signedLength = header.length - 64;
        try {
            Signature signature = Signature.getInstance("Ed25519");
            signature.initVerify(keys.verificationKey());
            signature.update(header, 0, signedLength);
            if (!signature.verify(Arrays.copyOfRange(header, signedLength, header.length)))
                throw new IOException("Portable pack signature rejected");
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(header, 0, signedLength));
            int magic = in.readInt();
            if (magic != PortableFormat.MAGIC && magic != PortableFormat.EDITABLE_MAGIC)
                throw new IOException("Unsupported portable version");
            byte[] salt = in.readNBytes(32), nonce = in.readNBytes(12);
            key = PortableFormat.derive(keys.master(), salt);
            int size = in.readInt();
            if (size < 16 || size > PortableFormat.MAX_INDEX + 16 || size != in.available())
                throw new IOException("Invalid portable index length");
            byte[] index = PortableFormat.crypt(Cipher.DECRYPT_MODE, key, nonce, "index", in.readNBytes(size));
            entries = parseIndex(index, storedNames, magic == PortableFormat.EDITABLE_MAGIC);
        } catch (GeneralSecurityException failure) { throw new IOException("Portable signature verification failed", failure); }
    }

    private Map<String, Entry> parseIndex(byte[] bytes, Set<String> storedNames, boolean editableVersion) throws IOException {
        DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes));
        int count = input.readInt();
        if (count < 1 || count > PortableFormat.MAX_FILES) throw new IOException("Invalid portable file count");
        Map<String, Entry> result = new LinkedHashMap<>();
        Set<String> expected = new HashSet<>(Set.of(PortableFormat.HEADER));
        for (int i = 0; i < count; i++) {
            String path = input.readUTF(), stored = input.readUTF();
            boolean encrypted = input.readBoolean();
            boolean compressed = input.readBoolean();
            boolean editable = editableVersion && input.readBoolean();
            int size = input.readInt(), storedSize = input.readInt();
            byte[] nonce = input.readNBytes(12), digest = input.readNBytes(32);
            if (!PortableFormat.safePath(path) || path.startsWith("META-INF/") || !PortableFormat.safePath(stored)
                    || (encrypted ? !stored.equals(PortableFormat.BLOBS + i) : !stored.equals(path))
                    || !expected.add(stored) || size < 0 || size > PortableFormat.MAX_FILE
                    || storedSize < 0 || storedSize > PortableFormat.MAX_FILE + 16 || (compressed && !encrypted)
                    || editable && (encrypted || compressed || !PortableFormat.editableConfiguration(path)
                            || size > PortableFormat.MAX_CONFIG)
                    || nonce.length != 12 || digest.length != 32
                    || result.putIfAbsent(path, new Entry(stored, encrypted, compressed, editable, size, storedSize, nonce, digest)) != null)
                throw new IOException("Invalid portable file index");
            Long actual = storage.sizes().get(stored);
            if (actual == null || (editable ? actual > PortableFormat.MAX_CONFIG : actual != storedSize)
                    || (!compressed && storedSize != size + (encrypted ? 16L : 0L)))
                throw new IOException("Missing or incorrect portable payload: " + path);
        }
        if (input.available() != 0 || !expected.equals(storedNames) || !result.containsKey("pack.mcmeta"))
            throw new IOException("Portable index does not match archive");
        return Collections.unmodifiableMap(result);
    }

    public Set<String> paths() { return entries.keySet(); }
    public boolean contains(String path) { return entries.containsKey(path); }
    public byte[] read(String path) throws IOException { return read(path, PortableFormat.MAX_FILE); }
    public synchronized byte[] read(String path, int limit) throws IOException {
        if (closed) throw new IOException("Portable archive is closed");
        Entry entry = entries.get(path);
        if (entry != null && entry.editable) return raw(entry.stored, Math.min(limit, PortableFormat.MAX_CONFIG));
        if (entry == null || entry.size > limit) throw new IOException("Missing or oversized portable entry: " + path);
        byte[] bytes = raw(entry.stored, entry.storedSize);
        if (entry.encrypted) bytes = PortableFormat.crypt(Cipher.DECRYPT_MODE, key, entry.nonce, path, bytes);
        if (entry.compressed) try (var inflater = new InflaterInputStream(new ByteArrayInputStream(bytes))) {
            bytes = inflater.readNBytes(entry.size + 1);
            if (bytes.length != entry.size || inflater.read() != -1) throw new IOException("Portable decompression limit: " + path);
        }
        try {
            if (bytes.length != entry.size || !MessageDigest.isEqual(entry.digest, MessageDigest.getInstance("SHA-256").digest(bytes)))
                throw new IOException("Portable entry digest rejected: " + path
                        + (!entry.encrypted && PortableFormat.editableConfiguration(path)
                        ? "; this legacy pack locks configuration: restore it or obtain an editable-v2 pack" : ""));
        } catch (NoSuchAlgorithmException impossible) { throw new IOException(impossible); }
        return bytes;
    }
    private byte[] raw(String name, int max) throws IOException {
        return storage.read(name, max);
    }
    @Override public synchronized void close() throws IOException {
        closed = true;
        Arrays.fill(key, (byte) 0);
        storage.close();
    }
}
