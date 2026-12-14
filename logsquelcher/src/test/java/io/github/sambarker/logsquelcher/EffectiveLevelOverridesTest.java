package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.Level;

import static org.assertj.core.api.Assertions.assertThat;

class EffectiveLevelOverridesTest {

    @BeforeEach
    @AfterEach
    void reset() {
        EffectiveLevelOverrides.reset();
    }

    @Test
    void shouldReturnNoOverrideWhenNoneSet() {
        assertThat(EffectiveLevelOverrides.get("some.logger")).isNull();
        assertThat(EffectiveLevelOverrides.isEmpty()).isTrue();
    }

    @Test
    void shouldReturnNullAsPreviousWhenOverrideFirstSet() {
        assertThat(EffectiveLevelOverrides.set("some.logger", Level.DEBUG)).isNull();
        assertThat(EffectiveLevelOverrides.get("some.logger")).isEqualTo(Level.DEBUG);
        assertThat(EffectiveLevelOverrides.isEmpty()).isFalse();
    }

    @Test
    void shouldReturnPreviousOverrideWhenOverridden() {
        EffectiveLevelOverrides.set("some.logger", Level.DEBUG);

        assertThat(EffectiveLevelOverrides.set("some.logger", Level.WARN)).isEqualTo(Level.DEBUG);
        assertThat(EffectiveLevelOverrides.get("some.logger")).isEqualTo(Level.WARN);
    }

    @Test
    void shouldRemoveOverrideWhenRestoredWithoutPrevious() {
        EffectiveLevelOverrides.set("some.logger", Level.DEBUG);

        EffectiveLevelOverrides.restore("some.logger", null);

        assertThat(EffectiveLevelOverrides.get("some.logger")).isNull();
        assertThat(EffectiveLevelOverrides.isEmpty()).isTrue();
    }

    @Test
    void shouldRestorePreviousOverrideWhenOverridden() {
        EffectiveLevelOverrides.set("some.logger", Level.DEBUG);
        EffectiveLevelOverrides.set("some.logger", Level.WARN);

        EffectiveLevelOverrides.restore("some.logger", Level.DEBUG);

        assertThat(EffectiveLevelOverrides.get("some.logger")).isEqualTo(Level.DEBUG);
    }

    @Test
    void shouldBeEmptyAfterReset() {
        EffectiveLevelOverrides.set("some.logger", Level.DEBUG);

        EffectiveLevelOverrides.reset();

        assertThat(EffectiveLevelOverrides.isEmpty()).isTrue();
    }
}
