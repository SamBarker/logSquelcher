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
 * Class pins LOGGER_NAME at DEBUG; one method overrides the same logger to WARN. The next
 * method must see the class override again. Run via EngineTestKit in
 * EffectiveLogLevelLifecycleTest.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@EffectiveLogLevel(loggerName = MethodOverrideInClassFixture.LOGGER_NAME, level = Level.DEBUG)
public class MethodOverrideInClassFixture {

    public static final String LOGGER_NAME = "fixture.MethodOverrideInClass";

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    public static Boolean debugEnabledAfterMethodScopeExited;

    @Test
    @Order(1)
    @EffectiveLogLevel(loggerName = LOGGER_NAME, level = Level.WARN)
    void overridesClassToWarn() {
    }

    @Test
    @Order(2)
    void classOverrideIsBackInForce() {
        debugEnabledAfterMethodScopeExited = LOG.isDebugEnabled();
    }
}
