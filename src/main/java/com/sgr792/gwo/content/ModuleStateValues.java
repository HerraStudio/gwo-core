package com.sgr792.gwo.content;

import com.mojang.logging.LogUtils;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;

/** Shared parsing for optional string-valued module settings. Missing values keep their defaults. */
public final class ModuleStateValues {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_WARNINGS = 128;
    private static final Set<String> WARNED = new HashSet<>();

    private ModuleStateValues() {}

    public static float decimal(Map<String, String> states, String key, float fallback) {
        String value = states.get(key);
        if (value == null || value.isBlank()) return fallback;
        try {
            float parsed = Float.parseFloat(value.trim());
            if (Float.isFinite(parsed)) return parsed;
        } catch (NumberFormatException ignored) {
            // Report below; malformed and non-finite values have the same default policy.
        }
        warn(key, "finite number");
        return fallback;
    }

    public static int integer(Map<String, String> states, String key, int fallback) {
        return integer(states.get(key), key, fallback);
    }

    public static int integer(String value, String key, int fallback) {
        return integer(value, key, fallback, Integer.MIN_VALUE);
    }

    /** Applies the domain minimum to valid input only, leaving the declared fallback intact. */
    public static int integer(String value, String key, int fallback, int minimum) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return Math.max(minimum, Integer.parseInt(value.trim()));
        } catch (NumberFormatException ignored) {
            warn(key, "integer");
            return fallback;
        }
    }

    public static boolean bool(Map<String, String> states, String key, boolean fallback) {
        String value = states.get(key);
        if (value == null || value.isBlank()) return fallback;
        if ("true".equalsIgnoreCase(value.trim())) return true;
        if ("false".equalsIgnoreCase(value.trim())) return false;
        warn(key, "boolean");
        return fallback;
    }

    private static void warn(String key, String type) {
        boolean first;
        synchronized (WARNED) {
            first = WARNED.size() < MAX_WARNINGS && WARNED.add(type + ":" + key);
        }
        if (first) LOGGER.warn("Invalid module setting '{}': expected {}; using its default. "
                + "Further warnings for this field are suppressed.", key, type);
    }
}
