package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.Test;
import org.slf4j.ILoggerFactory;
import org.slf4j.IMarkerFactory;
import org.slf4j.LoggerFactory;
import org.slf4j.MarkerFactory;
import org.slf4j.helpers.NOPLoggerFactory;
import org.slf4j.simple.SimpleServiceProvider;
import org.slf4j.spi.MDCAdapter;
import org.slf4j.spi.SLF4JServiceProvider;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LogSquelcherSLF4JProviderTest {

    @Test
    void shouldBindMarkerFactoryToLogSquelcherProvider() throws ReflectiveOperationException {
        // Given
        // Touching MarkerFactory while SLF4J is still initializing would bind it, for the whole
        // JVM, to SLF4J's temporary substitute provider instead of logsquelcher's.
        // LoggerFactory.getProvider() is package-private.
        LoggerFactory.getILoggerFactory();
        Method getProvider = LoggerFactory.class.getDeclaredMethod("getProvider");
        getProvider.setAccessible(true);
        var bound = (SLF4JServiceProvider) getProvider.invoke(null);

        // When
        IMarkerFactory markerFactory = MarkerFactory.getIMarkerFactory();

        // Then
        assertThat(bound).isInstanceOf(LogSquelcherSLF4JProvider.class);
        assertThat(markerFactory).isSameAs(bound.getMarkerFactory());
    }

    @Test
    void selectDelegateReturnsRealBackendOverSimple() {
        var provider = new LogSquelcherSLF4JProvider();
        var simple = new SimpleServiceProvider();
        var real = new StubBackendProvider();

        ILoggerFactory result = provider.selectDelegate(List.of(provider, simple, real));

        assertThat(result).isSameAs(real.factory);
    }

    @Test
    void selectDelegateFallsBackToSimpleWhenNoRealBackendPresent() {
        var provider = new LogSquelcherSLF4JProvider();
        var simple = new SimpleServiceProvider();

        ILoggerFactory result = provider.selectDelegate(List.of(provider, simple));

        assertThat(result).isSameAs(simple.getLoggerFactory());
    }

    @Test
    void selectDelegateReturnsNullWhenOnlySelfPresent() {
        var provider = new LogSquelcherSLF4JProvider();

        ILoggerFactory result = provider.selectDelegate(List.of(provider));

        assertThat(result).isNull();
    }

    @Test
    void selectDelegateReturnsFirstRealBackendWhenMultiplePresent() {
        var provider = new LogSquelcherSLF4JProvider();
        var simple = new SimpleServiceProvider();
        var first = new StubBackendProvider();
        var second = new StubBackendProvider();

        ILoggerFactory result = provider.selectDelegate(List.of(provider, simple, first, second));

        assertThat(result).isSameAs(first.factory);
    }

    @Test
    void selectDelegateSkipsSelf() {
        var provider = new LogSquelcherSLF4JProvider();
        var real = new StubBackendProvider();

        ILoggerFactory result = provider.selectDelegate(List.of(provider, real));

        assertThat(result).isSameAs(real.factory);
    }

    // --- test doubles ---

    private static class StubBackendProvider implements SLF4JServiceProvider {
        final ILoggerFactory factory = new NOPLoggerFactory();

        @Override
        public ILoggerFactory getLoggerFactory() {
            return factory;
        }

        @Override
        public IMarkerFactory getMarkerFactory() {
            return null;
        }

        @Override
        public MDCAdapter getMDCAdapter() {
            return null;
        }

        @Override
        public String getRequestedApiVersion() {
            return "2.0.99";
        }

        @Override
        public void initialize() {
        }
    }
}
