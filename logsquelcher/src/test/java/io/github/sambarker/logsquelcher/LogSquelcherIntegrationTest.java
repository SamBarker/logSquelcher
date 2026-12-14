package io.github.sambarker.logsquelcher;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.sambarker.logsquelcher.fixture.AbstractTestLogger;
import io.github.sambarker.logsquelcher.fixture.BeforeAllLoggingFixture;
import io.github.sambarker.logsquelcher.fixture.ConcurrentAssertingFixture;
import io.github.sambarker.logsquelcher.fixture.ConcurrentFailingFixture;
import io.github.sambarker.logsquelcher.fixture.EffectiveLogLevelForcedDropFixture;
import io.github.sambarker.logsquelcher.fixture.LoggingFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.slf4j.ILoggerFactory;
import org.slf4j.LoggerFactory;
import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.MessageFormatter;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;

class LogSquelcherIntegrationTest {

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void attachAppender() {
        appender = new ListAppender<>();
        logbackContext().ifPresent(ctx -> {
            appender.setContext(ctx);
            appender.start();
            ctx.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender);
        });
    }

    @AfterEach
    void detachAppender() {
        logbackContext().ifPresent(ctx ->
                ctx.getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(appender));
    }

    @Test
    void logsFromFailingTestAreReplayedToOutput() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectMethod(LoggingFixture.class, "failingTestThatLogs"))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(1).failed(1));

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains(LoggingFixture.REPLAYED_MESSAGE));
    }

    @Test
    void logsFromPassingTestAreSuppressed() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectMethod(LoggingFixture.class, "passingTestThatLogs"))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(1).succeeded(1));

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains(LoggingFixture.SUPPRESSED_MESSAGE));
    }

    @Test
    void logsFromBeforeAllAreReplayedOnFailure() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(BeforeAllLoggingFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(1).failed(1));

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains(BeforeAllLoggingFixture.BEFORE_ALL_MESSAGE));
    }

    @Test
    void failingConcurrentTestReplaysLogsWithCaveatHeader() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(ConcurrentFailingFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(1).failed(1));

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains(ConcurrentFailingFixture.FAILURE_MESSAGE));
        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains(ConcurrentFailingFixture.CAVEAT_FRAGMENT));
    }

    @Test
    void shouldReportForcedDropCaveatOnFailureWhenBackendRejectsMarker() {
        // Given — the backend has no marker filter, so events @EffectiveLogLevel enabled
        // below its level can be captured but not replayed
        logbackContext().ifPresent(ctx -> ctx.getLogger(EffectiveLogLevelForcedDropFixture.class.getName())
                .setLevel(ch.qos.logback.classic.Level.INFO));

        // When
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectMethod(EffectiveLogLevelForcedDropFixture.class, "failingTestWithForcedDebug"))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(1).failed(1));

        // Then
        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains("LOGSQUELCHER_EFFECTIVE_LOG_LEVEL")
                        && message.contains("MarkerFilter"));
        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains(EffectiveLogLevelForcedDropFixture.FORCED_DEBUG));
    }

    @Test
    void failingSequentialTestReplaysLogsWithoutCaveatHeader() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(LoggingFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(2).failed(1));

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains(ConcurrentFailingFixture.CAVEAT_FRAGMENT));
    }

    @Test
    void capturedLogsInjectionFailsInConcurrentModeWithoutOptIn() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(ConcurrentAssertingFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(1).failed(1));
    }

    @Test
    void capturedLogsInjectionSucceedsInConcurrentModeWithOptIn() {
        LogSquelcherConfig.ENABLE_ASSERTIONS_ON_INTERLEAVED_LOGS = true;
        try {
            EngineTestKit.engine("junit-jupiter")
                    .selectors(selectClass(ConcurrentAssertingFixture.class))
                    .execute()
                    .testEvents()
                    .assertStatistics(stats -> stats.started(1).succeeded(1));
        } finally {
            LogSquelcherConfig.ENABLE_ASSERTIONS_ON_INTERLEAVED_LOGS = false;
        }
    }

    @Test
    void replayFallsBackToLevelCallForNonLoggingEventAwareBackend() {
        AtomicReference<Level> capturedLevel = new AtomicReference<>();
        AtomicReference<String> capturedMsg = new AtomicReference<>();

        ILoggerFactory nonAwareDelegate = name -> new AbstractTestLogger(name) {
            @Override
            protected void handleNormalizedLoggingCall(Level level, Marker marker,
                    String msg, Object[] args, Throwable t) {
                capturedLevel.set(level);
                capturedMsg.set(MessageFormatter.arrayFormat(msg, args, t).getMessage());
            }
        };

        var factory = new CapturingLoggerFactory(nonAwareDelegate, new LocalMDCAdapter());
        factory.replay(new LogSquelcherLoggingEvent(Level.WARN, "com.example.Foo",
                "hello {}", new Object[]{"world"}, null,
                System.currentTimeMillis(), new ThreadIdentity("main", 1L), null, null, null));

        assertThat(capturedLevel.get()).isEqualTo(Level.WARN);
        assertThat(capturedMsg.get()).isEqualTo("hello world");
    }

    private java.util.Optional<LoggerContext> logbackContext() {
        if (LoggerFactory.getILoggerFactory() instanceof CapturingLoggerFactory capturing
                && capturing.getDelegate() instanceof LoggerContext ctx) {
            return java.util.Optional.of(ctx);
        }
        return java.util.Optional.empty();
    }
}
