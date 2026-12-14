package io.github.sambarker.logsquelcher;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.sambarker.logsquelcher.fixture.AbstractTestLogger;
import io.github.sambarker.logsquelcher.fixture.SpyLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;
import org.slf4j.spi.LoggingEventAware;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RealtimeLoggingTest {

    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        EventBuffer.reset();
        LogSquelcherConfig.REALTIME_LOGGING = true;
        LogSquelcherExtension.resetForcedDropReporting();
        appender = new ListAppender<>();
        if (LoggerFactory.getILoggerFactory() instanceof CapturingLoggerFactory capturing
                && capturing.getDelegate() instanceof LoggerContext ctx) {
            appender.setContext(ctx);
            appender.start();
            ctx.getLogger(ch.qos.logback.classic.Logger.ROOT_LOGGER_NAME).addAppender(appender);
        }
    }

    @AfterEach
    void tearDown() {
        if (LoggerFactory.getILoggerFactory() instanceof CapturingLoggerFactory capturing
                && capturing.getDelegate() instanceof LoggerContext ctx) {
            ctx.getLogger(ch.qos.logback.classic.Logger.ROOT_LOGGER_NAME).detachAppender(appender);
        }
        LogSquelcherConfig.REALTIME_LOGGING = false;
        LogSquelcherExtension.resetForcedDropReporting();
        EffectiveLevelOverrides.reset();
    }

    @Test
    void delegateReceivesEventImmediatelyWhenRealtimeEnabled() {
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy, new LocalMDCAdapter());

        logger.warn("hello realtime");

        assertThat(spy.received)
                .extracting(LoggingEvent::getMessage)
                .containsExactly("hello realtime");
    }

    @Test
    void eventIsStillBufferedInRealtimeMode() {
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy, new LocalMDCAdapter());

        logger.warn("buffered too");

        assertThat(EventBuffer.extractWindow(0, Long.MAX_VALUE))
                .singleElement()
                .extracting(e -> e.loggingEvent().getMessage())
                .isEqualTo("buffered too");
    }

    @Test
    void mdcPutValuesReachLogbackInRealtimeMode() {
        MDC.put("requestId", "abc-123");
        try {
            LoggerFactory.getLogger("com.example.Foo").warn("mdc message");
        } finally {
            MDC.clear();
        }

        assertThat(appender.list)
                .extracting(event -> event.getMDCPropertyMap().get("requestId"))
                .containsExactly("abc-123");
    }

    @Test
    void delegateNotCalledAtLogTimeWhenRealtimeDisabled() {
        LogSquelcherConfig.REALTIME_LOGGING = false;
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy, new LocalMDCAdapter());

        logger.warn("no live forward");

        assertThat(spy.received).isEmpty();
    }

    @Test
    void fluentApiAlsoForwardsLiveInRealtimeMode() {
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy, new LocalMDCAdapter());

        logger.atWarn().addKeyValue("requestId", "abc").log("fluent message");

        assertThat(spy.received)
                .extracting(LoggingEvent::getMessage)
                .containsExactly("fluent message");
    }

    @Test
    void shouldReportForcedDropOnceWhenRealtimeBackendRejectsMarker() {
        // Given — an override enables DEBUG on a backend that, like slf4j-simple, ignores markers
        EffectiveLevelOverrides.set("com.example.Foo", Level.DEBUG);
        var backend = new RecordingInfoOnlyLogger();
        var logger = new CapturingLogger("com.example.Foo", backend, new LocalMDCAdapter());

        // When
        logger.debug("first dropped debug");
        logger.debug("second dropped debug");

        // Then
        assertThat(backend.received).isEmpty();
        List<String> caveats = appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .filter(message -> message.contains("EFFECTIVE LOG LEVEL"))
                .toList();
        assertThat(caveats)
                .singleElement()
                .satisfies(message -> assertThat(message)
                        .contains("LOGSQUELCHER_EFFECTIVE_LOG_LEVEL")
                        .contains("reported once")
                        .doesNotContain("1 captured event"));
    }

    private static class RecordingInfoOnlyLogger extends AbstractTestLogger implements LoggingEventAware {
        final List<LoggingEvent> received = new ArrayList<>();

        RecordingInfoOnlyLogger() {
            super(EnumSet.of(Level.INFO, Level.WARN, Level.ERROR), "com.example.Foo");
        }

        @Override
        public void log(LoggingEvent event) {
            received.add(event);
        }
    }
}
