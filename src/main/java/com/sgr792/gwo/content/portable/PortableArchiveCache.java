package com.sgr792.gwo.content.portable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.Iterator;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A bounded, resource-generation cache of authenticated indexes and ZIP handles.
 * It never retains decrypted asset bytes. Views own no file handle. Invalidation reauthenticates
 * on the next read, including views mounted before Minecraft invokes its reload listeners.
 * Replacing a file makes its old views stale. The entry lock excludes eviction during a read.
 * File identity is not a running-client anti-tamper mechanism: an in-place edit that restores all
 * metadata is guaranteed a fresh index check on reload, not an immediate index recheck.
 */
public final class PortableArchiveCache implements AutoCloseable {
    private static final PortableArchiveCache SHARED = new PortableArchiveCache(8, PortableArchive::open);

    @FunctionalInterface
    interface Opener { PortableArchive open(Path path) throws IOException; }

    private record Stamp(long size, FileTime modified, FileTime created, Object fileKey, Stamp header) {
        static Stamp read(Path path) throws IOException {
            BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
            if (!attributes.isRegularFile() && !attributes.isDirectory())
                throw new IOException("Portable pack is not a file or directory: " + path);
            if (Files.isSymbolicLink(path)) throw new IOException("Linked portable pack: " + path);
            Stamp header = null;
            if (attributes.isDirectory() && PortableArchive.isPortable(path)) {
                Path index = path.resolve(PortableFormat.HEADER);
                if (!Files.isRegularFile(index, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Invalid portable header file: " + index);
                header = read(index);
            }
            return new Stamp(attributes.size(), attributes.lastModifiedTime(), attributes.creationTime(), attributes.fileKey(), header);
        }
    }

    private static final class Cached {
        final Stamp stamp;
        final PortableArchive archive;
        final IOException failure;
        final Set<String> paths;
        final List<String> pathList;
        final ReentrantLock use = new ReentrantLock();
        Cached(Stamp stamp, PortableArchive archive, IOException failure) {
            this.stamp = stamp;
            this.archive = archive;
            this.failure = failure;
            this.paths = archive == null ? Set.of()
                    : Collections.unmodifiableSet(new LinkedHashSet<>(archive.paths()));
            this.pathList = List.copyOf(this.paths);
        }
        void close() throws IOException {
            use.lock();
            try { if (archive != null) archive.close(); }
            finally { use.unlock(); }
        }
    }

    private final int capacity;
    private final Opener opener;
    private final LinkedHashMap<Path, Cached> entries = new LinkedHashMap<>(16, .75f, true);
    private boolean closed;

    PortableArchiveCache(int capacity, Opener opener) {
        if (capacity < 1) throw new IllegalArgumentException("Archive cache capacity must be positive");
        this.capacity = capacity;
        this.opener = opener;
    }

    public PortableArchiveCache(int capacity, PortableKeys keys) {
        this(capacity, path -> PortableArchive.open(path, keys));
    }

    public static PortableArchiveCache shared() { return SHARED; }

    /** Returns null for an ordinary ZIP or directory, or a view of a fully verified portable index. */
    public synchronized View openIfPortable(Path file) throws IOException {
        requireOpen();
        Path path = file.toAbsolutePath().normalize();
        Cached cached = current(path, Stamp.read(path));
        if (cached.failure != null) throw new IOException("Cannot open content pack " + path.getFileName(), cached.failure);
        return cached.archive == null ? null
                : new View(path, cached.stamp, cached.paths, cached.pathList);
    }

    private Cached current(Path path, Stamp stamp) throws IOException {
        Cached cached = entries.get(path);
        if (cached != null && !cached.stamp.equals(stamp)) {
            entries.remove(path);
            cached.close();
            cached = null;
        }
        if (cached != null) return cached;
        while (entries.size() >= capacity) {
            Iterator<Map.Entry<Path, Cached>> iterator = entries.entrySet().iterator();
            Cached oldest = iterator.next().getValue();
            iterator.remove();
            oldest.close();
        }
        PortableArchive archive = null;
        IOException failure = null;
        try {
            if (PortableArchive.isPortable(path)) archive = opener.open(path);
            if (!stamp.equals(Stamp.read(path))) {
                if (archive != null) archive.close();
                archive = null;
                throw new IOException("Content pack changed while its index was being opened: " + path.getFileName());
            }
        } catch (IOException exception) {
            if (archive != null) try { archive.close(); }
            catch (IOException closeFailure) { exception.addSuppressed(closeFailure); }
            archive = null;
            failure = exception;
        }
        cached = new Cached(stamp, archive, failure);
        entries.put(path, cached);
        return cached;
    }

    private Cached acquire(View view) throws IOException {
        synchronized (this) {
            requireOpen();
            if (view.closed) throw new IOException("Content pack view is closed");
            Stamp actual = Stamp.read(view.path);
            if (!view.stamp.equals(actual)) {
                Cached old = entries.remove(view.path);
                if (old != null) old.close();
                throw new IOException("Content pack was replaced; reload resources: " + view.path.getFileName());
            }
            Cached cached = current(view.path, actual);
            if (cached.failure != null) throw new IOException("Cannot reopen content pack " + view.path.getFileName(), cached.failure);
            if (cached.archive == null) throw new IOException("Portable pack format changed; reload resources");
            cached.use.lock();
            return cached;
        }
    }

    private void requireOpen() throws IOException {
        if (closed) throw new IOException("Portable archive cache is closed");
    }

    /** Closes cached handles. Open views of unchanged files reauthenticate on their next read. */
    public synchronized void invalidate() throws IOException {
        IOException failure = null;
        for (Cached cached : entries.values()) try { cached.close(); }
        catch (IOException exception) { if (failure == null) failure = exception; else failure.addSuppressed(exception); }
        entries.clear();
        if (failure != null) throw failure;
    }

    /** Resource owners may release a pack early without invalidating unrelated views. */
    public synchronized void release(Path path) throws IOException {
        Cached cached = entries.remove(path.toAbsolutePath().normalize());
        if (cached != null) cached.close();
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        invalidate();
    }

    synchronized int cachedEntryCount() { return entries.size(); }

    public final class View implements AutoCloseable {
        private final Path path;
        private final Stamp stamp;
        private final Set<String> paths;
        private final List<String> pathList;
        private volatile boolean closed;
        private View(Path path, Stamp stamp, Set<String> paths, List<String> pathList) {
            this.path = path;
            this.stamp = stamp;
            this.paths = paths;
            this.pathList = pathList;
        }
        public Set<String> paths() { return paths; }
        public List<String> pathList() { return pathList; }
        public boolean contains(String name) { return paths.contains(name); }
        public byte[] read(String name) throws IOException { return read(name, PortableFormat.MAX_FILE); }
        public byte[] read(String name, int limit) throws IOException {
            Cached cached = acquire(this);
            try { return cached.archive.read(name, limit); }
            finally { cached.use.unlock(); }
        }
        @Override public void close() { closed = true; }
    }
}
