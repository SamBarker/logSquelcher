package io.github.sambarker.logsquelcher;

import io.github.sambarker.logsquelcher.fixture.AbstractTestLogger;
import org.junit.jupiter.api.Test;
import org.slf4j.ILoggerFactory;
import org.slf4j.Marker;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.helpers.MessageFormatter;
import org.slf4j.spi.LoggingEventAware;
import org.slf4j.spi.LoggingEventBuilder;
import org.slf4j.spi.MDCAdapter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.entry;

class CapturingLoggerFactoryTest {

    @Test
    void replayForwardsEventToRealBackendLogger() {
        // Given
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new StubBackendLogger(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello", null, null,
                System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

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
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        LoggingEvent infoEvent = new LogSquelcherLoggingEvent(Level.INFO, "com.example.Foo", "filtered", null, null,
                System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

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
        CapturingLoggerFactory factory = new CapturingLoggerFactory(null, new LocalMDCAdapter());
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello", null, null,
                System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

        // When / Then
        assertThatCode(() -> factory.replay(event)).doesNotThrowAnyException();
    }

    @Test
    void replayIsNoOpWhenRealLoggerIsNotLoggingEventAware() {
        // Given
        ILoggerFactory delegate = name -> new NonLoggingEventAwareLogger(name);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello", null, null,
                System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

        // When / Then
        assertThatCode(() -> factory.replay(event)).doesNotThrowAnyException();
    }

    @Test
    void isEnabledDelegatesToRealLogger() {
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new WarnOnlyStubLogger(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        var logger = factory.getLogger("com.example.Foo");

        assertThat(logger.isTraceEnabled()).isFalse();
        assertThat(logger.isDebugEnabled()).isFalse();
        assertThat(logger.isInfoEnabled()).isFalse();
        assertThat(logger.isWarnEnabled()).isTrue();
        assertThat(logger.isErrorEnabled()).isTrue();
    }

    @Test
    void isEnabledReturnsTrueWhenNoDelegatePresent() {
        CapturingLoggerFactory factory = new CapturingLoggerFactory(null, new LocalMDCAdapter());
        var logger = factory.getLogger("com.example.Foo");

        assertThat(logger.isTraceEnabled()).isTrue();
        assertThat(logger.isDebugEnabled()).isTrue();
        assertThat(logger.isWarnEnabled()).isTrue();
    }

    @Test
    void getLoggerReturnsSeparateCapturingLoggerPerName() {
        // Given
        CapturingLoggerFactory factory = new CapturingLoggerFactory(null, new LocalMDCAdapter());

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
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        RuntimeException boom = new RuntimeException("boom");
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "hello {}",
                new Object[]{"world"}, boom, System.currentTimeMillis(), new ThreadIdentity("main", 1L),
                List.of(new KeyValuePair("requestId", "abc-123")), null, null);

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

    @Test
    void shouldCarryMarkerOnForcedReplayToEventAwareBackend() {
        // Given — an INFO backend whose filters accept the marker, like logback with a
        // MarkerFilter turbo filter
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new MarkerAwareEventAwareBackend(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.DEBUG, "com.example.Foo",
                "forced debug", null, null, System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

        // When
        CapturingLoggerFactory.ForwardResult result = CapturingLoggerFactory.forward(
                delegate.getLogger("com.example.Foo"), event, new LocalMDCAdapter());

        // Then
        assertThat(result).isEqualTo(CapturingLoggerFactory.ForwardResult.FORCED);
        assertThat(received)
                .singleElement()
                .satisfies(forced -> assertThat(forced.getMarkers())
                        .singleElement()
                        .extracting(Marker::getName)
                        .isEqualTo(EffectiveLogLevel.MARKER_NAME));
    }

    @Test
    void shouldReplayUnforcedEventWithoutMarker() {
        // Given
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new StubBackendLogger(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.INFO, "com.example.Foo",
                "plain info", null, null, System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

        // When
        CapturingLoggerFactory.ForwardResult result = CapturingLoggerFactory.forward(
                delegate.getLogger("com.example.Foo"), event, new LocalMDCAdapter());

        // Then
        assertThat(result).isEqualTo(CapturingLoggerFactory.ForwardResult.PASSTHROUGH);
        assertThat(received)
                .singleElement()
                .satisfies(passedThrough -> {
                    assertThat(passedThrough.getMessage()).isEqualTo("plain info");
                    assertThat(passedThrough.getMarkers()).isNull();
                });
    }

    @Test
    void shouldDropForcedEventWhenBackendRejectsMarker() {
        // Given — an INFO backend that, like slf4j-simple, ignores markers
        List<LoggingEvent> received = new ArrayList<>();
        ILoggerFactory delegate = name -> new WarnOnlyStubLogger(name, received);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.DEBUG, "com.example.Foo",
                "unwelcome debug", null, null, System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

        // When
        CapturingLoggerFactory.ForwardResult result = CapturingLoggerFactory.forward(
                delegate.getLogger("com.example.Foo"), event, new LocalMDCAdapter());

        // Then
        assertThat(result).isEqualTo(CapturingLoggerFactory.ForwardResult.DROPPED);
        assertThat(received).isEmpty();
    }

    @Test
    void shouldCarryMarkerOnForcedReplayViaLevelCallToNonAwareBackend() {
        // Given — a marker-aware backend that is neither LoggingEventAware nor
        // LocationAwareLogger, so the forced call degrades to the marker-carrying level call
        List<NormalizedCall> calls = new ArrayList<>();
        ILoggerFactory delegate = name -> new RecordingNonAwareBackend(name, calls);
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, new LocalMDCAdapter());
        RuntimeException boom = new RuntimeException("boom");
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.DEBUG, "com.example.Foo",
                "forced {} {}", new Object[]{"big", "world"}, boom,
                System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);

        // When
        CapturingLoggerFactory.ForwardResult result = CapturingLoggerFactory.forward(
                delegate.getLogger("com.example.Foo"), event, new LocalMDCAdapter());

        // Then
        assertThat(result).isEqualTo(CapturingLoggerFactory.ForwardResult.FORCED);
        assertThat(calls).singleElement().satisfies(call -> {
            assertThat(call.level).isEqualTo(Level.DEBUG);
            assertThat(call.marker.getName()).isEqualTo(EffectiveLogLevel.MARKER_NAME);
            assertThat(call.formattedMessage).isEqualTo("forced big world");
            assertThat(call.throwable).isSameAs(boom);
        });
    }

    @Test
    void shouldRestoreDelegateMdcAfterForcedReplayWithKeyValuePairs() {
        // Given — a marker-aware non-LocationAware backend fed by the delegate's MDC adapter,
        // carrying some context of its own. The event was captured with no MDC, so during the
        // forward the delegate's own context is masked; the forced call sees exactly the
        // key-value pairs layered onto the captured (empty) snapshot.
        RecordingMdcAdapter delegateMdc = new RecordingMdcAdapter();
        delegateMdc.put("runtime", "kept-by-restore");
        List<NormalizedCall> calls = new ArrayList<>();
        List<Map<String, String>> contextAtCall = new ArrayList<>();
        ILoggerFactory delegate = name -> new RecordingNonAwareBackend(name, calls) {
            @Override
            protected void handleNormalizedLoggingCall(Level level, Marker marker,
                    String messagePattern, Object[] arguments, Throwable throwable) {
                contextAtCall.add(delegateMdc.getCopyOfContextMap());
                super.handleNormalizedLoggingCall(level, marker, messagePattern, arguments, throwable);
            }
        };
        CapturingLoggerFactory factory = new CapturingLoggerFactory(delegate, delegateMdc);
        LoggingEvent event = new LogSquelcherLoggingEvent(Level.DEBUG, "com.example.Foo",
                "forced with kv", null, null, System.currentTimeMillis(), new ThreadIdentity("main", 1L),
                List.of(new KeyValuePair("requestId", "abc-123")), null, null);

        // When
        factory.replay(event);

        // Then
        assertThat(calls).singleElement()
                .satisfies(call -> assertThat(call.marker.getName()).isEqualTo(EffectiveLogLevel.MARKER_NAME));
        assertThat(contextAtCall).singleElement()
                .satisfies(context -> assertThat(context)
                        .containsExactly(entry("requestId", "abc-123")));
        assertThat(delegateMdc.getCopyOfContextMap())
                .doesNotContainKey("requestId")
                .containsEntry("runtime", "kept-by-restore");
    }

    // --- test doubles ---

    private static class StubBackendLogger extends AbstractTestLogger implements LoggingEventAware {
        private final List<LoggingEvent> received;

        StubBackendLogger(String name, List<LoggingEvent> received) {
            super(name);
            this.received = received;
        }

        @Override
        public void log(LoggingEvent event) {
            received.add(event);
        }
    }

    /** Model of logback with an ACCEPT-on-marker turbo filter: INFO-only, marker passes. */
    private static class MarkerAwareEventAwareBackend extends AbstractTestLogger implements LoggingEventAware {
        private final List<LoggingEvent> received;

        MarkerAwareEventAwareBackend(String name, List<LoggingEvent> received) {
            super(EnumSet.of(Level.INFO, Level.WARN, Level.ERROR), name);
            this.received = received;
        }

        @Override
        protected boolean acceptsMarker(Marker marker) {
            return EffectiveLogLevel.MARKER_NAME.equals(marker.getName());
        }

        @Override
        public void log(LoggingEvent event) {
            received.add(event);
        }
    }

    private record NormalizedCall(Level level, Marker marker, String formattedMessage, Throwable throwable) {
    }

    private static class RecordingNonAwareBackend extends AbstractTestLogger {
        private final List<NormalizedCall> calls;

        RecordingNonAwareBackend(String name, List<NormalizedCall> calls) {
            super(EnumSet.of(Level.INFO, Level.WARN, Level.ERROR), name);
            this.calls = calls;
        }

        @Override
        protected boolean acceptsMarker(Marker marker) {
            return EffectiveLogLevel.MARKER_NAME.equals(marker.getName());
        }

        @Override
        protected void handleNormalizedLoggingCall(Level level, Marker marker,
                String messagePattern, Object[] arguments, Throwable throwable) {
            var formatted = MessageFormatter.arrayFormat(messagePattern, arguments).getMessage();
            calls.add(new NormalizedCall(level, marker, formatted, throwable));
        }
    }

    private static class RecordingMdcAdapter implements MDCAdapter {
        private final Map<String, String> context = new HashMap<>();

        @Override public void put(String key, String val) {
            context.put(key, val);
        }

        @Override public String get(String key) {
            return context.get(key);
        }

        @Override public void remove(String key) {
            context.remove(key);
        }

        @Override public void clear() {
            context.clear();
        }

        @Override public Map<String, String> getCopyOfContextMap() {
            return new HashMap<>(context);
        }

        @Override public void setContextMap(Map<String, String> contextMap) {
            context.clear();
            context.putAll(contextMap);
        }

        @Override public void pushByKey(String key, String value) {
        }

        @Override public String popByKey(String key) {
            return null;
        }

        @Override public Deque<String> getCopyOfDequeByKey(String key) {
            return new ArrayDeque<>();
        }

        @Override public void clearDequeByKey(String key) {
        }
    }

    private static class WarnOnlyStubLogger extends AbstractTestLogger implements LoggingEventAware {
        private final List<LoggingEvent> received;

        WarnOnlyStubLogger(String name, List<LoggingEvent> received) {
            super(EnumSet.of(Level.WARN, Level.ERROR), name);
            this.received = received;
        }

        @Override
        public void log(LoggingEvent event) {
            received.add(event);
        }
    }

    private static class NonLoggingEventAwareLogger extends AbstractTestLogger {
        NonLoggingEventAwareLogger(String name) {
            super(name);
        }
    }

    /** Mimics log4j2's Log4jLogger: not LoggingEventAware, fluent API via its own builder. */
    private static class FluentBackendLogger extends AbstractTestLogger {
        private final RecordingEventBuilder builder;

        FluentBackendLogger(String name, RecordingEventBuilder builder) {
            super(name);
            this.builder = builder;
        }

        @Override
        public LoggingEventBuilder makeLoggingEventBuilder(Level level) {
            return builder;
        }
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
