package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import static org.assertj.core.api.Assertions.assertThat;

class LogSquelcherAssertionTest {

    private static final Logger LOG = LoggerFactory.getLogger(LogSquelcherAssertionTest.class);

    @Test
    void capturedLogsCanBeInjectedAsParameter(CapturedLogs logs) {
        assertThat(logs).isNotNull();
    }

    @Test
    void loggedReturnsEventMatchingLoggerAndLevel(CapturedLogs logs) {
        LOG.warn("expected message");

        LoggingEventAssert.assertThat(logs.logged(LogSquelcherAssertionTest.class, Level.WARN))
                .singleElement()
                .formattedMessage()
                .isEqualTo("expected message");
    }

    @Test
    void loggedFormatsMessageArguments(CapturedLogs logs) {
        LOG.warn("hello {}", "world");

        LoggingEventAssert.assertThat(logs.logged(LogSquelcherAssertionTest.class, Level.WARN))
                .singleElement()
                .formattedMessage()
                .isEqualTo("hello world");
    }

    @Test
    void loggedReturnsEmptyListWhenNoEventsMatchLogger(CapturedLogs logs) {
        LOG.warn("from this class");

        assertThat(logs.logged(String.class, Level.WARN)).isEmpty();
    }

    @Test
    void loggedReturnsEmptyListWhenNoEventsMatchLevel(CapturedLogs logs) {
        LOG.info("info message");

        assertThat(logs.logged(LogSquelcherAssertionTest.class, Level.WARN)).isEmpty();
    }

    @Test
    void loggedReturnsEmptyListWhenNothingCaptured(CapturedLogs logs) {
        assertThat(logs.logged(LogSquelcherAssertionTest.class, Level.WARN)).isEmpty();
    }

    @Test
    void loggedWithoutLevelMatchesAnyLevel(CapturedLogs logs) {
        LOG.debug("debug message");

        LoggingEventAssert.assertThat(logs.logged(LogSquelcherAssertionTest.class))
                .singleElement()
                .formattedMessage()
                .isEqualTo("debug message");
    }

    @Test
    void loggedExposeKeyValuePairsFromFluentApi(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("filterName", "myFilterDef").log("Plugin is deprecated");

        var eventAssert = LoggingEventAssert.assertThat(
                logs.logged(LogSquelcherAssertionTest.class, Level.WARN)).singleElement();
        eventAssert.formattedMessage().isEqualTo("Plugin is deprecated");
        eventAssert.containsKeyValue("filterName", "myFilterDef");
    }
}
