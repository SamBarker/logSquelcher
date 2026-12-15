package io.github.sambarker.logsquelcher;

import org.slf4j.Logger;
import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.helpers.AbstractLogger;
import org.slf4j.MDC;
import org.slf4j.spi.LoggingEventAware;
import org.slf4j.spi.MDCAdapter;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

class CapturingLogger extends AbstractLogger implements LoggingEventAware {

    private final Optional<Logger> delegate;
    private final MDCAdapter mdcAdapter;

    /**
     * Default MDC wiring for callers that don't care about MDC: the globally bound SLF4J
     * adapter — the one {@code MDC.put} writes to — so a standalone logger sees MDC with zero
     * wiring. Pass your own adapter explicitly to uncouple from the global one.
     */
    CapturingLogger(String name, Logger realLogger) {
        this(name, realLogger, MDC.getMDCAdapter());
    }

    CapturingLogger(String name, Logger realLogger, MDCAdapter mdcAdapter) {
        this.name = name;
        this.delegate = Optional.ofNullable(realLogger);
        this.mdcAdapter = Objects.requireNonNull(mdcAdapter, "mdcAdapter");
    }

    @Override
    public void log(LoggingEvent event) {
        // isEnabledForLevel dispatches to the override-aware isXxxEnabled(), so directly
        // driven LoggingEventAware calls respect the same gate as the fluent path
        if (!isEnabledForLevel(event.getLevel())) {
            return;
        }
        ThreadIdentity thread = ThreadIdentity.current();
        var captured = new LogSquelcherLoggingEvent(
                event.getLevel(), name, event.getMessage(), event.getArgumentArray(),
                event.getThrowable(), event.getTimeStamp() > 0 ? event.getTimeStamp() : System.currentTimeMillis(),
                thread, event.getKeyValuePairs(), null, mdcSnapshot());
        EventBuffer.capture(System.nanoTime(), captured);
        if (LogSquelcherConfig.REALTIME_LOGGING) {
            forwardRealtime(captured);
        }
    }

    @Override
    protected void handleNormalizedLoggingCall(Level level, Marker marker,
            String messagePattern, Object[] arguments, Throwable throwable) {
        ThreadIdentity thread = ThreadIdentity.current();
        var captured = new LogSquelcherLoggingEvent(
                level, name, messagePattern, arguments, throwable,
                System.currentTimeMillis(), thread, null, null,
                mdcSnapshot());
        EventBuffer.capture(System.nanoTime(), captured);
        if (LogSquelcherConfig.REALTIME_LOGGING) {
            forwardRealtime(captured);
        }
    }

    private void forwardRealtime(LoggingEvent captured) {
        if (delegate.isEmpty()) {
            return;
        }
        if (CapturingLoggerFactory.forward(delegate.get(), captured, mdcAdapter)
                == CapturingLoggerFactory.ForwardResult.DROPPED) {
            LogSquelcherExtension.reportForcedDropOnce();
        }
    }

    @Override
    public String getFullyQualifiedCallerName() {
        return CapturingLogger.class.getName();
    }

    /**
     * Snapshot of the MDC as seen by the logging thread. Reads from the adapter this logger was
     * constructed with (the provider's delegating adapter in production).
     */
    private Map<String, String> mdcSnapshot() {
        Map<String, String> copy = mdcAdapter.getCopyOfContextMap();
        return copy != null ? Collections.unmodifiableMap(new LinkedHashMap<>(copy)) : null;
    }

    @Override
    public boolean isTraceEnabled() {
        return isLevelEnabled(Level.TRACE, Logger::isTraceEnabled);
    }

    private boolean isLevelEnabled(Level level, Predicate<Logger> delegateCheck) {
        Level effective = resolveEffectiveLevel();
        if (effective != null) {
            return level.toInt() >= effective.toInt();
        }
        return delegate.map(delegateCheck::test).orElse(true);
    }

    private Level resolveEffectiveLevel() {
        if (EffectiveLevelOverrides.isEmpty()) {
            return null;
        }
        Level own = EffectiveLevelOverrides.get(name);
        if (own != null) {
            return own;
        }
        // Nearest annotated ancestor wins: a.b.C -> a.b -> a, then ROOT. Segments split on
        // '.' only, so $-delimited inner-class name segments are not treated as hierarchy.
        for (String ancestor = parentName(name); ancestor != null; ancestor = parentName(ancestor)) {
            Level level = EffectiveLevelOverrides.get(ancestor);
            if (level != null) {
                return level;
            }
        }
        return EffectiveLevelOverrides.get(Logger.ROOT_LOGGER_NAME);
    }

    private static String parentName(String name) {
        int lastDot = name.lastIndexOf('.');
        return lastDot > 0 ? name.substring(0, lastDot) : null;
    }

    @Override
    public boolean isTraceEnabled(Marker marker) {
        return isLevelEnabled(Level.TRACE, l -> l.isTraceEnabled(marker));
    }

    @Override
    public boolean isDebugEnabled() {
        return isLevelEnabled(Level.DEBUG, Logger::isDebugEnabled);
    }

    @Override
    public boolean isDebugEnabled(Marker marker) {
        return isLevelEnabled(Level.DEBUG, l -> l.isDebugEnabled(marker));
    }

    @Override
    public boolean isInfoEnabled() {
        return isLevelEnabled(Level.INFO, Logger::isInfoEnabled);
    }

    @Override
    public boolean isInfoEnabled(Marker marker) {
        return isLevelEnabled(Level.INFO, l -> l.isInfoEnabled(marker));
    }

    @Override
    public boolean isWarnEnabled() {
        return isLevelEnabled(Level.WARN, Logger::isWarnEnabled);
    }

    @Override
    public boolean isWarnEnabled(Marker marker) {
        return isLevelEnabled(Level.WARN, l -> l.isWarnEnabled(marker));
    }

    @Override
    public boolean isErrorEnabled() {
        return isLevelEnabled(Level.ERROR, Logger::isErrorEnabled);
    }

    @Override
    public boolean isErrorEnabled(Marker marker) {
        return isLevelEnabled(Level.ERROR, l -> l.isErrorEnabled(marker));
    }
}
