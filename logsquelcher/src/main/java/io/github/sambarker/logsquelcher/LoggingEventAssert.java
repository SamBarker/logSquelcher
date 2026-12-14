package io.github.sambarker.logsquelcher;

import org.assertj.core.api.AbstractAssert;
import org.assertj.core.api.AbstractStringAssert;
import org.assertj.core.api.Assertions;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.helpers.MessageFormatter;

import java.util.List;
import java.util.Map;

/**
 * AssertJ assertion for {@link LoggingEvent} instances returned by
 * {@link CapturedLogs#logged(Class, Level)} and {@link CapturedLogs#logged(Class)}.
 *
 * <p>Typical usage:
 * <pre>{@code
 * import static io.github.sambarker.logsquelcher.LoggingEventAssert.assertThat;
 *
 * assertThat(logs.logged(MyService.class, Level.WARN))
 *     .singleElement()
 *     .containsKeyValue("filterName", "myFilterDef")
 *     .formattedMessage()
 *     .isEqualTo("Plugin is deprecated");
 * }</pre>
 */
public class LoggingEventAssert extends AbstractAssert<LoggingEventAssert, LoggingEvent> {

    private LoggingEventAssert(LoggingEvent actual) {
        super(actual, LoggingEventAssert.class);
    }

    public static LoggingEventAssert assertThat(LoggingEvent actual) {
        return new LoggingEventAssert(actual);
    }

    public static LoggingEventsAssert assertThat(List<LoggingEvent> actual) {
        return new LoggingEventsAssert(actual);
    }

    /**
     * Navigate to AssertJ string assertions on the raw SLF4J message template (placeholders not resolved).
     *
     * <pre>{@code
     * LoggingEventAssert.assertThat(event)
     *     .messageTemplate()
     *     .contains("closing channel");
     * }</pre>
     */
    public AbstractStringAssert<?> messageTemplate() {
        isNotNull();
        return Assertions.assertThat(actual.getMessage()).as("message template");
    }

    /**
     * Navigate to AssertJ string assertions on the SLF4J-formatted message (placeholders resolved).
     *
     * <pre>{@code
     * LoggingEventAssert.assertThat(event)
     *     .formattedMessage()
     *     .isEqualTo("Plugin foo not found");
     * }</pre>
     */
    public AbstractStringAssert<?> formattedMessage() {
        isNotNull();
        String formatted = MessageFormatter.arrayFormat(actual.getMessage(), actual.getArgumentArray(),
                actual.getThrowable()).getMessage();
        return Assertions.assertThat(formatted).as("formatted message");
    }

    /**
     * Verifies that the event was logged at {@code expected}.
     */
    public LoggingEventAssert hasLevel(Level expected) {
        isNotNull();
        Assertions.assertThat(actual.getLevel()).as("log level").isEqualTo(expected);
        return this;
    }

    /**
     * Verifies that the SLF4J-formatted message (placeholders resolved) equals {@code expected}.
     *
     * @deprecated Use {@link #formattedMessage()}{@code .isEqualTo(expected)} instead.
     */
    @Deprecated(since = "0.3.0", forRemoval = true)
    public LoggingEventAssert hasFormattedMessage(String expected) {
        formattedMessage().isEqualTo(expected);
        return this;
    }

    /**
     * Verifies that the event's key-value pairs contain all entries in {@code expected}.
     */
    public LoggingEventAssert hasKeyValues(Map<String, ?> expected) {
        isNotNull();
        expected.forEach(this::containsKeyValue);
        return this;
    }

    /**
     * Verifies that the event's captured MDC contains an entry with the given key and value.
     *
     * <p>MDC values are compared as strings, the same way they are stored; a {@code null}
     * expected value matches only a stored {@code null} entry, never the string
     * {@code "null"}.
     */
    public LoggingEventAssert hasMdc(String key, Object value) {
        isNotNull();
        Map<String, String> mdc = capturedMdc();
        if (mdc == null) {
            failWithMessage("Expected MDC to contain <%s=%s> but the event captured no MDC", key, value);
            return this;
        }
        boolean found = mdc.entrySet().stream()
                .anyMatch(kv -> key.equals(kv.getKey()) && mdcValueEquals(value, kv.getValue()));
        if (!found) {
            failWithMessage("Expected MDC to contain <%s=%s> but was <%s>", key, value, mdc);
        }
        return this;
    }

    /**
     * Verifies that the event's captured MDC does not contain the given key — either the key is
     * absent, or the event captured no MDC at all.
     */
    public LoggingEventAssert doesNotHaveMdc(String key) {
        isNotNull();
        Map<String, String> mdc = capturedMdc();
        if (mdc != null && mdc.keySet().stream().anyMatch(key::equals)) {
            failWithMessage("Expected MDC to not contain key <%s> but was <%s>", key, mdc);
        }
        return this;
    }

    private static boolean mdcValueEquals(Object expected, String actual) {
        return expected == null ? actual == null : String.valueOf(expected).equals(actual);
    }

    /**
     * Verifies that the event's captured MDC contains all entries in {@code expected}.
     */
    public LoggingEventAssert hasMdcs(Map<String, ?> expected) {
        isNotNull();
        expected.forEach(this::hasMdc);
        return this;
    }

    /**
     * Verifies that the event was captured on the thread with the given name.
     *
     * <p>The name is recorded from the event itself (SLF4J's interface carries no thread id,
     * so the id assertion is separate); for events captured by logsquelcher on the logging
     * thread this is the thread that logged the event.
     */
    public LoggingEventAssert hasThreadName(String expected) {
        isNotNull();
        Assertions.assertThat(actual.getThreadName()).as("thread name").isEqualTo(expected);
        return this;
    }

    /**
     * Verifies that the event was captured on the thread with the given id.
     *
     * <p>SLF4J's event model carries no thread id, so this is the id of the thread whose MDC
     * was snapshotted at capture time — for events captured by logsquelcher, the logging
     * thread. Unlike {@link #hasThreadName(String)}, it cannot reflect a foreign event built
     * with someone else's thread name.
     */
    public LoggingEventAssert hasThreadId(long expected) {
        isNotNull();
        LogSquelcherLoggingEvent own = ownEvent();
        Assertions.assertThat(own.threadId()).as("thread id").isEqualTo(expected);
        return this;
    }

    private Map<String, String> capturedMdc() {
        return ownEvent().mdc();
    }

    private LogSquelcherLoggingEvent ownEvent() {
        if (actual instanceof LogSquelcherLoggingEvent own) {
            return own;
        }
        // failWithMessage always throws; the exception below is required only to satisfy javac
        failWithMessage("MDC and thread-id assertions are only available for events captured by logsquelcher, but this event is a <%s>",
                actual.getClass().getName());
        throw new IllegalStateException("unreachable");
    }

    /**
     * Verifies that the event's key-value pairs contain an entry with the given key and value.
     */
    public LoggingEventAssert containsKeyValue(String key, Object value) {
        isNotNull();
        if (actual.getKeyValuePairs() == null) {
            failWithMessage("Expected key-value pairs to contain <%s=%s> but getKeyValuePairs() returned null", key, value);
            return this;
        }
        boolean found = actual.getKeyValuePairs().stream()
                .anyMatch(kv -> key.equals(kv.key) && String.valueOf(value).equals(String.valueOf(kv.value)));
        if (!found) {
            failWithMessage("Expected key-value pairs to contain <%s=%s> but was <%s>",
                    key, value, actual.getKeyValuePairs());
        }
        return this;
    }
}
