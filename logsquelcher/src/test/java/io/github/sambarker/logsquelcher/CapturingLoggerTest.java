package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.Level;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CapturingLoggerTest {

    @BeforeEach
    void reset() {
        EventBuffer.reset();
    }

    @Test
    void warnCapturesMessagePatternAndArguments() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);

        // When
        logger.warn("hello {}", "world");

        // Then
        List<CapturedEvent> all = EventBuffer.extractWindow(0, Long.MAX_VALUE);
        assertThat(all).hasSize(1);
        assertThat(all.get(0).loggingEvent().getMessage()).isEqualTo("hello {}");
        assertThat(all.get(0).loggingEvent().getArgumentArray()).containsExactly("world");
    }

    @Test
    void loggerNameIsCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);

        // When
        logger.info("msg");

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE).get(0).loggingEvent().getLoggerName())
                .isEqualTo("com.example.Foo");
    }

    @Test
    void levelIsCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);

        // When
        logger.error("boom");

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE).get(0).loggingEvent().getLevel())
                .isEqualTo(Level.ERROR);
    }

    @Test
    void keyValuePairsAreCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);

        // When
        logger.atWarn().addKeyValue("requestId", "abc123").log("something happened");

        // Then
        List<CapturedEvent> all = EventBuffer.extractWindow(0, Long.MAX_VALUE);
        assertThat(all).hasSize(1);
        List<KeyValuePair> kvps = all.get(0).loggingEvent().getKeyValuePairs();
        assertThat(kvps).isNotNull().hasSize(1);
        assertThat(kvps.get(0).key).isEqualTo("requestId");
        assertThat(kvps.get(0).value).isEqualTo("abc123");
    }

    @Test
    void throwableIsCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);
        var ex = new RuntimeException("bad things");

        // When
        logger.warn("oops", ex);

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE).get(0).loggingEvent().getThrowable())
                .isSameAs(ex);
    }
}
