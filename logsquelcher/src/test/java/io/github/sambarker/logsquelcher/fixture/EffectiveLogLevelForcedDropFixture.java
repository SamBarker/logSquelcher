package io.github.sambarker.logsquelcher.fixture;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * Logs a DEBUG event that @EffectiveLogLevel enabled below the backend's level, with no
 * marker filter configured to accept it on the backend, so the event cannot be replayed.
 * Run via EngineTestKit in LogSquelcherIntegrationTest.
 */
public class EffectiveLogLevelForcedDropFixture {

    public static final String FORCED_DEBUG = "debug-the-backend-refuses";

    private static final Logger LOG = LoggerFactory.getLogger(EffectiveLogLevelForcedDropFixture.class);

    @Test
    @EffectiveLogLevel(logger = EffectiveLogLevelForcedDropFixture.class, level = Level.DEBUG)
    public void failingTestWithForcedDebug() {
        if (LOG.isDebugEnabled()) {
            LOG.debug(FORCED_DEBUG);
        }
        throw new AssertionError("deliberate failure");
    }
}
