package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

class CapturingLoggerTest {

    @BeforeEach
    @AfterEach
    void reset() {
        EventBuffer.reset();
        EffectiveLevelOverrides.reset();
    }

    private CapturingLogger captureLoggerWithInfoBackend() {
        return new CapturingLogger("com.example.Foo", new io.github.sambarker.logsquelcher.fixture.AbstractTestLogger(
                EnumSet.of(Level.INFO, Level.WARN, Level.ERROR), "com.example.Foo") {
        }, new LocalMDCAdapter());
    }

    @Test
    void warnCapturesMessagePatternAndArguments() {
        // Given
        var logger = new CapturingLogger("com.example.Foo", null, new LocalMDCAdapter());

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
        var logger = new CapturingLogger("com.example.Foo", null, new LocalMDCAdapter());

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
        var logger = new CapturingLogger("com.example.Foo", null, new LocalMDCAdapter());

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
        var logger = new CapturingLogger("com.example.Foo", null, new LocalMDCAdapter());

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
        var logger = new CapturingLogger("com.example.Foo", null, new LocalMDCAdapter());
        var ex = new RuntimeException("bad things");

        // When
        logger.warn("oops", ex);

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(e -> e.loggingEvent().getThrowable())
                .isSameAs(ex);
    }

    @Test
    void shouldNotCaptureLoggingEventWhenLevelDisabled() {
        // Given
        var logger = captureLoggerWithInfoBackend();

        // When
        logger.log(new LogSquelcherLoggingEvent(Level.DEBUG, "com.example.Foo",
                "direct event", null, null, System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null));

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE)).isEmpty();
    }

    @Test
    void shouldCaptureLoggingEventWhenEffectiveLevelEnablesIt() {
        // Given
        EffectiveLevelOverrides.set("com.example.Foo", Level.DEBUG);
        var logger = captureLoggerWithInfoBackend();

        // When
        logger.log(new LogSquelcherLoggingEvent(Level.DEBUG, "com.example.Foo",
                "direct event", null, null, System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null));

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(e -> e.loggingEvent().getMessage())
                .isEqualTo("direct event");
    }

    @Test
    void shouldNotCaptureLoggingEventWhenEffectiveLevelDisablesIt() {
        // Given
        EffectiveLevelOverrides.set("com.example.Foo", Level.WARN);
        var logger = new CapturingLogger("com.example.Foo",
                new io.github.sambarker.logsquelcher.fixture.AbstractTestLogger("com.example.Foo") {
                }, new LocalMDCAdapter());

        // When
        logger.log(new LogSquelcherLoggingEvent(Level.DEBUG, "com.example.Foo",
                "direct event", null, null, System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null));

        // Then
        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE)).isEmpty();
    }
}
