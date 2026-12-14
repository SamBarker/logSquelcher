# logsquelcher — Assertion API

## Injecting `CapturedLogs`

Declare `CapturedLogs` as a test-method parameter — no annotation or field required.
The auto-registered `LogSquelcherExtension` (via `ServiceLoader`) resolves it:

```java
@Test
void shouldLogWarningWhenPluginMissing(CapturedLogs logs) {
    myService.doSomething();

    LoggingEventAssert.assertThat(logs.logged(MyService.class, Level.WARN))
        .singleElement()
        .formattedMessage()
        .isEqualTo("plugin not found");
}
```

`CapturedLogs` is scoped to the current test's time window and covers all threads.

## `CapturedLogs` query API

```java
// All events from logger at level since the test started
List<LoggingEvent> logged(Class<?> logger, Level level)

// All events from logger at any level since the test started
List<LoggingEvent> logged(Class<?> logger)

// All events regardless of logger or level since the test started
List<LoggingEvent> logged()
```

All overloads return an empty list — never null — if nothing was captured.

## `LoggingEventAssert`

`LoggingEventAssert` is an AssertJ-style assertion for individual `LoggingEvent` instances.
`LoggingEventAssert.assertThat(List<LoggingEvent>)` returns `LoggingEventsAssert`, which
extends `AbstractIterableAssert` and gives access to the full AssertJ iterable API.

```java
import static io.github.sambarker.logsquelcher.LoggingEventAssert.assertThat;

// List overload — full AssertJ iterable assertions available
assertThat(logs.logged(MyService.class, Level.WARN)).singleElement()
    .formattedMessage().isEqualTo("plugin not found");
```

### String navigators

Both navigators return `AbstractStringAssert<?>`, giving access to the full AssertJ
string assertion API — `isEqualTo`, `contains`, `startsWith`, `matches`, etc.

| Method | What it navigates to |
|---|---|
| `messageTemplate()` | Raw SLF4J message template (`{}` placeholders unresolved) |
| `formattedMessage()` | SLF4J-formatted message with placeholders interpolated |

Use `messageTemplate()` when you want to assert on a fixed phrase without caring about
interpolated runtime values:

```java
// "caught exception: {} closing channel" — assert the fixed phrase, ignore the exception text
assertThat(logs.logged(MyService.class, Level.WARN))
    .singleElement()
    .messageTemplate()
    .contains("closing channel");
```

Use `formattedMessage()` for exact or partial assertions on the fully-resolved message:

```java
assertThat(logs.logged(MyService.class, Level.WARN))
    .singleElement()
    .formattedMessage()
    .isEqualTo("plugin foo not found");
```

### Level

| Method | What it checks |
|---|---|
| `hasLevel(Level expected)` | Event was logged at the given level |

Returns `this`, so it chains with the other `LoggingEventAssert` methods:

```java
assertThat(logs.logged(MyService.class, Level.WARN))
    .singleElement()
    .hasLevel(Level.WARN)
    .containsKeyValue("filterName", "myFilterDef");
```

### Key-value pairs (structured logging)

| Method | What it checks |
|---|---|
| `containsKeyValue(String key, Object value)` | Event key-value pairs contain the entry |
| `hasKeyValues(Map<String, ?>)` | Event key-value pairs contain all entries |

### MDC

MDC values are snapshotted when the event is captured, so these assertions see exactly what
the logging thread had — even if the test later clears or mutates the MDC. MDC entries are
compared as strings.

| Method | What it checks |
|---|---|
| `hasMdc(String key, Object value)` | Event's captured MDC contains the entry |
| `doesNotHaveMdc(String key)` | Event's captured MDC does not contain the key (or the event captured no MDC) |
| `hasMdcs(Map<String, ?>)` | Event's captured MDC contains all entries |

```java
MDC.put("requestId", "abc-123");
try {
    subject.doSomething(); // logs warn
} finally {
    MDC.clear();
}

assertThat(logs.logged(MyService.class, Level.WARN))
    .singleElement()
    .hasMdc("requestId", "abc-123");
```

### Thread

| Method | What it checks |
|---|---|
| `hasThreadName(String expected)` | Event was captured on the thread with the given name |
| `hasThreadId(long expected)` | Event was captured on the thread with the given id |

`hasThreadName` checks the name recorded on the event; `hasThreadId` checks the id of the thread
whose MDC was snapshotted at capture time. For events captured by logsquelcher on the logging
thread both describe the logging thread.

`hasMdc`, `hasMdcs` and `hasThreadId` are only available for events captured by logsquelcher.

### Asserting "nothing was logged"

```java
assertThat(logs.logged(MyService.class, Level.WARN)).isEmpty();
```

## Controlling log levels with `@EffectiveLogLevel`

By default, `isXxxEnabled()` methods delegate to the backend logger's configured level.
If your backend defaults to INFO, code gated by `if (log.isDebugEnabled())` won't execute.

`@EffectiveLogLevel` overrides the backend's level for a specific logger:

```java
@Test
@EffectiveLogLevel(logger = MyService.class, level = Level.DEBUG)
void testDebugLogging(CapturedLogs logs) {
    // MyService's isDebugEnabled() returns true regardless of backend config
    subject.doSomething();

    assertThat(logs.logged(MyService.class, Level.DEBUG))
        .isNotEmpty();
}
```

For third-party loggers where you don't have the class reference, use `loggerName`:

```java
@Test
@EffectiveLogLevel(loggerName = "org.apache.kafka.clients", level = Level.DEBUG)
void testKafkaClientLogging(CapturedLogs logs) { ... }
```

To enable a level globally (all loggers), omit both `logger` and `loggerName`:

```java
@Test
@EffectiveLogLevel(level = Level.DEBUG)
void testWithGlobalDebug(CapturedLogs logs) {
    // All loggers have DEBUG enabled via ROOT logger
}
```

An override on `com.example` also covers `com.example.Foo` (but not `com.exampleother.Foo`),
following the usual logger-name hierarchy; the most specific annotation wins.

The annotation is repeatable to configure multiple loggers:

```java
@EffectiveLogLevel(logger = Foo.class, level = Level.DEBUG)
@EffectiveLogLevel(loggerName = "com.example.third.party", level = Level.TRACE)
@Test
void testMultipleLoggers(CapturedLogs logs) { ... }
```

### Lifecycle semantics

- **Method-level `@EffectiveLogLevel`:** Applies to that test's entire execution —
  `@BeforeEach`, test method, and `@AfterEach`.
- **Class-level `@EffectiveLogLevel`:** Applies to the entire class lifecycle —
  `@BeforeAll`, all test executions, `@AfterAll`.
- **Method overrides class:** Method-level takes precedence over class-level for that specific logger.
- **Restored on exit:** when a scope ends, whatever level was in force before it is restored,
  so a nested class's overrides never erase its outer class's.

Overrides are JVM-global while in force: in `@Execution(CONCURRENT)` classes they also affect
concurrently running tests.

### Replay of below-backend-level events

Events `@EffectiveLogLevel` enables below the backend's configured level are captured and
assertable like any other. On failure they replay carrying the `LOGSQUELCHER_EFFECTIVE_LOG_LEVEL`
marker — but only if the backend config accepts that marker:

```xml
<!-- log4j2: place directly under <Configuration> -->
<MarkerFilter marker="LOGSQUELCHER_EFFECTIVE_LOG_LEVEL" onMatch="ACCEPT" onMismatch="NEUTRAL"/>

<!-- logback: a turbo filter -->
<turboFilter class="ch.qos.logback.classic.turbo.MarkerFilter">
    <Marker>LOGSQUELCHER_EFFECTIVE_LOG_LEVEL</Marker>
    <OnMatch>ACCEPT</OnMatch>
</turboFilter>
```

slf4j-simple ignores markers, so it can never emit these events. Without such a filter the
events are dropped from the failure output and a WARN caveat reports how many were dropped and
the configuration to add; `CapturedLogs` assertions see the events either way. The annotation
overrides *logger* levels only — appender thresholds (log4j2 `AppenderRef level`, logback
`ThresholdFilter`) still apply.

## Concurrent execution

`CapturedLogs` injection is blocked in `@Execution(CONCURRENT)` test classes by default,
because log events from concurrent tests interleave and cannot be reliably attributed
to a single test. Set `-Dlogsquelcher.enableAssertionsOnInterleavedLogs=true` to opt in
(you accept that assertions may see each other's events).

This guard applies to assertions only. On failure, the replayed log dump is still emitted;
because the time window cannot be attributed to a specific test, it is preceded by a
`LOG CAPTURE` caveat header — see the README's realtime mode section.

## Replacing logcaptor

| logcaptor | logsquelcher equivalent |
|---|---|
| `LogCaptor.forClass(Foo.class)` | `CapturedLogs logs` parameter |
| `logCaptor.getLogEvents()` | `logs.logged(Foo.class)` |
| `logCaptor.getWarnLogs()` | `logs.logged(Foo.class, Level.WARN)` |
| `assertThat(logCaptor.getWarnLogs()).isEmpty()` | `assertThat(logs.logged(Foo.class, Level.WARN)).isEmpty()` |
