package io.github.sambarker.logsquelcher.fixture;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * Class pins LOGGER_NAME at DEBUG; the first method carries no annotation of its own. The
 * class override must survive that method's scope exit. Run via EngineTestKit in
 * EffectiveLogLevelLifecycleTest.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@EffectiveLogLevel(loggerName = UnannotatedMethodFirstFixture.LOGGER_NAME, level = Level.DEBUG)
public class UnannotatedMethodFirstFixture {

    public static final String LOGGER_NAME = "fixture.UnannotatedMethodFirst";

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    public static Boolean debugEnabledInSecondMethod;

    @Test
    @Order(1)
    void hasNoAnnotation() {
    }

    @Test
    @Order(2)
    void classOverrideIsStillInForce() {
        debugEnabledInSecondMethod = LOG.isDebugEnabled();
    }
}
