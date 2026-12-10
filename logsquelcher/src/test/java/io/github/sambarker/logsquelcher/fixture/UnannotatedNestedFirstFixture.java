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
 * Outer class pins LOGGER_NAME at DEBUG; the first nested class carries no annotation of its
 * own. The outer override must survive that nested class's scope exit. Run via EngineTestKit
 * in EffectiveLogLevelLifecycleTest.
 */
@TestClassOrder(ClassOrderer.OrderAnnotation.class)
@EffectiveLogLevel(loggerName = UnannotatedNestedFirstFixture.LOGGER_NAME, level = Level.DEBUG)
public class UnannotatedNestedFirstFixture {

    public static final String LOGGER_NAME = "fixture.UnannotatedNestedFirst";

    private static final Logger LOG = LoggerFactory.getLogger(LOGGER_NAME);

    public static Boolean debugEnabledInSecondNested;

    @Nested
    @Order(1)
    class HasNoAnnotation {

        @Test
        void runs() {
        }
    }

    @Nested
    @Order(2)
    class RunsAfterUnannotatedNested {

        @Test
        void outerOverrideIsStillInForce() {
            debugEnabledInSecondNested = LOG.isDebugEnabled();
        }
    }
}
