package io.github.sambarker.logsquelcher.fixture;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.Test;

/**
 * Carries a repeated @EffectiveLogLevel set whose second entry is invalid (both logger and
 * loggerName). The valid entry must not leak into the registry when the invalid one is
 * rejected. Run via EngineTestKit in EffectiveLogLevelLifecycleTest.
 */
public class InvalidAnnotationFixture {

    public static final String LOGGER_NAME = "fixture.InvalidAnnotation";

    @Test
    @EffectiveLogLevel(loggerName = LOGGER_NAME, level = org.slf4j.event.Level.DEBUG)
    @EffectiveLogLevel(logger = InvalidAnnotationFixture.class, loggerName = LOGGER_NAME,
            level = org.slf4j.event.Level.DEBUG)
    void deliberatelyCarriesAnInvalidAnnotation() {
    }
}
