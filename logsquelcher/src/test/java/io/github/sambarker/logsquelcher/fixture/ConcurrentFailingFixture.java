package io.github.sambarker.logsquelcher.fixture;

import io.github.sambarker.logsquelcher.LogSquelcherExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Fixture for testing that a failing test in concurrent execution mode has its logs
 * replayed behind a caveat header. Not named *Test so Surefire does not discover it directly.
 */
@ExtendWith(LogSquelcherExtension.class)
@Execution(ExecutionMode.CONCURRENT)
public class ConcurrentFailingFixture {

    public static final String FAILURE_MESSAGE = "live log from a failing test in concurrent mode";

    public static final String CAVEAT_FRAGMENT = "may include output from other concurrently running tests";

    private static final Logger LOG = LoggerFactory.getLogger(ConcurrentFailingFixture.class);

    @Test
    public void failingTestInConcurrentMode() {
        LOG.warn(FAILURE_MESSAGE);
        throw new AssertionError("deliberate failure");
    }
}
