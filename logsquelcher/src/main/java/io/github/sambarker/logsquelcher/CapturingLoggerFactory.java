package io.github.sambarker.logsquelcher;

import org.slf4j.ILoggerFactory;
import org.slf4j.Logger;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.LoggingEvent;
import org.slf4j.spi.LoggingEventAware;
import org.slf4j.spi.LoggingEventBuilder;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

class CapturingLoggerFactory implements ILoggerFactory {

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

    static void forward(Logger real, LoggingEvent event) {
        if (!real.isEnabledForLevel(event.getLevel())) {
            return;
        }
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
    }
}
