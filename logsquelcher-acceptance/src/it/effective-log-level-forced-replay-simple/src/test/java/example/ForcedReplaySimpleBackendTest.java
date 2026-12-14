package example;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Demonstrates the forced-event caveat on the slf4j-simple fallback backend (no backend
 * dependency declared). slf4j-simple ignores markers, so events enabled only by
 * {@code @EffectiveLogLevel} below its default INFO level can never be replayed to the
 * output; logsquelcher reports the limitation on failure.
 */
public class ForcedReplaySimpleBackendTest {

    static final String UNREPLAYABLE_DEBUG = "debug-that-cannot-be-replayed";

    private static final Logger LOG = LoggerFactory.getLogger(ForcedReplaySimpleBackendTest.class);

    @Test
    @EffectiveLogLevel(logger = ForcedReplaySimpleBackendTest.class, level = Level.DEBUG)
    void failingTestWithForcedDebugOnSimpleBackend() {
        // Enabled only by @EffectiveLogLevel; slf4j-simple ignores markers and drops it.
        if (LOG.isDebugEnabled()) {
            LOG.debug(UNREPLAYABLE_DEBUG);
        }

        fail("forcing failure so the caveat about the marker-ignoring backend is emitted");
    }
}
