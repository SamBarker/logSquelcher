package io.github.sambarker.logsquelcher;

import org.slf4j.event.Level;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * JVM-global registry of {@link EffectiveLogLevel} overrides, keyed by logger name. The ROOT
 * logger is stored under {@link org.slf4j.Logger#ROOT_LOGGER_NAME}.
 */
final class EffectiveLevelOverrides {

    private static final ConcurrentHashMap<String, Level> OVERRIDES = new ConcurrentHashMap<>();

    private EffectiveLevelOverrides() {
    }

    static Level get(String name) {
        return OVERRIDES.get(Objects.requireNonNull(name));
    }

    static Level set(String name, Level level) {
        return OVERRIDES.put(Objects.requireNonNull(name), Objects.requireNonNull(level));
    }

    static void restore(String name, Level previous) {
        if (previous == null) {
            OVERRIDES.remove(name);
        } else {
            OVERRIDES.put(name, previous);
        }
    }

    static boolean isEmpty() {
        return OVERRIDES.isEmpty();
    }

    static void reset() {
        OVERRIDES.clear();
    }
}
