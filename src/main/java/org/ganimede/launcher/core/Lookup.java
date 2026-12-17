package org.ganimede.launcher.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Answers read off the main thread, one key at a time, and kept for the last 20 keys (the search's contacts and web
 * suggestions): the work runs on {@code work}, the answer is stored and {@code done} runs on {@code main}; a null answer is
 * not stored. Completion runs on main even after a failed read, so its caller can release the pending token.
 */
public final class Lookup<T> {
    private final Executor work, main;
    private int generation;
    private volatile String asking;
    private final Map<String, T> answers = new LinkedHashMap<String, T>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, T> e) { return size() > 20; }
    };

    public Lookup(Executor work, Executor main) { this.work = work; this.main = main; }

    /** What was read for the key, or null. */
    public T get(String key) { return answers.get(key); }

    /** Whether {@code token} is still the current read, for the worker thread. */
    public boolean asking(String token) { return token.equals(asking); }

    /** Starts a different read; false while the same one is already current. */
    public boolean asks(String token) {
        if (token.equals(asking)) return false;
        asking = token;
        return true;
    }

    /** Finishes this read without clearing a newer one. */
    public void settled(String token) { if (token.equals(asking)) asking = null; }

    public void read(String key, Supplier<T> read, Runnable done) {
        int started = generation;
        work.execute(() -> {
            T found = read.get();
            main.execute(() -> {
                if (started != generation) return;
                if (found != null) answers.put(key, found);
                done.run();
            });
        });
    }

    /** The search closed: everything read is forgotten. */
    public void closed() { generation++; answers.clear(); asking = null; }
}
