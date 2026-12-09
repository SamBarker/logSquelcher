package io.github.sambarker.logsquelcher;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import io.github.sambarker.logsquelcher.fixture.InvalidAnnotationFixture;
import io.github.sambarker.logsquelcher.fixture.MethodOverrideInClassFixture;
import io.github.sambarker.logsquelcher.fixture.MethodOverrideInNestedClassFixture;
import io.github.sambarker.logsquelcher.fixture.NestedClassOverrideFixture;
import io.github.sambarker.logsquelcher.fixture.UnannotatedMethodFirstFixture;
import io.github.sambarker.logsquelcher.fixture.UnannotatedNestedFirstFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.platform.testkit.engine.EngineTestKit;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectMethod;

class EffectiveLogLevelLifecycleTest {

    @BeforeEach
    @AfterEach
    void resetRegistry() {
        EffectiveLevelOverrides.reset();
    }

    @BeforeEach
    void pinFixtureLoggersAtInfo() {
        // The delegate backend defaults to DEBUG for unknown loggers, which would make
        // isDebugEnabled() true even without an override. Pin the fixture loggers to INFO
        // so a missing override is observable.
        if (LoggerFactory.getILoggerFactory() instanceof CapturingLoggerFactory capturing
                && capturing.getDelegate() instanceof LoggerContext ctx) {
            for (String name : new String[]{
                    NestedClassOverrideFixture.LOGGER_NAME,
                    MethodOverrideInNestedClassFixture.LOGGER_NAME,
                    MethodOverrideInClassFixture.LOGGER_NAME,
                    InvalidAnnotationFixture.LOGGER_NAME,
                    UnannotatedMethodFirstFixture.LOGGER_NAME,
                    UnannotatedNestedFirstFixture.LOGGER_NAME}) {
                ctx.getLogger(name).setLevel(Level.INFO);
            }
        }
    }

    @Test
    void shouldRestoreOuterClassOverrideWhenNestedClassOverridesSameLogger() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(NestedClassOverrideFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(2).succeeded(2));

        assertThat(NestedClassOverrideFixture.warnEnabledWhileOverridden).isTrue();
        assertThat(NestedClassOverrideFixture.debugEnabledWhileOverridden).isFalse();
        assertThat(NestedClassOverrideFixture.debugEnabledAfterOverrideRestored).isTrue();
    }

    @Test
    void shouldRestoreClassOverrideAfterMethodOverride() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(MethodOverrideInNestedClassFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(2).succeeded(2));

        assertThat(MethodOverrideInNestedClassFixture.debugEnabledAfterMethodScopeExited).isTrue();
    }

    @Test
    void shouldRestoreClassOverrideAfterMethodOverrideInSameClass() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(MethodOverrideInClassFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(2).succeeded(2));

        assertThat(MethodOverrideInClassFixture.debugEnabledAfterMethodScopeExited).isTrue();
    }

    @Test
    void shouldKeepClassOverrideWhenEarlierMethodHasNoAnnotation() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(UnannotatedMethodFirstFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(2).succeeded(2));

        assertThat(UnannotatedMethodFirstFixture.debugEnabledInSecondMethod).isTrue();
    }

    @Test
    void shouldKeepOuterClassOverrideWhenEarlierNestedClassHasNoAnnotation() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(UnannotatedNestedFirstFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(2).succeeded(2));

        assertThat(UnannotatedNestedFirstFixture.debugEnabledInSecondNested).isTrue();
    }

    @Test
    void shouldLeaveNoOverrideWhenAnnotationIsInvalid() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectMethod(InvalidAnnotationFixture.class,
                        "deliberatelyCarriesAnInvalidAnnotation"))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(1).failed(1));

        assertThat(EffectiveLevelOverrides.get(InvalidAnnotationFixture.LOGGER_NAME)).isNull();
        assertThat(EffectiveLevelOverrides.isEmpty()).isTrue();
    }

    @Test
    void shouldLeaveNoOverridesAfterClassCompletes() {
        EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(MethodOverrideInNestedClassFixture.class))
                .execute()
                .testEvents()
                .assertStatistics(stats -> stats.started(2).succeeded(2));

        assertThat(EffectiveLevelOverrides.isEmpty()).isTrue();
    }
}
