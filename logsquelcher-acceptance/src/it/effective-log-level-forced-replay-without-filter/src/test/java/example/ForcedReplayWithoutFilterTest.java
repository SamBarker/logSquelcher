package example;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Demonstrates what happens when {@code @EffectiveLogLevel} enables events below the backend's
 * level but the backend config has no filter accepting the {@code LOGSQUELCHER_EFFECTIVE_LOG_LEVEL}
 * marker: the events cannot be replayed to the output, and logsquelcher reports the missing
 * configuration on failure instead of dropping them silently.
 */
public class ForcedReplayWithoutFilterTest {

    static final String UNREPLAYABLE_DEBUG = "debug-that-cannot-be-replayed";

    private static final Logger LOG = LoggerFactory.getLogger(ForcedReplayWithoutFilterTest.class);

    @Test
    @EffectiveLogLevel(logger = ForcedReplayWithoutFilterTest.class, level = Level.DEBUG)
    void failingTestWithForcedDebugAndNoMarkerFilter() {
        // Enabled only by @EffectiveLogLevel; the backend never receives it.
        if (LOG.isDebugEnabled()) {
            LOG.debug(UNREPLAYABLE_DEBUG);
        }

        fail("forcing failure so the caveat about the marker filter is emitted");
    }
}
