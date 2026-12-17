package io.github.sambarker.logsquelcher;

import org.slf4j.ILoggerFactory;
import org.slf4j.MDC;
import org.slf4j.Logger;
import org.slf4j.Marker;
import org.slf4j.MarkerFactory;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.helpers.FormattingTuple;
import org.slf4j.helpers.MessageFormatter;
import org.slf4j.spi.LocationAwareLogger;
import org.slf4j.spi.LoggingEventAware;
import org.slf4j.spi.LoggingEventBuilder;
import org.slf4j.spi.MDCAdapter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;

class CapturingLoggerFactory implements ILoggerFactory {

    // This class loads while SLF4J is still initializing; MarkerFactory binds its provider on
    // first use, so defer that until a marker is actually needed
    private static final class EffectiveLogLevelMarker {
        static final Marker INSTANCE = MarkerFactory.getMarker(EffectiveLogLevel.MARKER_NAME);
    }

    enum ForwardResult {
        PASSTHROUGH, FORCED, DROPPED
    }

    private final ILoggerFactory delegate;
    private final MDCAdapter mdcAdapter;
    private final ConcurrentMap<String, CapturingLogger> loggers = new ConcurrentHashMap<>();

    /**
     * Default MDC wiring: the globally bound SLF4J adapter. Production always passes the
     * provider's delegating adapter explicitly; this convenience form exists so simple setups
     * need no wiring.
     */
    CapturingLoggerFactory(ILoggerFactory delegate) {
        this(delegate, MDC.getMDCAdapter());
    }

    CapturingLoggerFactory(ILoggerFactory delegate, MDCAdapter mdcAdapter) {
        this.delegate = delegate;
        this.mdcAdapter = Objects.requireNonNull(mdcAdapter, "mdcAdapter");
    }

    ILoggerFactory getDelegate() {
        return delegate;
    }

    @Override
    public Logger getLogger(String name) {
        return loggers.computeIfAbsent(name, n -> {
            Logger real = delegate != null ? delegate.getLogger(n) : null;
            return new CapturingLogger(n, real, mdcAdapter);
        });
    }

    void replay(LoggingEvent event) {
        if (delegate == null) {
            return;
        }
        forward(delegate.getLogger(event.getLoggerName()), event, mdcAdapter);
    }

    boolean wouldDrop(LoggingEvent event) {
        return delegate != null && withMdc(mdcAdapter, capturedMdc(event),
                () -> wouldDrop(delegate.getLogger(event.getLoggerName()), event));
    }

    static boolean wouldDrop(Logger real, LoggingEvent event) {
        return !real.isEnabledForLevel(event.getLevel())
                && !isEnabledWithMarker(real, event.getLevel(), EffectiveLogLevelMarker.INSTANCE);
    }

    /**
     * Delivers the event to the delegate. Backends resolve MDC from the thread, never from the
     * event, so around the forward call the captured snapshot is installed on the delegate's MDC
     * adapter and the previous context restored afterwards — a replayed event must render the
     * MDC that was on the capturing thread, not whatever the replay thread happens to carry.
     */
    static ForwardResult forward(Logger real, LoggingEvent event, MDCAdapter mdcAdapter) {
        return withMdc(mdcAdapter, capturedMdc(event),
                () -> doForward(real, event, mdcAdapter));
    }

    private static Map<String, String> capturedMdc(LoggingEvent event) {
        return event instanceof LogSquelcherLoggingEvent own ? own.mdc() : null;
    }

    /**
     * Runs {@code body} with {@code mdc} installed on {@code adapter}, restoring the previous
     * context afterwards. A {@code null} map means "no MDC" and is installed as
     * {@code adapter.clear()} — log4j2's adapter rejects {@code setContextMap(null)} — which
     * also masks whatever context the calling thread carries. If the current context already
     * equals {@code mdc} (the realtime case, where capture and forward happen on the same
     * thread back to back) nothing is installed at all.
     */
    private static <T> T withMdc(MDCAdapter adapter, Map<String, String> mdc, Supplier<T> body) {
        Map<String, String> previous = adapter.getCopyOfContextMap();
        if (mdc == null ? previous == null : mdc.equals(previous)) {
            return body.get();
        }
        if (mdc != null) {
            adapter.setContextMap(mdc);
        } else {
            adapter.clear();
        }
        try {
            return body.get();
        } finally {
            if (previous != null) {
                adapter.setContextMap(previous);
            } else {
                adapter.clear();
            }
        }
    }

    private static ForwardResult doForward(Logger real, LoggingEvent event, MDCAdapter mdcAdapter) {
        if (real.isEnabledForLevel(event.getLevel())) {
            if (real instanceof LoggingEventAware lea) {
                lea.log(event);
            } else {
                // Re-drive the call through the delegate's fluent API so backends with their own
                // fluent support (e.g. log4j2's Log4jLogger) receive key-value pairs natively.
                // Backends without such support fall back to SLF4J's own degradation, which
                // merges key-value pairs into the message text.
                LoggingEventBuilder builder = real.atLevel(event.getLevel());
                if (event.getKeyValuePairs() != null) {
                    for (KeyValuePair kvp : event.getKeyValuePairs()) {
                        builder.addKeyValue(kvp.key, kvp.value);
                    }
                }
                if (event.getThrowable() != null) {
                    builder.setCause(event.getThrowable());
                }
                Object[] arguments = event.getArgumentArray();
                if (arguments == null || arguments.length == 0) {
                    builder.log(event.getMessage());
                } else {
                    builder.log(event.getMessage(), arguments);
                }
            }
            return ForwardResult.PASSTHROUGH;
        }
        // The event was enabled only by @EffectiveLogLevel. Probe the backend with the marker:
        // filters run before the logger-level check on both log4j2 and logback, so a filter
        // configured to accept this marker lets the event through even at this level.
        Level level = event.getLevel();
        if (!isEnabledWithMarker(real, level, EffectiveLogLevelMarker.INSTANCE)) {
            return ForwardResult.DROPPED;
        }
        if (real instanceof LoggingEventAware lea) {
            lea.log(forcedWithMarker(event));
        } else {
            emitForcedViaLevelCall(real, event, mdcAdapter);
        }
        return ForwardResult.FORCED;
    }

    private static boolean isEnabledWithMarker(Logger real, Level level, Marker marker) {
        return switch (level) {
            case TRACE -> real.isTraceEnabled(marker);
            case DEBUG -> real.isDebugEnabled(marker);
            case INFO -> real.isInfoEnabled(marker);
            case WARN -> real.isWarnEnabled(marker);
            case ERROR -> real.isErrorEnabled(marker);
        };
    }

    private static LoggingEvent forcedWithMarker(LoggingEvent event) {
        // The event was not captured by logsquelcher, so no thread snapshot exists for it;
        // attribute the forced replay to the emitting thread.
        return event instanceof LogSquelcherLoggingEvent own
                ? own.withMarker(EffectiveLogLevelMarker.INSTANCE)
                : new LogSquelcherLoggingEvent(event.getLevel(), event.getLoggerName(),
                        event.getMessage(), event.getArgumentArray(), event.getThrowable(),
                        event.getTimeStamp(), ThreadIdentity.current(), event.getKeyValuePairs(),
                        List.of(EffectiveLogLevelMarker.INSTANCE), null);
    }

    /**
     * Delivers key-value pairs on the forced non-{@code LoggingEventAware} path the way the
     * backend's own fluent builder would: through the delegate's MDC, restored around the call.
     */
    private static void emitForcedViaLevelCall(Logger real, LoggingEvent event,
            MDCAdapter mdcAdapter) {
        List<KeyValuePair> keyValuePairs = event.getKeyValuePairs();
        if (keyValuePairs == null || keyValuePairs.isEmpty()) {
            emitForcedViaLevelCall(real, event);
            return;
        }
        // Layer the key-value pairs on top of the context the outer scope installed
        withMdc(mdcAdapter, layeredContext(mdcAdapter, keyValuePairs), () -> {
            emitForcedViaLevelCall(real, event);
            return null;
        });
    }

    private static Map<String, String> layeredContext(MDCAdapter mdcAdapter, List<KeyValuePair> keyValuePairs) {
        Map<String, String> merged = new LinkedHashMap<>();
        Map<String, String> current = mdcAdapter.getCopyOfContextMap();
        if (current != null) {
            merged.putAll(current);
        }
        for (KeyValuePair kvp : keyValuePairs) {
            merged.put(kvp.key, String.valueOf(kvp.value));
        }
        return merged;
    }

    /**
     * The marker-carrying entry points take no key-value pairs; they ride the MDC wrap above
     * when possible or are dropped here.
     */
    private static void emitForcedViaLevelCall(Logger real, LoggingEvent event) {
        Marker marker = EffectiveLogLevelMarker.INSTANCE;
        String message = event.getMessage();
        Level level = event.getLevel();
        if (real instanceof LocationAwareLogger la) {
            la.log(marker, CapturingLoggerFactory.class.getName(), levelInt(level), message,
                    event.getArgumentArray(), event.getThrowable());
            return;
        }
        // Without an array-taking, marker-carrying entry point the message is pre-formatted,
        // the way SLF4J's own bridges degrade for backends without LocationAwareLogger.
        FormattingTuple tuple = MessageFormatter.arrayFormat(message,
                event.getArgumentArray(), event.getThrowable());
        if (tuple.getThrowable() != null) {
            switch (level) {
                case TRACE -> real.trace(marker, tuple.getMessage(), tuple.getThrowable());
                case DEBUG -> real.debug(marker, tuple.getMessage(), tuple.getThrowable());
                case INFO -> real.info(marker, tuple.getMessage(), tuple.getThrowable());
                case WARN -> real.warn(marker, tuple.getMessage(), tuple.getThrowable());
                case ERROR -> real.error(marker, tuple.getMessage(), tuple.getThrowable());
            }
        } else {
            switch (level) {
                case TRACE -> real.trace(marker, tuple.getMessage());
                case DEBUG -> real.debug(marker, tuple.getMessage());
                case INFO -> real.info(marker, tuple.getMessage());
                case WARN -> real.warn(marker, tuple.getMessage());
                case ERROR -> real.error(marker, tuple.getMessage());
            }
        }
    }

    private static int levelInt(Level level) {
        return switch (level) {
            case TRACE -> LocationAwareLogger.TRACE_INT;
            case DEBUG -> LocationAwareLogger.DEBUG_INT;
            case INFO -> LocationAwareLogger.INFO_INT;
            case WARN -> LocationAwareLogger.WARN_INT;
            case ERROR -> LocationAwareLogger.ERROR_INT;
        };
    }
}
