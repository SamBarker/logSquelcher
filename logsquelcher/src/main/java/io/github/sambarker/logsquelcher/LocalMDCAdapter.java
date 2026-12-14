package io.github.sambarker.logsquelcher;

import org.slf4j.spi.MDCAdapter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Locally-backed map used when no usable backend MDC adapter exists (no backend, or the backend's
 * adapter is a no-op).
 *
 * <p>Backed by plain {@link ThreadLocal}s on purpose: unlike slf4j's {@code BasicMDCAdapter},
 * values are never inherited by child threads, matching the defaults of both real backends
 * (logback's {@code ThreadLocal} maps and log4j2's {@code DefaultThreadContextMap}). A value is
 * visible only on the thread that put it — there are no copies to go stale on thread pools or
 * event loops.
 *
 * <p>The keyed-deque API is implemented only for {@code MDCAdapter} interface completeness
 * ({@code MDC.pushByKey} must not crash when logsquelcher is the provider). Deques are not
 * captured, replayed or otherwise managed by logsquelcher.
 */
class LocalMDCAdapter implements MDCAdapter {

    private final ThreadLocal<Map<String, String>> contextMap = new ThreadLocal<>();
    private final ThreadLocal<Map<String, Deque<String>>> deques = new ThreadLocal<>();

    @Override
    public void put(String key, String val) {
        if (key == null) {
            throw new IllegalArgumentException("key cannot be null");
        }
        Map<String, String> map = contextMap.get();
        if (map == null) {
            map = new LinkedHashMap<>();
            contextMap.set(map);
        }
        map.put(key, val);
    }

    @Override
    public String get(String key) {
        Map<String, String> map = contextMap.get();
        return map != null ? map.get(key) : null;
    }

    @Override
    public void remove(String key) {
        if (key == null) {
            return;
        }
        Map<String, String> map = contextMap.get();
        if (map == null) {
            return;
        }
        map.remove(key);
        if (map.isEmpty()) {
            contextMap.remove();
        }
    }

    @Override
    public void clear() {
        // MDC.clear() clears the context map only; the keyed deques have their own API
        contextMap.remove();
    }

    @Override
    public Map<String, String> getCopyOfContextMap() {
        Map<String, String> map = contextMap.get();
        return map != null ? new LinkedHashMap<>(map) : null;
    }

    @Override
    public void setContextMap(Map<String, String> contextMap) {
        if (contextMap == null) {
            this.contextMap.remove();
            return;
        }
        this.contextMap.set(new LinkedHashMap<>(contextMap));
    }

    @Override
    public void pushByKey(String key, String value) {
        Map<String, Deque<String>> map = deques.get();
        if (map == null) {
            map = new LinkedHashMap<>();
            deques.set(map);
        }
        map.computeIfAbsent(key, k -> new ArrayDeque<>()).push(value);
    }

    @Override
    public String popByKey(String key) {
        Deque<String> deque = deque(key);
        if (deque == null) {
            return null;
        }
        String value = deque.pop();
        if (deque.isEmpty()) {
            removeDeque(key);
        }
        return value;
    }

    @Override
    public Deque<String> getCopyOfDequeByKey(String key) {
        Deque<String> deque = deque(key);
        return deque != null ? new ArrayDeque<>(deque) : null;
    }

    @Override
    public void clearDequeByKey(String key) {
        removeDeque(key);
    }

    private Deque<String> deque(String key) {
        Map<String, Deque<String>> map = deques.get();
        return map != null ? map.get(key) : null;
    }

    private void removeDeque(String key) {
        if (key == null) {
            return;
        }
        Map<String, Deque<String>> map = deques.get();
        if (map == null) {
            return;
        }
        map.remove(key);
        if (map.isEmpty()) {
            deques.remove();
        }
    }
}
