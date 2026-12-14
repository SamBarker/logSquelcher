package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionConfigurationException;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.extension.TestWatcher;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.slf4j.event.LoggingEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public class LogSquelcherExtension implements BeforeAllCallback, AfterAllCallback, BeforeEachCallback,
        AfterEachCallback, TestWatcher, ParameterResolver {

    private static final ExtensionContext.Namespace NAMESPACE =
            ExtensionContext.Namespace.create(LogSquelcherExtension.class);
    private static final String CAPTURED_LOGS_KEY = "capturedLogs";
    private static final String CLASS_START_NANOS_KEY = "classStartNanos";
    private static final String BEFORE_ALL_SNAPSHOT_KEY = "beforeAllSnapshot";
    private static final String CAVEAT_LOGGER_NAME = "logsquelcher";
    private static final String APPLIED_OVERRIDES_KEY = "appliedOverrides";
    private static final AtomicBoolean FORCED_DROP_REPORTED = new AtomicBoolean();

    @Override
    public void beforeAll(ExtensionContext context) {
        ExtensionContext.Store classStore = store(context);
        classStore.put(CLASS_START_NANOS_KEY, System.nanoTime());

        // Class-level @EffectiveLogLevel applies to everything in this class
        List<AppliedOverride> applied = applyEffectiveLevels(context);
        if (!applied.isEmpty()) {
            classStore.put(APPLIED_OVERRIDES_KEY, applied);
        }
    }

    @Override
    public void afterAll(ExtensionContext context) {
        // Restore class-level effective log levels
        restoreAppliedOverrides(store(context));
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

        // Method-level @EffectiveLogLevel overrides class-level for this test
        List<AppliedOverride> applied = applyEffectiveLevels(context);
        if (!applied.isEmpty()) {
            store(context).put(APPLIED_OVERRIDES_KEY, applied);
        }
    }

    @Override
    public void afterEach(ExtensionContext context) {
        // Restore the overrides that were in force before this test's method-level annotations
        restoreAppliedOverrides(store(context));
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
        int forcedDropCount = countForcedDrops(beforeAllSnapshot, window);
        if (forcedDropCount > 0) {
            replay(forcedDropCaveatEvent(forcedDropCount));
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
                System.currentTimeMillis(), ThreadIdentity.current(), null, null, null);
    }

    private static int countForcedDrops(List<CapturedEvent> beforeAllSnapshot, List<CapturedEvent> window) {
        if (!(LoggerFactory.getILoggerFactory() instanceof CapturingLoggerFactory factory)) {
            return 0;
        }
        int dropped = 0;
        if (beforeAllSnapshot != null) {
            for (CapturedEvent event : beforeAllSnapshot) {
                if (factory.wouldDrop(event.loggingEvent())) {
                    dropped++;
                }
            }
        }
        for (CapturedEvent event : window) {
            if (factory.wouldDrop(event.loggingEvent())) {
                dropped++;
            }
        }
        return dropped;
    }

    private static LogSquelcherLoggingEvent forcedDropCaveatEvent(int count) {
        return forcedDropCaveatEvent(count + " captured event(s) that @EffectiveLogLevel enabled below the"
                + " backend's configured level cannot reach the log output");
    }

    private static LogSquelcherLoggingEvent forcedDropCaveatEvent(String what) {
        return new LogSquelcherLoggingEvent(Level.WARN, CAVEAT_LOGGER_NAME, forcedDropCaveatMessage(what),
                null, null, System.currentTimeMillis(), ThreadIdentity.current(), null, null, null);
    }

    private static String forcedDropCaveatMessage(String what) {
        return "EFFECTIVE LOG LEVEL — " + what + ": the backend config does not accept"
                + " the LOGSQUELCHER_EFFECTIVE_LOG_LEVEL marker. Add a marker filter to the backend — log4j2:"
                + " <MarkerFilter marker=\"LOGSQUELCHER_EFFECTIVE_LOG_LEVEL\" onMatch=\"ACCEPT\""
                + " onMismatch=\"NEUTRAL\"/> as a direct child of <Configuration>; logback: <turboFilter"
                + " class=\"ch.qos.logback.classic.turbo.MarkerFilter\">"
                + "<Marker>LOGSQUELCHER_EFFECTIVE_LOG_LEVEL</Marker><OnMatch>ACCEPT</OnMatch></turboFilter>."
                + " The events remain available to CapturedLogs assertions.";
    }

    private static void replay(LoggingEvent event) {
        if (LoggerFactory.getILoggerFactory() instanceof CapturingLoggerFactory factory) {
            factory.replay(event);
        }
    }

    private static ExtensionContext.Store store(ExtensionContext context) {
        return context.getStore(NAMESPACE);
    }

    static void reportForcedDropOnce() {
        if (FORCED_DROP_REPORTED.compareAndSet(false, true)) {
            replay(forcedDropCaveatEvent("events that @EffectiveLogLevel enabled below the backend's configured"
                    + " level are being dropped from the realtime log output (reported once per JVM)"));
        }
    }

    static void resetForcedDropReporting() {
        FORCED_DROP_REPORTED.set(false);
    }

    private static List<AppliedOverride> applyEffectiveLevels(ExtensionContext context) {
        // Find all @EffectiveLogLevel annotations (handles both single and @EffectiveLevels container)
        EffectiveLogLevel[] annotations = context.getElement()
                .map(element -> element.getAnnotationsByType(EffectiveLogLevel.class))
                .orElse(new EffectiveLogLevel[0]);

        // Resolve every annotation before applying any, so an invalid one cannot leave
        // earlier overrides from the same element in place
        List<String> loggerNames = new ArrayList<>(annotations.length);
        for (EffectiveLogLevel annotation : annotations) {
            loggerNames.add(resolveLoggerName(annotation));
        }

        List<AppliedOverride> applied = new ArrayList<>(annotations.length);
        for (int i = 0; i < annotations.length; i++) {
            String loggerName = loggerNames.get(i);
            applied.add(new AppliedOverride(loggerName,
                    EffectiveLevelOverrides.set(loggerName, annotations[i].level())));
        }
        return applied;
    }

    private static String resolveLoggerName(EffectiveLogLevel annotation) {
        boolean hasClass = annotation.logger() != void.class;
        boolean hasName = !annotation.loggerName().isEmpty();

        if (hasClass && hasName) {
            throw new ExtensionConfigurationException(
                    "@EffectiveLogLevel cannot specify both logger and loggerName");
        }

        if (hasClass) {
            return annotation.logger().getName();
        } else if (hasName) {
            return annotation.loggerName();
        } else {
            // Neither specified - set level on ROOT logger (affects all loggers by default)
            return Logger.ROOT_LOGGER_NAME;
        }
    }

    private static void restoreAppliedOverrides(ExtensionContext.Store contextStore) {
        // remove() only looks in this context's store; get() would fall back to an enclosing
        // scope's overrides and restore them too early
        @SuppressWarnings("unchecked")
        List<AppliedOverride> applied = (List<AppliedOverride>) contextStore.remove(APPLIED_OVERRIDES_KEY);
        if (applied != null) {
            // Reverse order so repeated overrides of the same logger unwind correctly
            for (int i = applied.size() - 1; i >= 0; i--) {
                AppliedOverride override = applied.get(i);
                EffectiveLevelOverrides.restore(override.loggerName(), override.previousLevel());
            }
        }
    }

    private record AppliedOverride(String loggerName, Level previousLevel) {
    }
}
