package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;

import static org.assertj.core.api.Assertions.assertThat;

class EventBufferTest {

    @BeforeEach
    void reset() {
        EventBuffer.reset();
        EventBuffer.setTtlNanos(EventBuffer.DEFAULT_TTL_NANOS);
    }

    private static LoggingEvent event(String message) {
        return new LogSquelcherLoggingEvent(Level.WARN, "test", message, null, null,
                System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null);
    }

    @Test
    void captureStampsEventWithProvidedNanoTime() {
        // Given

        // When
        EventBuffer.capture(1_000L, event("hello"));

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(CapturedEvent::nanoTime)
                .isEqualTo(1_000L);
    }

    @Test
    void captureTrimsEventsOlderThanTtl() {
        // Given
        EventBuffer.setTtlNanos(100L);
        EventBuffer.capture(0L, event("old"));

        // When
        EventBuffer.capture(200L, event("new"));   // cutoff = 200-100 = 100 → "old" (t=0) trimmed

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(e -> e.loggingEvent().getMessage())
                .isEqualTo("new");
    }

    @Test
    void extractWindowReturnsOnlyEventsInRange() {
        // Given
        EventBuffer.capture(100L, event("before"));
        EventBuffer.capture(200L, event("inside"));
        EventBuffer.capture(300L, event("after"));

        // When
        var windowed = EventBuffer.extractWindow(150L, 250L);

        // Then
        assertThat(windowed)
                .singleElement()
                .extracting(e -> e.loggingEvent().getMessage())
                .isEqualTo("inside");
    }

    @Test
    void extractWindowBoundariesAreInclusive() {
        // Given
        EventBuffer.capture(100L, event("start"));
        EventBuffer.capture(200L, event("end"));

        // When
        var windowed = EventBuffer.extractWindow(100L, 200L);

        // Then
        assertThat(windowed)
                .extracting(e -> e.loggingEvent().getMessage())
                .containsExactly("start", "end");
    }

    @Test
    void resetClearsBuffer() {
        // Given
        EventBuffer.capture(1L, event("something"));

        // When
        EventBuffer.reset();

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE)).isEmpty();
    }
}
