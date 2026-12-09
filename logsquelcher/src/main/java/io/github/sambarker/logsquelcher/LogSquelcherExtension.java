package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.TestWatcher;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;

import java.util.List;

public class LogSquelcherExtension implements BeforeAllCallback, BeforeEachCallback, TestWatcher, ParameterResolver {

    private static final ExtensionContext.Namespace NAMESPACE =
            ExtensionContext.Namespace.create(LogSquelcherExtension.class);
    private static final String CAPTURED_LOGS_KEY = "capturedLogs";
    private static final String CLASS_START_NANOS_KEY = "classStartNanos";
    private static final String BEFORE_ALL_SNAPSHOT_KEY = "beforeAllSnapshot";
    private static final String CAVEAT_LOGGER_NAME = "logsquelcher";

    @Override
    public void beforeAll(ExtensionContext context) {
        store(context).put(CLASS_START_NANOS_KEY, System.nanoTime());
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        long testStartNanos = System.nanoTime();
        ExtensionContext.Store classStore = store(context.getParent().orElseThrow());
        if (classStore.get(BEFORE_ALL_SNAPSHOT_KEY) == null) {
            long classStartNanos = classStore.getOrDefault(CLASS_START_NANOS_KEY, Long.class, testStartNanos);
            classStore.put(BEFORE_ALL_SNAPSHOT_KEY, EventBuffer.extractWindow(classStartNanos, testStartNanos));
        }
        store(context).put(CAPTURED_LOGS_KEY, new CapturedLogs(testStartNanos));
    }

    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
        if (LogSquelcherConfig.REALTIME_LOGGING) {
            return;
        }

        ExtensionContext.Store classStore = store(context.getParent().orElseThrow());

        @SuppressWarnings("unchecked")
        List<CapturedEvent> beforeAllSnapshot = (List<CapturedEvent>) classStore.get(BEFORE_ALL_SNAPSHOT_KEY);

        CapturedLogs logs = store(context).get(CAPTURED_LOGS_KEY, CapturedLogs.class);
        List<CapturedEvent> window = logs != null
                ? EventBuffer.extractWindow(logs.startNanos(), System.nanoTime())
                : List.of();

        int eventCount = (beforeAllSnapshot != null ? beforeAllSnapshot.size() : 0) + window.size();
        if (isConcurrent(context)) {
            replay(caveatEvent(context, eventCount));
        }
        if (beforeAllSnapshot != null) {
            beforeAllSnapshot.forEach(e -> replay(e.loggingEvent()));
        }
        window.forEach(e -> replay(e.loggingEvent()));
    }

    @Override
    public boolean supportsParameter(ParameterContext parameterContext, ExtensionContext extensionContext) {
        return parameterContext.getParameter().getType() == CapturedLogs.class;
    }

    @Override
    public Object resolveParameter(ParameterContext parameterContext, ExtensionContext context) {
        boolean concurrent = isConcurrent(context);
        if (concurrent && !LogSquelcherConfig.ENABLE_ASSERTIONS_ON_INTERLEAVED_LOGS) {
            throw new ExtensionConfigurationException(
                    "CapturedLogs cannot isolate logs from a specific test in concurrent execution mode. " +
                    "Ensure your assertions can. Set -Dlogsquelcher.enableAssertionsOnInterleavedLogs=true to opt in.");
        }
        return store(context).get(CAPTURED_LOGS_KEY, CapturedLogs.class);
    }

    private static boolean isConcurrent(ExtensionContext context) {
        return context.getParent()
                .map(c -> c.getExecutionMode() == ExecutionMode.CONCURRENT)
                .orElse(false);
    }

    private static LogSquelcherLoggingEvent caveatEvent(ExtensionContext context, int eventCount) {
        String testClass = context.getTestClass().map(Class::getSimpleName).orElse("unknown");
        String testMethod = context.getTestMethod().map(m -> m.getName()).orElse(context.getDisplayName());
        String message = "LOG CAPTURE — " + testClass + "#" + testMethod + " failed; captured " + eventCount
                + " events, which may include output from other concurrently running tests — logsquelcher cannot"
                + " tell which test produced each event. For logs from this test alone: run this class"
                + " sequentially (drop @Execution(CONCURRENT)) or set -Dlogsquelcher.realtimelogging=true to"
                + " stream logs live.";
        return new LogSquelcherLoggingEvent(Level.WARN, CAVEAT_LOGGER_NAME, message, null, null,
                System.currentTimeMillis(), CAVEAT_LOGGER_NAME, null);
    }

    private static void replay(LoggingEvent event) {
        if (LoggerFactory.getILoggerFactory() instanceof CapturingLoggerFactory factory) {
            factory.replay(event);
        }
    }

    private static ExtensionContext.Store store(ExtensionContext context) {
        return context.getStore(NAMESPACE);
    }
}
