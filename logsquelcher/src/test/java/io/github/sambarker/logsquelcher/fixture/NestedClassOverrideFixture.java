package io.github.sambarker.logsquelcher.fixture;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.ClassOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestClassOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * Outer class pins LOGGER_NAME at DEBUG; the first nested class overrides the same logger
 * to WARN. When the second nested class runs, the outer override must be back in force.
 * Run via EngineTestKit in EffectiveLogLevelLifecycleTest.
 */
@TestClassOrder(ClassOrderer.OrderAnnotation.class)
@EffectiveLogLevel(loggerName = NestedClassOverrideFixture.LOGGER_NAME, level = Level.DEBUG)
public class NestedClassOverrideFixture {

    public static final String LOGGER_NAME = "fixture.NestedClassOverride";

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    public static Boolean warnEnabledWhileOverridden;
    public static Boolean debugEnabledWhileOverridden;
    public static Boolean debugEnabledAfterOverrideRestored;

    @Nested
    @Order(1)
    @EffectiveLogLevel(loggerName = LOGGER_NAME, level = Level.WARN)
    class OverridingNested {

        @Test
        void overrideIsActive() {
            warnEnabledWhileOverridden = LOG.isWarnEnabled();
            debugEnabledWhileOverridden = LOG.isDebugEnabled();
        }
    }

    @Nested
    @Order(2)
    class RunsAfterOverridingNested {

        @Test
        void outerOverrideIsBackInForce() {
            debugEnabledAfterOverrideRestored = LOG.isDebugEnabled();
        }
    }
}
