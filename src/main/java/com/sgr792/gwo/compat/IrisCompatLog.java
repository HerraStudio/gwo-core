package com.sgr792.gwo.compat;

import com.mojang.logging.LogUtils;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;

/** Prevents optional Iris compatibility failures from flooding the render log. */
public final class IrisCompatLog {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> REPORTED_FAILURES = ConcurrentHashMap.newKeySet();

    private IrisCompatLog() {}

    public static void warnOnce(String operation, Throwable failure) {
        if (firstOccurrence(operation, failure)) {
            LOGGER.warn("gwo Iris compatibility operation '{}' failed; using the existing fallback",
                    operation, failure);
        }
    }

    static boolean firstOccurrence(String operation, Throwable failure) {
        return REPORTED_FAILURES.add(operation + '|' + failure.getClass().getName());
    }
}
