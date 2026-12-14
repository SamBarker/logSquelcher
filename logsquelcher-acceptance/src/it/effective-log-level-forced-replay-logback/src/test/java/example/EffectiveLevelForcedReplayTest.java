package example;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Demonstrates replay-on-failure for events that {@code @EffectiveLogLevel} enabled <em>below</em>
 * the backend's own level.
 * <p>
 * The backend is pinned to INFO, so the guarded debug would never leave the backend on its own.
 * {@code @EffectiveLogLevel(DEBUG)} makes {@code isDebugEnabled()} true for this test, so the
 * debug is captured; on failure, logsquelcher replays it carrying the
 * {@code LOGSQUELCHER_EFFECTIVE_LOG_LEVEL} marker, which the backend's turbo
 * {@code MarkerFilter} accepts. The info log was enabled all along and replays unmarked.
 */
public class EffectiveLevelForcedReplayTest {

    static final String FORCED_DEBUG = "debug-forced-into-output";
    static final String UNMARKED_INFO = "info-passes-unmarked";

    private static final Logger LOG = LoggerFactory.getLogger(EffectiveLevelForcedReplayTest.class);

    @Test
    @EffectiveLogLevel(logger = EffectiveLevelForcedReplayTest.class, level = Level.DEBUG)
    void forcedBelowBackendLevelReplaysWithMarker() {
        // Below the backend's INFO level: only @EffectiveLogLevel enabled it.
        if (LOG.isDebugEnabled()) {
            LOG.debug(FORCED_DEBUG);
        }
        // Enabled by the backend on its own: must replay without the marker.
        if (LOG.isInfoEnabled()) {
            LOG.info(UNMARKED_INFO);
        }

        fail("forcing failure so logsquelcher replays the captured logs");
    }
}
