package example;

import io.github.sambarker.logsquelcher.EffectiveLogLevel;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * Demonstrates forced replay of a key-value-pair-carrying event on log4j2, whose Log4jLogger
 * takes neither key-value pairs nor LoggingEvent on any marker-carrying entry point.
 * <p>
 * The backend is pinned to INFO; the debug below it is enabled only by {@code @EffectiveLogLevel}.
 * On failure, logsquelcher replays it through the marker-carrying level call with the
 * key-value pairs delivered via the log4j2 thread context, the way log4j2's own fluent
 * builder delivers them.
 */
public class EffectiveLevelForcedReplayLog4j2Test {

    static final String FORCED_DEBUG = "forced debug with kv";

    private static final Logger LOG = LoggerFactory.getLogger(EffectiveLevelForcedReplayLog4j2Test.class);

    @Test
    @EffectiveLogLevel(logger = EffectiveLevelForcedReplayLog4j2Test.class, level = Level.DEBUG)
    void forcedBelowBackendLevelReplaysWithMarkerAndKeyValuePairs() {
        LOG.atDebug().addKeyValue("requestId", "abc-123").log(FORCED_DEBUG);

        fail("forcing failure so logsquelcher replays the captured logs");
    }
}
