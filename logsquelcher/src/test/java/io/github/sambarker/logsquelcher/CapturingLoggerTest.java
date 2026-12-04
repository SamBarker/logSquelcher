package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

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
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.loggingEvent().getMessage()).isEqualTo("hello {}");
                    assertThat(event.loggingEvent().getArgumentArray()).containsExactly("world");
                });
    }

    @Test
    void loggerNameIsCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);

        // When
        logger.info("msg");

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(e -> e.loggingEvent().getLoggerName())
                .isEqualTo("com.example.Foo");
    }

    @Test
    void levelIsCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);

        // When
        logger.error("boom");

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(e -> e.loggingEvent().getLevel())
                .isEqualTo(Level.ERROR);
    }

    @Test
    void keyValuePairsAreCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);

        // When
        logger.atWarn().addKeyValue("requestId", "abc123").log("something happened");

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .satisfies(event -> assertThat(event.loggingEvent().getKeyValuePairs())
                        .singleElement()
                        .satisfies(kv -> {
                            assertThat(kv.key).isEqualTo("requestId");
                            assertThat(kv.value).isEqualTo("abc123");
                        }));
    }

    @Test
    void throwableIsCaptured() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null);
        var ex = new RuntimeException("bad things");

        // When
        logger.warn("oops", ex);

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(e -> e.loggingEvent().getThrowable())
                .isSameAs(ex);
    }
}
