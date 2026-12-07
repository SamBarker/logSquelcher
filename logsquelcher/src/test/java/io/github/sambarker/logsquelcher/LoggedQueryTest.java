package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;

import static org.assertj.core.api.Assertions.assertThat;

class LoggedQueryTest {

    private static final Logger LOG = LoggerFactory.getLogger(LoggedQueryTest.class);
    private static final Logger OTHER_LOG = LoggerFactory.getLogger("other.logger");

    @Test
    void loggedReturnsSingleMatchingEventByLoggerAndLevel(CapturedLogs logs) {
        LOG.warn("expected warning");

        assertThat(logs.logged(LoggedQueryTest.class, Level.WARN))
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.getMessage()).isEqualTo("expected warning");
                    assertThat(event.getLevel()).isEqualTo(Level.WARN);
                });
    }

    @Test
    void loggedReturnsAllMatchingEventsByLoggerAndLevel(CapturedLogs logs) {
        LOG.warn("first warning");
        LOG.warn("second warning");

        assertThat(logs.logged(LoggedQueryTest.class, Level.WARN))
                .extracting(LoggingEvent::getMessage)
                .containsExactly("first warning", "second warning");
    }

    @Test
    void loggedReturnsEmptyListWhenNoEventsMatchLevel(CapturedLogs logs) {
        LOG.info("info only");

        assertThat(logs.logged(LoggedQueryTest.class, Level.WARN)).isEmpty();
    }

    @Test
    void loggedReturnsEmptyListWhenNoEventsMatchLogger(CapturedLogs logs) {
        LOG.warn("from this logger");

        assertThat(logs.logged(String.class, Level.WARN)).isEmpty();
    }

    @Test
    void loggedReturnsEmptyListWhenNothingCaptured(CapturedLogs logs) {
        assertThat(logs.logged(LoggedQueryTest.class, Level.WARN)).isEmpty();
    }

    @Test
    void loggedWithoutLevelReturnsAllEventsFromLoggerAtAnyLevel(CapturedLogs logs) {
        LOG.debug("debug message");
        LOG.info("info message");
        LOG.warn("warn message");

        assertThat(logs.logged(LoggedQueryTest.class))
                .extracting(LoggingEvent::getMessage)
                .containsExactly("debug message", "info message", "warn message");
    }

    @Test
    void loggedWithoutLevelReturnsEmptyListWhenNothingCaptured(CapturedLogs logs) {
        assertThat(logs.logged(LoggedQueryTest.class)).isEmpty();
    }

    @Test
    void loggedWithoutLevelFiltersToSpecifiedLogger(CapturedLogs logs) {
        LOG.warn("from this logger");
        OTHER_LOG.warn("from other logger");

        assertThat(logs.logged(LoggedQueryTest.class))
                .singleElement()
                .extracting(LoggingEvent::getMessage)
                .isEqualTo("from this logger");
    }

    @Test
    void loggedWithNoArgsReturnsAllCapturedEventsFromAllLoggers(CapturedLogs logs) {
        LOG.warn("from this logger");
        OTHER_LOG.info("from other logger");

        assertThat(logs.logged())
                .extracting(LoggingEvent::getMessage)
                .containsExactly("from this logger", "from other logger");
    }

    @Test
    void loggedWithNoArgsReturnsEmptyListWhenNothingCaptured(CapturedLogs logs) {
        assertThat(logs.logged()).isEmpty();
    }
}
