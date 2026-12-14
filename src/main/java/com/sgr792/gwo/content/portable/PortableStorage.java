package com.sgr792.gwo.content.portable;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.*;

/** Physical encrypted bytes only; PortableArchive authenticates the logical contents. */
interface PortableStorage extends AutoCloseable {
    Map<String, Long> sizes();
    byte[] read(String name, int limit) throws IOException;
    @Override void close() throws IOException;

    static PortableStorage open(Path path) throws IOException {
        return Files.isDirectory(path) ? new Directory(path) : new Zipped(path);
    }

    static byte[] bounded(InputStream input, long size, int limit) throws IOException {
        if (size < 0 || size > limit) throw new IOException("Invalid portable payload length");
        byte[] bytes = input.readNBytes((int) size + 1);
        if (bytes.length != size) throw new IOException("Portable payload length mismatch");
        return bytes;
    }

    final class Zipped implements PortableStorage {
        private final ZipFile zip;
        private final Map<String, Long> sizes = new LinkedHashMap<>();
        Zipped(Path path) throws IOException {
            zip = new ZipFile(path.toFile());
            try {
                var entries = zip.entries();
                while (entries.hasMoreElements()) {
                    var entry = entries.nextElement();
                    if (entry.isDirectory() || !PortableFormat.safePath(entry.getName())
                            || sizes.putIfAbsent(entry.getName(), entry.getSize()) != null
                            || sizes.size() > PortableFormat.MAX_FILES + 1 || entry.getSize() < 0
                            || entry.getSize() > PortableFormat.MAX_FILE + 16L)
                        throw new IOException("Invalid portable ZIP directory");
                }
            } catch (IOException | RuntimeException failure) { zip.close(); throw failure; }
        }
        public Map<String, Long> sizes() { return Collections.unmodifiableMap(sizes); }
        public byte[] read(String name, int limit) throws IOException {
            var entry = zip.getEntry(name);
            if (entry == null) throw new IOException("Missing portable payload: " + name);
            try (var input = zip.getInputStream(entry)) { return bounded(input, entry.getSize(), limit); }
        }
        public void close() throws IOException { zip.close(); }
    }

    final class Directory implements PortableStorage {
        private final Path root;
        private final Map<String, Long> sizes = new LinkedHashMap<>();
        Directory(Path path) throws IOException {
            root = path.toAbsolutePath().normalize();
            if (Files.isSymbolicLink(root)) throw new IOException("Linked portable pack root");
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class), 64, new SimpleFileVisitor<>() {
                private int directories;
                @Override public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    if (++directories > PortableFormat.MAX_FILES * 2 || !dir.toRealPath().startsWith(root.toRealPath()))
                        throw new IOException("Invalid portable directory tree");
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    String name = root.relativize(file).toString().replace('\\', '/');
                    if (!attrs.isRegularFile() || attrs.isSymbolicLink() || !PortableFormat.safePath(name)
                            || attrs.size() > PortableFormat.MAX_FILE + 16L
                            || sizes.putIfAbsent(name, attrs.size()) != null || sizes.size() > PortableFormat.MAX_FILES + 1)
                        throw new IOException("Invalid portable directory entry: " + name);
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        public Map<String, Long> sizes() { return Collections.unmodifiableMap(sizes); }
        public byte[] read(String name, int limit) throws IOException {
            if (!PortableFormat.safePath(name) || !sizes.containsKey(name))
                throw new IOException("Invalid portable path: " + name);
            Path file = root;
            if (Files.isSymbolicLink(root)) throw new IOException("Linked portable pack root");
            for (Path part : Path.of(name)) {
                file = file.resolve(part);
                if (Files.isSymbolicLink(file)) throw new IOException("Linked portable payload: " + name);
            }
            if (!file.toRealPath().startsWith(root.toRealPath())) throw new IOException("Escaping portable payload");
            var attrs = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attrs.isRegularFile() || attrs.size() != sizes.get(name))
                throw new IOException("Portable payload changed: " + name);
            try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                return bounded(input, attrs.size(), limit);
            }
        }
        public void close() {}
    }
}
