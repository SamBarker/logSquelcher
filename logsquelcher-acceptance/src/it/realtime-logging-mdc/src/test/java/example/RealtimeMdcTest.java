package example;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

public class RealtimeMdcTest {
    static final String MDC_VALUE = "abc-123";
    static final String LOG_MESSAGE = "realtime mdc message";
    private static final Logger LOG = LoggerFactory.getLogger(RealtimeMdcTest.class);

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void mdcPutIsVisibleToBackendInRealtimeMode() {
        MDC.put("requestId", MDC_VALUE);
        LOG.warn(LOG_MESSAGE);
    }
}
