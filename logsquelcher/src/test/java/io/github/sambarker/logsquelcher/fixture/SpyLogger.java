package io.github.sambarker.logsquelcher.fixture;

import org.slf4j.event.LoggingEvent;
import org.slf4j.spi.LoggingEventAware;

import java.util.ArrayList;
import java.util.List;

public class SpyLogger extends AbstractTestLogger implements LoggingEventAware {

    public final List<LoggingEvent> received = new ArrayList<>();

    public SpyLogger() {
        super("spy");
    }

    @Override
    public void log(LoggingEvent event) {
        received.add(event);
    }
}
