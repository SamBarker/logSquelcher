package example;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

public class FailingTest {
    static final String REPLAYED_MESSAGE = "this message should appear with its mdc when the test fails";
    private static final Logger LOG = LoggerFactory.getLogger(FailingTest.class);

    @Test
    void logsWithMdcAndFails() {
        try {
            MDC.put("requestId", "abc-123");
            LOG.debug(REPLAYED_MESSAGE);
        } finally {
            // Deliberately cleared before the failure: the replay must render the captured
            // snapshot, not whatever the replay thread happens to carry.
            MDC.clear();
        }
        throw new AssertionError("deliberate failure to trigger log replay");
    }
}
