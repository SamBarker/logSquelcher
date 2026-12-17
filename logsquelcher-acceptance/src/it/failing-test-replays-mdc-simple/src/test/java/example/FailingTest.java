package example;

import io.github.sambarker.logsquelcher.CapturedLogs;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;

import static io.github.sambarker.logsquelcher.LoggingEventAssert.assertThat;

public class FailingTest {
    static final String REPLAYED_MESSAGE = "this message should appear when the test fails";
    private static final Logger LOG = LoggerFactory.getLogger(FailingTest.class);

    @Test
    void logsWithMdcAndFails(CapturedLogs logs) {
        try {
            MDC.put("requestId", "abc-123");
            LOG.warn(REPLAYED_MESSAGE);
        } finally {
            MDC.clear();
        }
        assertThat(logs.logged(FailingTest.class, Level.WARN))
                .singleElement()
                .hasMdc("requestId", "abc-123");
        throw new AssertionError("deliberate failure to trigger log replay");
    }
}
