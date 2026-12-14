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
 */
class DelegatingMDCAdapter implements MDCAdapter {

    private volatile MDCAdapter delegate;
    private final MDCAdapter local = new LocalMDCAdapter();

    void bind(MDCAdapter delegate) {
        this.delegate = delegate instanceof NOPMDCAdapter ? null : delegate;
    }

    private MDCAdapter effective() {
        MDCAdapter d = delegate;
        return d != null ? d : local;
    }

    @Override
    public void put(String key, String val) {
        effective().put(key, val);
    }

    @Override
    public String get(String key) {
        return effective().get(key);
    }

    @Override
    public void remove(String key) {
        effective().remove(key);
    }

    @Override
    public void clear() {
        effective().clear();
    }

    @Override
    public Map<String, String> getCopyOfContextMap() {
        return effective().getCopyOfContextMap();
    }

    @Override
    public void setContextMap(Map<String, String> contextMap) {
        effective().setContextMap(contextMap);
    }

    @Override
    public void pushByKey(String key, String value) {
        effective().pushByKey(key, value);
    }

    @Override
    public String popByKey(String key) {
        return effective().popByKey(key);
    }

    @Override
    public Deque<String> getCopyOfDequeByKey(String key) {
        return effective().getCopyOfDequeByKey(key);
    }

    @Override
    public void clearDequeByKey(String key) {
        effective().clearDequeByKey(key);
    }
}
