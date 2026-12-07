package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import java.util.Map;

import static io.github.sambarker.logsquelcher.LoggingEventAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoggingEventAssertTest {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingEventAssertTest.class);

    @Test
    @SuppressWarnings({"deprecation", "removal"})
    void hasFormattedMessageStillWorksWhileDeprecated(CapturedLogs logs) {
        LOG.warn("plugin {} is deprecated", "myPlugin");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .hasFormattedMessage("plugin myPlugin is deprecated");
    }

    @Test
    void messageTemplateReturnsRawTemplate(CapturedLogs logs) {
        LOG.warn("caught exception: {} closing channel", "boom");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .messageTemplate()
                .contains("closing channel", "{}");
    }

    @Test
    void messageTemplateFailsWhenTemplateDoesNotMatch(CapturedLogs logs) {
        LOG.warn("caught exception: {} closing channel", "boom");

        assertThatThrownBy(() ->
                assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                        .singleElement()
                        .messageTemplate()
                        .contains("boom"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void formattedMessagePassesWhenMessageMatches(CapturedLogs logs) {
        LOG.warn("plugin {} is deprecated", "myPlugin");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .formattedMessage()
                .isEqualTo("plugin myPlugin is deprecated");
    }

    @Test
    void formattedMessageFailsWhenMessageDoesNotMatch(CapturedLogs logs) {
        LOG.warn("actual message");

        assertThatThrownBy(() ->
                assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                        .singleElement()
                        .formattedMessage()
                        .isEqualTo("different message"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void formattedMessageInterpolatesPlaceholders(CapturedLogs logs) {
        LOG.warn("caught exception: {} closing channel", "boom");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .formattedMessage()
                .contains("boom")
                .doesNotContain("{}");
    }

    @Test
    void containsKeyValuePassesWhenKvPairPresent(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("filterName", "myFilterDef").log("Plugin is deprecated");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .containsKeyValue("filterName", "myFilterDef");
    }

    @Test
    void containsKeyValueFailsWhenKvPairAbsent(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("filterName", "myFilterDef").log("Plugin is deprecated");

        assertThatThrownBy(() ->
                assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                        .singleElement()
                        .containsKeyValue("filterName", "wrongValue"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void containsKeyValueFailsWhenNoKvPairsPresent(CapturedLogs logs) {
        LOG.warn("plain message");

        assertThatThrownBy(() ->
                assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                        .singleElement()
                        .containsKeyValue("filterName", "anything"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void assertionsAreChainable(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("k", "v").addKeyValue("k2", "v2").log("hello {}", "world");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .containsKeyValue("k", "v")
                .hasKeyValues(Map.of("k", "v", "k2", "v2"));
    }

    @Test
    void formattedMessageCanBeChainedAfterKeyValueAssertion(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("k", "v").log("hello {}", "world");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .containsKeyValue("k", "v")
                .formattedMessage()
                .isEqualTo("hello world");
    }

    @Test
    void assertThatListDoesNotAssertOnConstruction(CapturedLogs logs) {
        assertThatCode(() -> assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN)))
                .doesNotThrowAnyException();
    }

    @Test
    void assertThatListIsEmptyPassesWhenNothingLogged(CapturedLogs logs) {
        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN)).isEmpty();
    }

    @Test
    void assertThatListIsNotEmptyPassesWhenEventsPresent(CapturedLogs logs) {
        LOG.warn("something");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN)).isNotEmpty();
    }

    @Test
    void assertThatListAllSatisfyReceivesLoggingEvents(CapturedLogs logs) {
        LOG.warn("first");
        LOG.warn("second");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .hasSize(2)
                .allSatisfy(event -> assertThat(event).hasLevel(Level.WARN));
    }

    @Test
    void hasLevelPassesWhenLevelMatches(CapturedLogs logs) {
        LOG.warn("msg");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .hasLevel(Level.WARN);
    }

    @Test
    void hasLevelFailsWhenLevelDiffers(CapturedLogs logs) {
        LOG.warn("msg");

        assertThatThrownBy(() ->
                assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                        .singleElement()
                        .hasLevel(Level.ERROR))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void hasLevelIsChainable(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("k", "v").log("msg");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .hasLevel(Level.WARN)
                .containsKeyValue("k", "v");
    }

    @Test
    void hasKeyValuesPassesWhenAllEntriesPresent(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("a", "1").addKeyValue("b", "2").log("msg");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .hasKeyValues(Map.of("a", "1", "b", "2"));
    }

    @Test
    void hasKeyValuesPassesWhenMapIsSubsetOfPairs(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("a", "1").addKeyValue("b", "2").log("msg");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .hasKeyValues(Map.of("a", "1"));
    }

    @Test
    void hasKeyValuesFailsWhenAnyEntryMissing(CapturedLogs logs) {
        LOG.atWarn().addKeyValue("a", "1").log("msg");

        assertThatThrownBy(() ->
                assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                        .singleElement()
                        .hasKeyValues(Map.of("a", "1", "b", "2")))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void assertThatListSingleElementReturnsLoggingEventAssert(CapturedLogs logs) {
        LOG.warn("only event");

        assertThat(logs.logged(LoggingEventAssertTest.class, Level.WARN))
                .singleElement()
                .formattedMessage()
                .isEqualTo("only event");
    }
}
