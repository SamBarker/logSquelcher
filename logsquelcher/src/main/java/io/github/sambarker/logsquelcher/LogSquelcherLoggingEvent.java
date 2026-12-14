package io.github.sambarker.logsquelcher;

import org.slf4j.Marker;
import org.slf4j.event.KeyValuePair;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

record LogSquelcherLoggingEvent(Level level, String loggerName, String message,
                              Object[] arguments, Throwable throwable, long timeStamp,
                              String threadName, List<KeyValuePair> keyValuePairs,
                              List<Marker> markers, Map<String, String> mdc,
                              long threadId) implements LoggingEvent {

    /**
     * Convenience constructor for events captured outside the logging call path (caveats, tests):
     * no MDC snapshot, thread id of the calling thread.
     */
    LogSquelcherLoggingEvent(Level level, String loggerName, String message,
            Object[] arguments, Throwable throwable, long timeStamp,
            String threadName, List<KeyValuePair> keyValuePairs, List<Marker> markers) {
        this(level, loggerName, message, arguments, throwable, timeStamp, threadName,
                keyValuePairs, markers, null, Thread.currentThread().getId());
    }

    @Override public Level getLevel() { return level; }
    @Override public String getLoggerName() { return loggerName; }
    @Override public String getMessage() { return message; }
    @Override public Object[] getArgumentArray() { return arguments; }
    @Override public List<Object> getArguments() { return arguments != null ? Arrays.asList(arguments) : null; }
    @Override public Throwable getThrowable() { return throwable; }
    @Override public long getTimeStamp() { return timeStamp; }
    @Override public String getThreadName() { return threadName; }
    @Override public List<Marker> getMarkers() { return markers; }
    @Override public List<KeyValuePair> getKeyValuePairs() { return keyValuePairs; }

    LogSquelcherLoggingEvent withMarker(Marker marker) {
        List<Marker> withMarker = new ArrayList<>(markers == null ? 1 : markers.size() + 1);
        if (markers != null) {
            withMarker.addAll(markers);
        }
        withMarker.add(marker);
        return new LogSquelcherLoggingEvent(level, loggerName, message, arguments, throwable,
                timeStamp, threadName, keyValuePairs, List.copyOf(withMarker), mdc, threadId);
    }
}
