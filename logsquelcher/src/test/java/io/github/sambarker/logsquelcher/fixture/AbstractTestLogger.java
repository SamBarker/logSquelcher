package io.github.sambarker.logsquelcher.fixture;

import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.AbstractLogger;

import java.util.EnumSet;
import java.util.Set;

/**
 * Base class for test loggers. Level checks are driven by {@code enabledLevels}, and the
 * normalized logging call is a no-op unless overridden.
 */
public abstract class AbstractTestLogger extends AbstractLogger {

    private final Set<Level> enabledLevels;

    protected AbstractTestLogger(String name) {
        this(EnumSet.allOf(Level.class), name);
    }

    protected AbstractTestLogger(Set<Level> enabledLevels, String name) {
        this.enabledLevels = Set.copyOf(enabledLevels);
        this.name = name;
    }

    @Override
    protected void handleNormalizedLoggingCall(Level level, Marker marker,
            String messagePattern, Object[] arguments, Throwable throwable) {
    }

    @Override
    public String getFullyQualifiedCallerName() {
        return null;
    }

    /**
     * Modelling marker-aware backends: returns true when the backend's filters accept the
     * marker even for a level that is otherwise disabled.
     */
    protected boolean acceptsMarker(Marker marker) {
        return false;
    }

    @Override public boolean isTraceEnabled() { return enabledLevels.contains(Level.TRACE); }
    @Override public boolean isTraceEnabled(Marker marker) { return isTraceEnabled() || acceptsMarker(marker); }
    @Override public boolean isDebugEnabled() { return enabledLevels.contains(Level.DEBUG); }
    @Override public boolean isDebugEnabled(Marker marker) { return isDebugEnabled() || acceptsMarker(marker); }
    @Override public boolean isInfoEnabled() { return enabledLevels.contains(Level.INFO); }
    @Override public boolean isInfoEnabled(Marker marker) { return isInfoEnabled() || acceptsMarker(marker); }
    @Override public boolean isWarnEnabled() { return enabledLevels.contains(Level.WARN); }
    @Override public boolean isWarnEnabled(Marker marker) { return isWarnEnabled() || acceptsMarker(marker); }
    @Override public boolean isErrorEnabled() { return enabledLevels.contains(Level.ERROR); }
    @Override public boolean isErrorEnabled(Marker marker) { return isErrorEnabled() || acceptsMarker(marker); }
}
