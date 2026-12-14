package io.github.sambarker.logsquelcher;

import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPMDCAdapter;
import org.slf4j.spi.MDCAdapter;

import java.util.Deque;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DelegatingMDCAdapterTest {

    private final DelegatingMDCAdapter adapter = new DelegatingMDCAdapter();

    @Test
    void shouldRoundTripValuesLocallyWhenNoDelegateBound() {
        adapter.put("requestId", "abc-123");

        assertThat(adapter.get("requestId")).isEqualTo("abc-123");
        assertThat(adapter.getCopyOfContextMap()).containsEntry("requestId", "abc-123");
    }

    @Test
    void shouldRemoveValuesLocallyWhenNoDelegateBound() {
        adapter.put("requestId", "abc-123");

        adapter.remove("requestId");

        assertThat(adapter.get("requestId")).isNull();
    }

    @Test
    void shouldClearValuesLocallyWhenNoDelegateBound() {
        adapter.put("requestId", "abc-123");

        adapter.clear();

        assertThat(adapter.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void shouldReturnCopyOfContextMapThatDoesNotAliasInternalState() {
        adapter.put("requestId", "abc-123");

        Map<String, String> copy = adapter.getCopyOfContextMap();
        copy.clear();

        assertThat(adapter.get("requestId")).isEqualTo("abc-123");
    }

    @Test
    void shouldReplaceContextMapWhenSetLocally() {
        adapter.put("stale", "old");

        adapter.setContextMap(Map.of("requestId", "abc-123"));

        assertThat(adapter.get("stale")).isNull();
        assertThat(adapter.get("requestId")).isEqualTo("abc-123");
    }

    @Test
    void shouldRoundTripDequesLocallyWhenNoDelegateBound() {
        adapter.pushByKey("stack", "first");
        adapter.pushByKey("stack", "second");

        assertThat(adapter.popByKey("stack")).isEqualTo("second");
        Deque<String> rest = adapter.getCopyOfDequeByKey("stack");
        assertThat(rest).containsExactly("first");

        adapter.clearDequeByKey("stack");
        assertThat(adapter.getCopyOfDequeByKey("stack")).isNull();
    }

    @Test
    void shouldDelegateEverythingToBackendAdapterOnceBound() {
        var delegate = new RecordingMDCAdapter();
        adapter.put("before", "kept-local");

        adapter.bind(delegate);
        delegate.calls.clear();
        adapter.put("requestId", "abc-123");
        adapter.remove("requestId");
        adapter.setContextMap(Map.of("k", "v"));
        adapter.clear();
        adapter.pushByKey("stack", "x");
        adapter.popByKey("stack");
        adapter.get("requestId");
        adapter.getCopyOfContextMap();
        adapter.getCopyOfDequeByKey("stack");
        adapter.clearDequeByKey("stack");

        assertThat(delegate.calls).containsExactly(
                "put:requestId", "remove:requestId", "setContextMap:1", "clear",
                "pushByKey:stack", "popByKey:stack", "get:requestId",
                "getCopyOfContextMap", "getCopyOfDequeByKey:stack", "clearDequeByKey:stack");
    }

    @Test
    void shouldUseLocalMapWhenDelegateAdapterIsNoOp() {
        adapter.bind(new NOPMDCAdapter());

        adapter.put("requestId", "abc-123");

        assertThat(adapter.get("requestId")).isEqualTo("abc-123");
    }

    @Test
    void shouldNotInheritValuesToChildThreads() throws InterruptedException {
        adapter.put("requestId", "abc-123");

        var childMap = new AtomicReference<Map<String, String>>();
        Thread child = new Thread(() -> {
            childMap.set(adapter.getCopyOfContextMap());
            adapter.pushByKey("stack", "child-value");
        });
        child.start();
        child.join();

        assertThat(childMap.get()).isNull();
        assertThat(adapter.getCopyOfDequeByKey("stack")).isNull();
    }

    @Test
    void shouldIsolateValuesBetweenThreads() throws InterruptedException {
        Thread other = new Thread(() -> adapter.put("requestId", "from-other-thread"));
        other.start();
        other.join();

        assertThat(adapter.get("requestId")).isNull();
    }

    @Test
    void shouldKeepPreBindLocalValuesWhenBoundToNoOpDelegate() {
        adapter.put("requestId", "abc-123");

        adapter.bind(new NOPMDCAdapter());

        assertThat(adapter.get("requestId")).isEqualTo("abc-123");
    }

    @Test
    void shouldMigratePreBindLocalValuesIntoBackendOnBind() {
        adapter.put("requestId", "abc-123");
        var delegate = new RecordingMDCAdapter();

        adapter.bind(delegate);

        assertThat(delegate.get("requestId")).isEqualTo("abc-123");
        assertThat(adapter.get("requestId")).isEqualTo("abc-123");
    }

    @Test
    void shouldThrowWhenBindingADifferentRealBackendTwice() {
        var first = new RecordingMDCAdapter();
        var second = new RecordingMDCAdapter();
        adapter.bind(first);

        assertThatThrownBy(() -> adapter.bind(second))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already bound");
    }

    @Test
    void shouldAllowIdempotentRebindToTheSameBackend() {
        var delegate = new RecordingMDCAdapter();
        adapter.bind(delegate);

        assertThatCode(() -> adapter.bind(delegate))
                .doesNotThrowAnyException();

        adapter.put("requestId", "abc-123");
        assertThat(delegate.get("requestId")).isEqualTo("abc-123");
    }

    @Test
    void shouldServeLocalMapWhenBoundToNull() {
        adapter.bind(null);

        adapter.put("requestId", "abc-123");

        assertThat(adapter.get("requestId")).isEqualTo("abc-123");
    }

    private static final class RecordingMDCAdapter implements MDCAdapter {
        final java.util.List<String> calls = new java.util.ArrayList<>();
        private java.util.Map<String, String> contextMap;

        @Override
        public void put(String key, String val) {
            calls.add("put:" + key);
            map().put(key, val);
        }

        @Override
        public String get(String key) {
            calls.add("get:" + key);
            return contextMap != null ? contextMap.get(key) : null;
        }

        @Override
        public void remove(String key) {
            calls.add("remove:" + key);
            if (contextMap != null) {
                contextMap.remove(key);
            }
        }

        @Override
        public void clear() {
            calls.add("clear");
            if (contextMap != null) {
                contextMap.clear();
            }
        }

        @Override
        public Map<String, String> getCopyOfContextMap() {
            calls.add("getCopyOfContextMap");
            return contextMap != null ? new java.util.LinkedHashMap<>(contextMap) : null;
        }

        @Override
        public void setContextMap(Map<String, String> contextMap) {
            calls.add("setContextMap:" + (contextMap == null ? "null" : contextMap.size()));
            this.contextMap = contextMap != null ? new java.util.LinkedHashMap<>(contextMap) : null;
        }

        @Override
        public void pushByKey(String key, String value) {
            calls.add("pushByKey:" + key);
        }

        @Override
        public String popByKey(String key) {
            calls.add("popByKey:" + key);
            return null;
        }

        @Override
        public Deque<String> getCopyOfDequeByKey(String key) {
            calls.add("getCopyOfDequeByKey:" + key);
            return null;
        }

        @Override
        public void clearDequeByKey(String key) {
            calls.add("clearDequeByKey:" + key);
        }

        private Map<String, String> map() {
            if (contextMap == null) {
                contextMap = new java.util.LinkedHashMap<>();
            }
            return contextMap;
        }
    }
}
