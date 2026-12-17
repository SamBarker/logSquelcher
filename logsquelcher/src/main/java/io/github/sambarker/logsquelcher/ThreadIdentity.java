package io.github.sambarker.logsquelcher;

/**
 * One point-in-time snapshot of the thread that saw a log call — its name and id, captured
 * together as a single value. SLF4J's event model carries no thread id, so both halves come
 * from the capture side, never mixed with values from a foreign event.
 */
record ThreadIdentity(String name, long id) {

    static ThreadIdentity current() {
        return new ThreadIdentity(Thread.currentThread().getName(), Thread.currentThread().getId());
    }
}
