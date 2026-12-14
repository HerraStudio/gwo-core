package com.sgr792.gwo.content;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

/** Bounded, key-free diagnostic state for the current resource-loading attempt. */
public final class ContentPackDiagnostics {
    public enum Stage { INDEX, DEFINITION, RESOURCE, SOUND, ICON, METADATA, MANIFEST }
    public enum Kind { CLIENT_MATERIAL_MISSING, AUTHENTICATION, UNSUPPORTED_FORMAT, INVALID_CONTENT, IO }
    public record Failure(String pack, Stage stage, Kind kind, String resource, String message, long occurrences) {}
    public record Snapshot(long revision, List<Failure> failures) {}
    private record Key(String pack, Stage stage, String resource) {}
    private static final int LIMIT = 64;
    private static final LinkedHashMap<Key, Failure> FAILURES = new LinkedHashMap<>();
    private static long revision;

    private ContentPackDiagnostics() {}

    /** Returns true only on the first occurrence, so callers can avoid repeating full stack traces. */
    public static synchronized boolean record(Path path, Stage stage, String resource, Throwable error) {
        String pack = path.getFileName().toString();
        String name = resource == null ? "" : resource;
        Key key = new Key(pack, stage, name);
        Failure previous = FAILURES.get(key);
        if (previous != null) {
            FAILURES.put(key, new Failure(pack, stage, previous.kind(), name, previous.message(), previous.occurrences() + 1));
            return false;
        }
        if (FAILURES.size() == LIMIT) FAILURES.remove(FAILURES.keySet().iterator().next());
        String message = safeMessage(error);
        FAILURES.put(key, new Failure(pack, stage, classify(message), name, message, 1));
        revision++;
        return true;
    }

    public static synchronized Snapshot snapshot() { return new Snapshot(revision, List.copyOf(FAILURES.values())); }
    public static Kind kindOf(Throwable error) { return classify(safeMessage(error)); }
    public static synchronized void clear() { FAILURES.clear(); revision++; }
    /** A new validation pass replaces only its own findings, never another loader's errors. */
    static synchronized void clear(Stage stage) {
        if (FAILURES.keySet().removeIf(key -> key.stage() == stage)) revision++;
    }
    public static synchronized void resolved(Path path, Stage stage, String resource) {
        if (FAILURES.remove(new Key(path.getFileName().toString(), stage, resource == null ? "" : resource)) != null) revision++;
    }
    /** Only a successfully opened pack provides a complete list, including the other definition families. */
    static synchronized void retainDefinitionPaths(Path path, Collection<String> paths) {
        String pack = path.getFileName().toString();
        if (FAILURES.keySet().removeIf(key -> key.stage() == Stage.DEFINITION
                && key.pack().equals(pack) && !paths.contains(key.resource()))) revision++;
    }

    public static synchronized void retainPacks(Collection<Path> packs) {
        Set<String> names = packs.stream().map(path -> path.getFileName().toString()).collect(Collectors.toSet());
        if (FAILURES.keySet().removeIf(key -> !names.contains(key.pack()))) revision++;
    }

    private static String safeMessage(Throwable error) {
        StringBuilder message = new StringBuilder();
        for (int depth = 0; error != null && depth < 5; depth++, error = error.getCause()) {
            if (!message.isEmpty()) message.append(": ");
            String part = error.getMessage();
            message.append(part == null ? error.getClass().getSimpleName() : part);
        }
        // Runtime readers never include cryptographic material in their exceptions. Keep arbitrary
        // pack text bounded and on one line when a JSON parser reports malformed content.
        String text = message.toString().replace('\n', ' ').replace('\r', ' ');
        return text.length() > 600 ? text.substring(0, 600) : text;
    }

    private static Kind classify(String message) {
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("no portable pack keys") || lower.contains("invalid portable client keys")) return Kind.CLIENT_MATERIAL_MISSING;
        if (lower.contains("authentication") || lower.contains("signature") || lower.contains("digest rejected")) return Kind.AUTHENTICATION;
        if (lower.contains("incorrect portable payload") || lower.contains("portable index does not match")
                || lower.contains("invalid portable file index") || lower.contains("truncated portable header")) return Kind.AUTHENTICATION;
        if (lower.contains("unsupported") || lower.contains("legacy native encrypted")) return Kind.UNSUPPORTED_FORMAT;
        if (lower.contains("invalid") || lower.contains("malformed") || lower.contains("missing pack.mcmeta")
                || lower.contains("conflicting") || lower.contains("truncated") || lower.contains("index does not match")) return Kind.INVALID_CONTENT;
        return Kind.IO;
    }
}
