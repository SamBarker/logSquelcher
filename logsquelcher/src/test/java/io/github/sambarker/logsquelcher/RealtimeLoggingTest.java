package io.github.sambarker.logsquelcher;

import io.github.sambarker.logsquelcher.fixture.SpyLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RealtimeLoggingTest {

    @BeforeEach
    void setUp() {
        EventBuffer.reset();
        LogSquelcherConfig.REALTIME_LOGGING = true;
    }

    @AfterEach
    void tearDown() {
        LogSquelcherConfig.REALTIME_LOGGING = false;
    }

    @Test
    void delegateReceivesEventImmediatelyWhenRealtimeEnabled() {
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy);

        logger.warn("hello realtime");

        assertThat(spy.received).hasSize(1);
        assertThat(spy.received.get(0).getMessage()).isEqualTo("hello realtime");
    }

    @Test
    void eventIsStillBufferedInRealtimeMode() {
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy);

        logger.warn("buffered too");

        List<CapturedEvent> buffered = EventBuffer.extractWindow(0, Long.MAX_VALUE);
        assertThat(buffered).hasSize(1);
    }

    @Test
    void delegateNotCalledAtLogTimeWhenRealtimeDisabled() {
        LogSquelcherConfig.REALTIME_LOGGING = false;
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy);

        logger.warn("no live forward");

        assertThat(spy.received).isEmpty();
    }

    @Test
    void fluentApiAlsoForwardsLiveInRealtimeMode() {
        var spy = new SpyLogger();
        var logger = new CapturingLogger("com.example.Foo", spy);

        logger.atWarn().addKeyValue("requestId", "abc").log("fluent message");

        assertThat(spy.received).hasSize(1);
        assertThat(spy.received.get(0).getMessage()).isEqualTo("fluent message");
    }
}
