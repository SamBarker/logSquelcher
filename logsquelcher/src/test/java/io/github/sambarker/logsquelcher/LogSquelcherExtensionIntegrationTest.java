package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LogSquelcherExtensionIntegrationTest {

    private static final Logger LOG = LoggerFactory.getLogger(LogSquelcherExtensionIntegrationTest.class);

    @BeforeEach
    void setUp() {
        EventBuffer.reset();
    }

    @AfterEach
    void tearDown() {
        EventBuffer.reset();
    }

    @Test
    void slf4jEventsAreCapturedWithinWindow() {
        // Given
        long start = System.nanoTime();

        // When
        LOG.warn("captured warning");
        long end = System.nanoTime();

        // Then
        List<CapturedEvent> events = EventBuffer.extractWindow(start, end);
        assertThat(events)
                .extracting(e -> e.loggingEvent().getMessage())
                .contains("captured warning");
    }

    @Test
    void eventsLoggedBeforeWindowAreExcluded() {
        // Given
        LOG.warn("before the window");
        long start = System.nanoTime();
        long end = System.nanoTime();

        // When
        List<CapturedEvent> events = EventBuffer.extractWindow(start, end);

        // Then
        assertThat(events)
                .extracting(e -> e.loggingEvent().getMessage())
                .doesNotContain("before the window");
    }

    @Test
    void passingTestWindowContainsNoEvents() {
        // Given
        long start = System.nanoTime();
        long end = System.nanoTime();

        // When
        List<CapturedEvent> events = EventBuffer.extractWindow(start, end);

        // Then
        assertThat(events).isEmpty();
    }
}
