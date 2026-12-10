package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.event.Level;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the effective log level for a specific logger in a test method or class.
 * <p>
 * When present, {@code isXxxEnabled()} methods on the named logger — and its descendants, or
 * every logger when set on ROOT — respect this level instead of delegating to the backend
 * logger's configured level. This allows tests to capture logs at levels that would otherwise
 * be filtered out by the backend.
 * <p>
 * Without this annotation, {@code isXxxEnabled()} delegates to the backend logger,
 * meaning tests will only capture logs at levels the backend has enabled.
 * <p>
 * <strong>Lifecycle semantics:</strong>
 * <ul>
 *     <li><strong>Method-level:</strong> Applies to that test's entire execution —
 *         {@code @BeforeEach}, test method, and {@code @AfterEach}.</li>
 *     <li><strong>Class-level:</strong> Applies to everything: {@code @BeforeAll}, all test executions,
 *         {@code @AfterAll}.</li>
 *     <li><strong>Method overrides class:</strong> If both are present, the method-level annotation
 *         takes precedence for that test's execution.</li>
 *     <li><strong>Restored on exit:</strong> When a scope ends, whatever level was in force before
 *         it — an enclosing class's annotation, if any — is restored, so a nested class's
 *         overrides never erase those of its outer class.</li>
 * </ul>
 * <p>
 * Example using logger class:
 * <pre>
 * &#64;Test
 * &#64;EffectiveLogLevel(logger = MyService.class, level = Level.DEBUG)
 * void testDebugLogging(CapturedLogs logs) {
 *     // MyService's isDebugEnabled() returns true regardless of backend config
 *     subject.doSomething();
 *
 *     assertThat(logs.logged(MyService.class, Level.DEBUG))
 *         .singleElement()
 *         .formattedMessage()
 *         .isEqualTo("expected message");
 * }
 * </pre>
 * <p>
 * Example using logger name (useful for third-party loggers):
 * <pre>
 * &#64;Test
 * &#64;EffectiveLogLevel(loggerName = "org.apache.kafka.clients", level = Level.DEBUG)
 * void testKafkaClientLogging(CapturedLogs logs) { ... }
 * </pre>
 * <p>
 * Example setting level globally (affects all loggers via ROOT logger):
 * <pre>
 * &#64;Test
 * &#64;EffectiveLogLevel(level = Level.DEBUG)
 * void testWithGlobalDebug(CapturedLogs logs) {
 *     // All loggers have DEBUG enabled, regardless of backend config
 * }
 * </pre>
 * <p>
 * The annotation is repeatable to set different levels for multiple loggers:
 * <pre>
 * &#64;EffectiveLogLevel(logger = Foo.class, level = Level.DEBUG)
 * &#64;EffectiveLogLevel(loggerName = "com.example.third.party", level = Level.TRACE)
 * &#64;Test
 * void testMultipleLoggers(CapturedLogs logs) { ... }
 * </pre>
 * <p>
 * The level applies to the named logger and its descendants, following the usual logger-name
 * hierarchy: an override on {@code com.example} covers {@code com.example.Foo} (but not
 * {@code com.exampleother.Foo}), and the most specific annotation wins.
 * <p>
 * This annotation is meta-annotated with {@link ExtendWith @ExtendWith(LogSquelcherExtension.class)},
 * so applying it registers the extension automatically — no explicit {@code @ExtendWith} or
 * extension autodetection is required.
 * <p>
 * <strong>Replay:</strong> events this annotation enables <em>below</em> the backend's configured
 * level are captured and assertable like any other. On failure they are replayed carrying the
 * {@link #MARKER_NAME} marker — but only if the backend config accepts that marker:
 * <ul>
 *     <li><strong>log4j2:</strong> {@code <MarkerFilter marker="LOGSQUELCHER_EFFECTIVE_LOG_LEVEL"
 *         onMatch="ACCEPT" onMismatch="NEUTRAL"/>} placed directly under
 *         {@code <Configuration>}</li>
 *     <li><strong>logback:</strong> {@code <turboFilter
 *         class="ch.qos.logback.classic.turbo.MarkerFilter"><Marker>
 *         LOGSQUELCHER_EFFECTIVE_LOG_LEVEL</Marker><OnMatch>ACCEPT</OnMatch></turboFilter>}</li>
 *     <li><strong>slf4j-simple:</strong> ignores markers, so it can never emit these events</li>
 * </ul>
 * Without such a filter the forced events are dropped from the failure output, and logsquelcher
 * replays a WARN caveat reporting how many were dropped and which configuration to add.
 * {@link CapturedLogs} assertions see the events either way. The annotation overrides
 * <em>logger</em> levels only — a destination's threshold (log4j2 {@code AppenderRef level},
 * logback {@code ThresholdFilter}) still applies.
 * <p>
 * <strong>Concurrency:</strong> overrides are JVM-global while in force. In
 * {@code @Execution(CONCURRENT)} classes they also affect concurrently running tests in the
 * same JVM.
 */
@Repeatable(EffectiveLevels.class)
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(LogSquelcherExtension.class)
public @interface EffectiveLogLevel {

    /**
     * Name of the SLF4J marker carried by events that logsquelcher replays on behalf of this
     * annotation when the backend's own logger level would reject them.
     * <p>
     * A backend only emits such events if its configuration accepts this marker with an
     * <em>ACCEPT</em> decision — for log4j2 add
     * {@code <MarkerFilter marker="LOGSQUELCHER_EFFECTIVE_LOG_LEVEL" onMatch="ACCEPT"
     * onMismatch="NEUTRAL"/>} as a direct child of {@code <Configuration>}; for logback add a
     * turbo {@code MarkerFilter} with {@code <OnMatch>ACCEPT</OnMatch>}. Without such a filter
     * those events are dropped on replay.
     */
    String MARKER_NAME = "LOGSQUELCHER_EFFECTIVE_LOG_LEVEL";

    /**
     * The logger class to configure. Mutually exclusive with {@link #loggerName()}.
     * <p>
     * The level applies to this named logger and to its descendants, following the
     * usual logger-name hierarchy: an override on {@code com.example} covers
     * {@code com.example.Foo} (but not {@code com.exampleother.Foo}), and the most
     * specific annotation wins.
     * <p>
     * If neither {@code logger} nor {@code loggerName} is specified, the level is set on the
     * ROOT logger, which typically affects all loggers in the system.
     */
    Class<?> logger() default void.class;

    /**
     * The logger name to configure. Mutually exclusive with {@link #logger()}.
     * <p>
     * The level applies to this named logger and to its descendants, following the usual
     * logger-name hierarchy: an override on {@code com.example} covers
     * {@code com.example.Foo} (but not {@code com.exampleother.Foo}), and the most
     * specific annotation wins.
     * <p>
     * If neither {@code logger} nor {@code loggerName} is specified, the level is set on the
     * ROOT logger, which typically affects all loggers in the system.
     */
    String loggerName() default "";

    /**
     * The effective level for this logger. Required.
     */
    Level level();
}
