package io.github.sambarker.logsquelcher;

import org.slf4j.ILoggerFactory;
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

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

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
    private final ConcurrentMap<String, CapturingLogger> loggers = new ConcurrentHashMap<>();

    CapturingLoggerFactory(ILoggerFactory delegate) {
        this.delegate = delegate;
    }

    ILoggerFactory getDelegate() {
        return delegate;
    }

    @Override
    public Logger getLogger(String name) {
        return loggers.computeIfAbsent(name, n -> {
            Logger real = delegate != null ? delegate.getLogger(n) : null;
            return new CapturingLogger(n, real);
        });
    }

    void replay(LoggingEvent event) {
        if (delegate == null) {
            return;
        }
        forward(delegate.getLogger(event.getLoggerName()), event);
    }

    boolean wouldDrop(LoggingEvent event) {
        return delegate != null && wouldDrop(delegate.getLogger(event.getLoggerName()), event);
    }

    static boolean wouldDrop(Logger real, LoggingEvent event) {
        return !real.isEnabledForLevel(event.getLevel())
                && !isEnabledWithMarker(real, event.getLevel(), EffectiveLogLevelMarker.INSTANCE);
    }

    static ForwardResult forward(Logger real, LoggingEvent event) {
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
            emitForcedViaLevelCall(real, event);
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
        return event instanceof LogSquelcherLoggingEvent own
                ? own.withMarker(EffectiveLogLevelMarker.INSTANCE)
                : new LogSquelcherLoggingEvent(event.getLevel(), event.getLoggerName(),
                        event.getMessage(), event.getArgumentArray(), event.getThrowable(),
                        event.getTimeStamp(), event.getThreadName(), event.getKeyValuePairs(),
                        List.of(EffectiveLogLevelMarker.INSTANCE));
    }

    /**
     * Key-value pairs cannot ride this path: the marker-carrying entry points take no
     * key-value pairs.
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
