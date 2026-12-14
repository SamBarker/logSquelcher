package io.github.sambarker.logsquelcher;

import io.github.sambarker.logsquelcher.fixture.AbstractTestLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.spi.LoggingEventAware;
import org.slf4j.spi.MDCAdapter;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;

class MdcReplayTest {

    private final LocalMDCAdapter adapter = new LocalMDCAdapter();

    @BeforeEach
    void setUp() {
        EventBuffer.reset();
    }

    @AfterEach
    void tearDown() {
        EventBuffer.reset();
    }

    @Test
    void shouldSnapshotMdcAndThreadAtCaptureTime() {
        adapter.put("requestId", "abc-123");
        var logger = new CapturingLogger("com.example.Foo", new RecordingMdcLogger(adapter), adapter);

        logger.warn("captured message");

        var captured = singleCapturedEvent();
        assertThat(captured).isInstanceOf(LogSquelcherLoggingEvent.class);
        var own = (LogSquelcherLoggingEvent) captured;
        assertThat(own.mdc()).containsExactly(entry("requestId", "abc-123"));
        assertThat(own.threadId()).isEqualTo(Thread.currentThread().getId());
        assertThat(captured.getThreadName()).isEqualTo(Thread.currentThread().getName());
    }

    @Test
    void shouldNotChangeSnapshotWhenMdcMutatesAfterCapture() {
        adapter.put("requestId", "abc-123");
        var logger = new CapturingLogger("com.example.Foo", new RecordingMdcLogger(adapter), adapter);
        logger.warn("captured message");

        adapter.clear();
        adapter.put("requestId", "mutated");

        var own = (LogSquelcherLoggingEvent) singleCapturedEvent();
        assertThat(own.mdc()).containsExactly(entry("requestId", "abc-123"));
    }

    @Test
    void shouldCaptureNullMdcWhenAdapterHadNoValues() {
        var logger = new CapturingLogger("com.example.Foo", new RecordingMdcLogger(adapter), adapter);

        logger.warn("no mdc here");

        var own = (LogSquelcherLoggingEvent) singleCapturedEvent();
        assertThat(own.mdc()).isNull();
    }

    @Test
    void forwardShouldInstallCapturedMdcAndRestorePreviousContext() {
        adapter.put("requestId", "abc-123");
        var spy = new RecordingMdcLogger(adapter);
        var logger = new CapturingLogger("com.example.Foo", spy, adapter);
        logger.warn("message");
        adapter.clear();
        adapter.setContextMap(Map.of("stale", "replay-thread-value"));

        CapturingLoggerFactory.forward(spy, singleCapturedEvent(), adapter);

        assertThat(spy.mdcDuringCall).singleElement()
                .isEqualTo(Map.of("requestId", "abc-123"));
        assertThat(adapter.getCopyOfContextMap())
                .containsExactly(entry("stale", "replay-thread-value"));
    }

    @Test
    void forwardShouldMaskExistingContextWhenEventCapturedNoMdc() {
        var spy = new RecordingMdcLogger(adapter);
        var event = new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo", "message",
                null, null, 1L, "capture-thread", null, null);
        adapter.setContextMap(Map.of("stale", "replay-thread-value"));

        CapturingLoggerFactory.forward(spy, event, adapter);

        assertThat(spy.mdcDuringCall).singleElement()
                .satisfies(mdc -> assertThat(mdc).isNotNull().isEmpty());
        assertThat(adapter.getCopyOfContextMap())
                .containsExactly(entry("stale", "replay-thread-value"));
    }

    @Test
    void forwardShouldRestorePreviousContextWhenBackendThrows() {
        adapter.put("requestId", "abc-123");
        var spy = new RecordingMdcLogger(adapter);
        var logger = new CapturingLogger("com.example.Foo", spy, adapter);
        logger.warn("message");
        adapter.clear();
        adapter.setContextMap(Map.of("stale", "replay-thread-value"));
        spy.throwOnLog = new RuntimeException("backend exploded");

        assertThatThrownBy(() -> CapturingLoggerFactory.forward(spy, singleCapturedEvent(), adapter))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("backend");

        assertThat(adapter.getCopyOfContextMap())
                .containsExactly(entry("stale", "replay-thread-value"));
    }

    private LoggingEvent singleCapturedEvent() {
        List<LoggingEvent> events = EventBuffer.extractWindow(0, Long.MAX_VALUE).stream()
                .map(CapturedEvent::loggingEvent)
                .toList();
        assertThat(events).hasSize(1);
        return events.get(0);
    }

    private static final class RecordingMdcLogger extends AbstractTestLogger implements LoggingEventAware {
        final List<Map<String, String>> mdcDuringCall = new ArrayList<>();
        private final MDCAdapter adapter;
        RuntimeException throwOnLog;

        RecordingMdcLogger(MDCAdapter adapter) {
            super(EnumSet.allOf(Level.class), "com.example.Foo");
            this.adapter = adapter;
        }

        @Override
        public void log(LoggingEvent event) {
            mdcDuringCall.add(adapter.getCopyOfContextMap());
            if (throwOnLog != null) {
                throw throwOnLog;
            }
        }
    }
}
