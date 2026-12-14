package example;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

public class FailingTest {
    static final String REPLAYED_MESSAGE = "this message should appear when the test fails";
    private static final Logger LOG = LoggerFactory.getLogger(FailingTest.class);

    @Test
    void logsWithMdcAndFails() {
        try {
            // slf4j-simple ships a NOP MDC adapter, which logsquelcher replaces with a local
            // map; this pins that the replay path works there and never leaks the captured MDC
            // to nowhere meaningful.
            MDC.put("requestId", "abc-123");
            LOG.warn(REPLAYED_MESSAGE);
        } finally {
            MDC.clear();
        }
        throw new AssertionError("deliberate failure to trigger log replay");
    }
}
