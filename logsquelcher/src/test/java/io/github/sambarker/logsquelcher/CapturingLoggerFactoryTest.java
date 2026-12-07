package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.Test;
import org.slf4j.ILoggerFactory;
import org.slf4j.Marker;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.helpers.AbstractLogger;
import org.slf4j.spi.LoggingEventAware;
import org.slf4j.spi.LoggingEventBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class CapturingLoggerFactoryTest {

    @Test
    void replayForwardsEventToRealBackendLogger() {
        // Given
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new StubBackendLogger(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate);
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello", null, null,
                System.currentTimeMillis(), "main", null);

        // When
        factory.replay(event);

        // Then
        assertThat(received)
                .extracting(LoggingEvent::getMessage)
                .containsExactly("hello");
    }

    @Test
    void replaySkipsEventWhenBackendLevelDisablesIt() {
        // Given
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new WarnOnlyStubLogger(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate);
        LoggingEvent infoEvent = new LogSquelcherLoggingEvent(Level.INFO, "com.example.Foo", "filtered", null, null,
                System.currentTimeMillis(), "main", null);

        // When
        factory.replay(infoEvent);

        // Then
        assertThat(received)
                .as("INFO event should not be forwarded to a WARN-only backend")
                .isEmpty();
    }

    @Test
    void replayIsNoOpWhenNoDelegatePresent() {
        // Given
        CapturingLoggerFactory factory = new CapturingLoggerFactory(null);
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello", null, null,
                System.currentTimeMillis(), "main", null);

        // When / Then
        assertThatCode(() -> factory.replay(event)).doesNotThrowAnyException();
    }

    @Test
    void replayIsNoOpWhenRealLoggerIsNotLoggingEventAware() {
        // Given
        ILoggerFactory delegate = name -> new NonLoggingEventAwareLogger(name);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate);
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello", null, null,
                System.currentTimeMillis(), "main", null);

        // When / Then
        assertThatCode(() -> factory.replay(event)).doesNotThrowAnyException();
    }

    @Test
    void isEnabledDelegatesToRealLogger() {
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new WarnOnlyStubLogger(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate);
        var logger = factory.getLogger("com.example.Foo");

        assertThat(logger.isTraceEnabled()).isFalse();
        assertThat(logger.isDebugEnabled()).isFalse();
        assertThat(logger.isInfoEnabled()).isFalse();
        assertThat(logger.isWarnEnabled()).isTrue();
        assertThat(logger.isErrorEnabled()).isTrue();
    }

    @Test
    void isEnabledReturnsTrueWhenNoDelegatePresent() {
        CapturingLoggerFactory factory = new CapturingLoggerFactory(null);
        var logger = factory.getLogger("com.example.Foo");

        assertThat(logger.isTraceEnabled()).isTrue();
        assertThat(logger.isDebugEnabled()).isTrue();
        assertThat(logger.isWarnEnabled()).isTrue();
    }

    @Test
    void getLoggerReturnsSeparateCapturingLoggerPerName() {
        // Given
        CapturingLoggerFactory factory = new CapturingLoggerFactory(null);

        // When
        var a = factory.getLogger("a");
        var b = factory.getLogger("b");
        var a2 = factory.getLogger("a");

        // Then
        assertThat(a).isNotSameAs(b);
        assertThat(a2).isSameAs(a);
    }

    @Test
    void replayReDrivesFluentApiWhenBackendIsNotLoggingEventAware() {
        // Given — a backend shaped like log4j2's Log4jLogger: not LoggingEventAware,
        // but supplying its own fluent event builder
        RecordingEventBuilder builder = new RecordingEventBuilder();
        ILoggerFactory delegate = name -> new FluentBackendLogger(name, builder);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate);
        RuntimeException boom = new RuntimeException("boom");
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello {}",
                new Object[]{"world"}, boom, System.currentTimeMillis(), "main",
                List.of(new KeyValuePair("requestId", "abc-123")));

        // When
        factory.replay(event);

        // Then
        assertThat(builder.keyValuePairs)
                .singleElement()
                .satisfies(kv -> {
                    assertThat(kv.key).isEqualTo("requestId");
                    assertThat(kv.value).isEqualTo("abc-123");
                });
        assertThat(builder.message).isEqualTo("hello {}");
        assertThat(builder.arguments).containsExactly("world");
        assertThat(builder.cause).isSameAs(boom);
    }

    // --- test doubles ---

    private static class StubBackendLogger extends AbstractLogger implements LoggingEventAware {
        private final List<LoggingEvent> received;

        StubBackendLogger(String name, List<LoggingEvent> received) {
            this.name = name;
            this.received = received;
        }

        @Override
        public void log(LoggingEvent event) {
            received.add(event);
        }

        @Override
        protected void handleNormalizedLoggingCall(Level level, Marker marker,
                String msg, Object[] args, Throwable t) {
        }

        @Override public String getFullyQualifiedCallerName() { return null; }
        @Override public boolean isTraceEnabled() { return true; }
        @Override public boolean isTraceEnabled(Marker m) { return true; }
        @Override public boolean isDebugEnabled() { return true; }
        @Override public boolean isDebugEnabled(Marker m) { return true; }
        @Override public boolean isInfoEnabled() { return true; }
        @Override public boolean isInfoEnabled(Marker m) { return true; }
        @Override public boolean isWarnEnabled() { return true; }
        @Override public boolean isWarnEnabled(Marker m) { return true; }
        @Override public boolean isErrorEnabled() { return true; }
        @Override public boolean isErrorEnabled(Marker m) { return true; }
    }

    private static class WarnOnlyStubLogger extends AbstractLogger implements LoggingEventAware {
        private final List<LoggingEvent> received;

        WarnOnlyStubLogger(String name, List<LoggingEvent> received) {
            this.name = name;
            this.received = received;
        }

        @Override
        public void log(LoggingEvent event) {
            received.add(event);
        }

        @Override
        protected void handleNormalizedLoggingCall(Level level, Marker marker,
                String msg, Object[] args, Throwable t) {
        }

        @Override public String getFullyQualifiedCallerName() { return null; }
        @Override public boolean isTraceEnabled() { return false; }
        @Override public boolean isTraceEnabled(Marker m) { return false; }
        @Override public boolean isDebugEnabled() { return false; }
        @Override public boolean isDebugEnabled(Marker m) { return false; }
        @Override public boolean isInfoEnabled() { return false; }
        @Override public boolean isInfoEnabled(Marker m) { return false; }
        @Override public boolean isWarnEnabled() { return true; }
        @Override public boolean isWarnEnabled(Marker m) { return true; }
        @Override public boolean isErrorEnabled() { return true; }
        @Override public boolean isErrorEnabled(Marker m) { return true; }
    }

    private static class NonLoggingEventAwareLogger extends AbstractLogger {
        NonLoggingEventAwareLogger(String name) { this.name = name; }

        @Override
        protected void handleNormalizedLoggingCall(Level level, Marker marker,
                String msg, Object[] args, Throwable t) {
        }

        @Override public String getFullyQualifiedCallerName() { return null; }
        @Override public boolean isTraceEnabled() { return true; }
        @Override public boolean isTraceEnabled(Marker m) { return true; }
        @Override public boolean isDebugEnabled() { return true; }
        @Override public boolean isDebugEnabled(Marker m) { return true; }
        @Override public boolean isInfoEnabled() { return true; }
        @Override public boolean isInfoEnabled(Marker m) { return true; }
        @Override public boolean isWarnEnabled() { return true; }
        @Override public boolean isWarnEnabled(Marker m) { return true; }
        @Override public boolean isErrorEnabled() { return true; }
        @Override public boolean isErrorEnabled(Marker m) { return true; }
    }

    /** Mimics log4j2's Log4jLogger: not LoggingEventAware, fluent API via its own builder. */
    private static class FluentBackendLogger extends AbstractLogger {
        private final RecordingEventBuilder builder;

        FluentBackendLogger(String name, RecordingEventBuilder builder) {
            this.name = name;
            this.builder = builder;
        }

        @Override
        public LoggingEventBuilder makeLoggingEventBuilder(Level level) {
            return builder;
        }

        @Override
        protected void handleNormalizedLoggingCall(Level level, Marker marker,
                String msg, Object[] args, Throwable t) {
        }

        @Override public String getFullyQualifiedCallerName() { return null; }
        @Override public boolean isTraceEnabled() { return true; }
        @Override public boolean isTraceEnabled(Marker m) { return true; }
        @Override public boolean isDebugEnabled() { return true; }
        @Override public boolean isDebugEnabled(Marker m) { return true; }
        @Override public boolean isInfoEnabled() { return true; }
        @Override public boolean isInfoEnabled(Marker m) { return true; }
        @Override public boolean isWarnEnabled() { return true; }
        @Override public boolean isWarnEnabled(Marker m) { return true; }
        @Override public boolean isErrorEnabled() { return true; }
        @Override public boolean isErrorEnabled(Marker m) { return true; }
    }

    private static class RecordingEventBuilder implements LoggingEventBuilder {
        final List<KeyValuePair> keyValuePairs = new ArrayList<>();
        String message;
        Object[] arguments;
        Throwable cause;

        @Override public LoggingEventBuilder setCause(Throwable cause) { this.cause = cause; return this; }
        @Override public LoggingEventBuilder addMarker(Marker marker) { return this; }
        @Override public LoggingEventBuilder addArgument(Object p) { return this; }
        @Override public LoggingEventBuilder addArgument(Supplier<?> objectSupplier) { return this; }
        @Override public LoggingEventBuilder addKeyValue(String key, Object value) {
            keyValuePairs.add(new KeyValuePair(key, value));
            return this;
        }
        @Override public LoggingEventBuilder addKeyValue(String key, Supplier<Object> valueSupplier) { return this; }
        @Override public LoggingEventBuilder setMessage(String message) { this.message = message; return this; }
        @Override public LoggingEventBuilder setMessage(Supplier<String> messageSupplier) { return this; }
        @Override public void log() { }
        @Override public void log(String message) { this.message = message; }
        @Override public void log(String message, Object arg) { this.message = message; }
        @Override public void log(String message, Object arg0, Object arg1) { this.message = message; }
        @Override public void log(String message, Object... args) {
            this.message = message;
            this.arguments = args;
        }
        @Override public void log(Supplier<String> messageSupplier) { }
    }
}
