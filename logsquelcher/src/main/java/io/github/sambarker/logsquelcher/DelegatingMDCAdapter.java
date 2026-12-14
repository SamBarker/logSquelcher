package io.github.sambarker.logsquelcher;

import org.slf4j.helpers.NOPMDCAdapter;
import org.slf4j.spi.MDCAdapter;

import java.util.Deque;
import java.util.Map;

/**
 * MDC adapter returned by {@link LogSquelcherSLF4JProvider}. SLF4J binds this instance early,
 * before the provider initializes, so the instance exists from construction and its delegate is
 * wired once the backend has been selected.
 *
 * <p>With a usable backend MDC adapter every operation goes straight to it, so the backend renders
 * MDC exactly as it would without logsquelcher — including whatever inheritance semantics the
 * backend itself uses. A backend whose adapter is a {@link NOPMDCAdapter} (e.g. slf4j-simple) is
 * treated as no usable backend: operations fall back to a locally-backed, non-inheriting map so
 * {@code MDC.put} is never a silent no-op and captured events can see the values.
 *
 * <p>Values put before a real backend binds are migrated into the backend's adapter at bind
 * time rather than stranded in the local map.
 */
class DelegatingMDCAdapter implements MDCAdapter {

    private final LocalMDCAdapter local = new LocalMDCAdapter();
    // Never null: the local map serves until a real backend adapter binds.
    private volatile MDCAdapter adapter = local;

    /**
     * Wires the selected backend's adapter, called once from provider {@code initialize()}.
     *
     * @throws IllegalStateException if a different real backend adapter is already bound
     */
    void bind(MDCAdapter delegate) {
        if (delegate == null || delegate instanceof NOPMDCAdapter) {
            // No usable backend: keep serving from the local map
            return;
        }
        MDCAdapter current = adapter;
        if (current == delegate) {
            // Idempotent rebind to the same backend
            return;
        }
        if (current != local) {
            throw new IllegalStateException(
                    "MDC delegate already bound to " + current.getClass().getName());
        }
        Map<String, String> preBound = local.getCopyOfContextMap();
        if (preBound != null) {
            delegate.setContextMap(preBound);
            local.clear();
        }
        adapter = delegate;
    }

    @Override
    public void put(String key, String val) {
        adapter.put(key, val);
    }

    @Override
    public String get(String key) {
        return adapter.get(key);
    }

    @Override
    public void remove(String key) {
        adapter.remove(key);
    }

    @Override
    public void clear() {
        adapter.clear();
    }

    @Override
    public Map<String, String> getCopyOfContextMap() {
        return adapter.getCopyOfContextMap();
    }

    @Override
    public void setContextMap(Map<String, String> contextMap) {
        adapter.setContextMap(contextMap);
    }

    @Override
    public void pushByKey(String key, String value) {
        adapter.pushByKey(key, value);
    }

    @Override
    public String popByKey(String key) {
        return adapter.popByKey(key);
    }

    @Override
    public Deque<String> getCopyOfDequeByKey(String key) {
        return adapter.getCopyOfDequeByKey(key);
    }

    @Override
    public void clearDequeByKey(String key) {
        adapter.clearDequeByKey(key);
    }
}
