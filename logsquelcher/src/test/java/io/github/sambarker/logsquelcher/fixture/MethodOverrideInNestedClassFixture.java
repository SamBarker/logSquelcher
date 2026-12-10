package io.github.sambarker.logsquelcher.fixture;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * Outer class pins LOGGER_NAME at DEBUG; a method inside the nested class overrides the
 * same logger to WARN. The next method in the nested class must see the outer override
 * again. Run via EngineTestKit in EffectiveLogLevelLifecycleTest.
 */
@EffectiveLogLevel(loggerName = MethodOverrideInNestedClassFixture.LOGGER_NAME, level = Level.DEBUG)
public class MethodOverrideInNestedClassFixture {

    public static final String LOGGER_NAME = "fixture.MethodOverrideInNestedClass";

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    public static Boolean debugEnabledAfterMethodScopeExited;

    @Nested
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    class Tests {

        @Test
        @Order(1)
        @EffectiveLogLevel(loggerName = LOGGER_NAME, level = Level.WARN)
        void overridesOuterClassToWarn() {
        }

        @Test
        @Order(2)
        void outerOverrideIsBackInForce() {
            debugEnabledAfterMethodScopeExited = LOG.isDebugEnabled();
        }
    }
}
