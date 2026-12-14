package io.github.sambarker.logsquelcher;

import io.github.sambarker.logsquelcher.fixture.AbstractTestLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.event.Level;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

class EffectiveLogLevelHierarchyTest {

    @BeforeEach
    @AfterEach
    void reset() {
        EffectiveLevelOverrides.reset();
    }

    private CapturingLogger captureLogger(String name) {
        // An INFO-and-above backend, so a missing override means DEBUG is not enabled
        return new CapturingLogger(name, new AbstractTestLogger(
                EnumSet.of(Level.INFO, Level.WARN, Level.ERROR), name) {
        }, new LocalMDCAdapter());
    }

    @Test
    void shouldDelegateToBackendWhenNoOverridesRegistered() {
        // Given
        var logger = captureLogger("io.example.pkg.Foo");

        // Then
        assertThat(logger.isDebugEnabled()).isFalse();
        assertThat(logger.isInfoEnabled()).isTrue();
    }

    @Test
    void shouldEnableDebugForChildLoggerWhenPackageIsAnnotated() {
        // Given
        EffectiveLevelOverrides.set("io.example.pkg", Level.DEBUG);
        var logger = captureLogger("io.example.pkg.Foo");

        // Then
        assertThat(logger.isDebugEnabled()).isTrue();
    }

    @Test
    void shouldNotMatchSiblingWithSharedNamePrefix() {
        // Given
        EffectiveLevelOverrides.set("io.example.pkg", Level.DEBUG);
        var logger = captureLogger("io.example.pkgother.Foo");

        // Then
        assertThat(logger.isDebugEnabled()).isFalse();
    }

    @Test
    void shouldPreferMostSpecificOverrideWhenAncestorAlsoOverridden() {
        // Given
        EffectiveLevelOverrides.set("io.example.pkg", Level.DEBUG);
        EffectiveLevelOverrides.set("io.example.pkg.Foo", Level.WARN);
        var logger = captureLogger("io.example.pkg.Foo");
        // ERROR-only backend so an inherited WARN is distinguishable from the backend's own level
        var grandchild = new CapturingLogger("io.example.pkg.Foo.Bar", new AbstractTestLogger(
                EnumSet.of(Level.ERROR), "io.example.pkg.Foo.Bar") {
        }, new LocalMDCAdapter());

        // Then
        assertThat(logger.isDebugEnabled()).isFalse();
        assertThat(logger.isWarnEnabled()).isTrue();
        assertThat(grandchild.isDebugEnabled()).isFalse();
        assertThat(grandchild.isWarnEnabled()).isTrue();
    }

    @Test
    void shouldFallBackToRootWhenNoAncestorOverridden() {
        // Given
        EffectiveLevelOverrides.set(Logger.ROOT_LOGGER_NAME, Level.DEBUG);
        var logger = captureLogger("com.unrelated.Thing");

        // Then
        assertThat(logger.isDebugEnabled()).isTrue();
    }

    @Test
    void shouldNotTreatInnerClassSegmentsAsHierarchy() {
        // Given
        EffectiveLevelOverrides.set("io.example.Outer", Level.DEBUG);
        var logger = captureLogger("io.example.Outer$Inner");

        // Then
        assertThat(logger.isDebugEnabled()).isFalse();
    }
}
