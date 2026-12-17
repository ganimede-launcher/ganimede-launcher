package org.ganimede.launcher.core;

import static org.ganimede.launcher.Expect.eq;

import java.util.ArrayDeque;
import java.util.Queue;

/** Issue 273: the cache the search's contacts and web suggestions share, with its two threads played by hand. */
public final class LookupTest {
    /** A thread played by hand: what was posted to it runs only when the test says so. */
    private static final class Hand implements java.util.concurrent.Executor {
        final Queue<Runnable> posted = new ArrayDeque<>();
        @Override public void execute(Runnable r) { posted.add(r); }
        void runAll() { while (!posted.isEmpty()) posted.poll().run(); }
    }

    public static void testAReadIsStoredAndAnnouncedOnTheMainThread() {
        Hand work = new Hand(), main = new Hand();
        Lookup<String> lookup = new Lookup<>(work, main);
        int[] done = {0};
        lookup.read("meteo", () -> "rows", () -> done[0]++);
        work.runAll();
        eq(0, done[0], "the work is done, the main thread has not run yet");
        eq(null, lookup.get("meteo"), "stored on the main thread, not on the work's");
        main.runAll();
        eq("rows", lookup.get("meteo"), "stored");
        eq(1, done[0], "announced once");
    }

    public static void testANullAnswerIsNotStoredButCompletesOnMain() {
        Hand work = new Hand(), main = new Hand();
        Lookup<String> lookup = new Lookup<>(work, main);
        int[] done = {0};
        lookup.read("meteo", () -> null, () -> done[0]++);
        work.runAll();
        eq(0, done[0], "even a failed read completes on main, not on the worker");
        main.runAll();
        eq(null, lookup.get("meteo"), "a failed read is not \"nothing found\"");
        eq(1, done[0], "a failed read must run its completion so the caller can settle its token");
    }

    public static void testAFailedReadSettlesTheAsk() {
        Hand work = new Hand(), main = new Hand();
        Lookup<String> lookup = new Lookup<>(work, main);
        String query = "te", token = query + "\n"; // ContactSearch's Show all token differs from the cache key.
        eq(true, lookup.asks(token), "the contact read starts");
        lookup.read(query, () -> null, () -> lookup.settled(token));
        eq(false, lookup.asks(token), "the same question cannot run twice while work is pending");
        work.runAll();
        eq(false, lookup.asks(token), "the question stays pending until main receives the failure");
        main.runAll();
        eq(true, lookup.asks(token), "a failed contact read must settle its token so the same question can be retried");
        eq(null, lookup.get(query), "a failure must leave the answer uncached");

        lookup.read(query, () -> "rows", () -> lookup.settled(token));
        work.runAll();
        main.runAll();
        eq("rows", lookup.get(query), "retrying the same question can recover from a failed read");
    }

    public static void testTheTwentyFirstKeyPushesOutTheOldest() {
        Hand work = new Hand(), main = new Hand();
        Lookup<String> lookup = new Lookup<>(work, main);
        for (int i = 0; i <= 20; i++) {
            String k = "q" + i;
            lookup.read(k, () -> k, () -> {});
            work.runAll();
            main.runAll();
        }
        eq(null, lookup.get("q0"), "the oldest of 21 is gone");
        eq("q1", lookup.get("q1"), "the next oldest stays");
        eq("q20", lookup.get("q20"), "the newest stays");
    }

    public static void testClosingForgetsEverything() {
        Hand work = new Hand(), main = new Hand();
        Lookup<String> lookup = new Lookup<>(work, main);
        lookup.read("meteo", () -> "rows", () -> {});
        work.runAll();
        main.runAll();
        lookup.closed();
        eq(null, lookup.get("meteo"), "the search closed: read again next time");
    }

    public static void testClosingLetsTheSameContactQueryStartAgain() {
        Lookup<String> lookup = new Lookup<>(Runnable::run, Runnable::run);
        eq(true, lookup.asks("mario"), "the first contact read starts");
        eq(false, lookup.asks("mario"), "the same contact read is already running");
        lookup.closed();
        eq(true, lookup.asks("mario"), "closing search lets the same contact read start again");
    }

    public static void testAnOlderReadSettlingLeavesTheNewerOneCurrent() {
        Lookup<String> lookup = new Lookup<>(Runnable::run, Runnable::run);
        eq(true, lookup.asks("a"), "the read of a starts");
        eq(true, lookup.asks("b"), "a newer text: the read of b starts");
        lookup.settled("a");
        eq(false, lookup.asks("b"), "a finishing late does not clear b, still running");
        lookup.settled("b");
        eq(true, lookup.asks("b"), "b finished: the same text can be read again");
    }

    public static void testAskingIsTrueOnlyForTheCurrentRead() {
        Lookup<String> lookup = new Lookup<>(Runnable::run, Runnable::run);
        eq(false, lookup.asking("a"), "nothing is being read");
        lookup.asks("a");
        eq(true, lookup.asking("a"), "a is the current read");
        lookup.asks("b");
        eq(new Object[]{false, true}, new Object[]{lookup.asking("a"), lookup.asking("b")}, "b replaced a");
        lookup.settled("b");
        eq(false, lookup.asking("b"), "settled: no current read");
        lookup.asks("c");
        lookup.closed();
        eq(false, lookup.asking("c"), "closing ends the current read");
    }

    public static void testClosingDiscardsAReadStillWaitingForWork() {
        closingDiscards(false);
    }

    public static void testClosingDiscardsAnAnswerStillWaitingForMain() {
        closingDiscards(true);
    }

    private static void closingDiscards(boolean workFinished) {
        Hand work = new Hand(), main = new Hand();
        Lookup<String> lookup = new Lookup<>(work, main);
        int[] done = {0};
        lookup.read("meteo", () -> "old rows", () -> done[0]++);
        if (workFinished) work.runAll();
        lookup.closed();
        work.runAll();
        main.runAll();
        eq(new Object[]{null, 0}, new Object[]{lookup.get("meteo"), done[0]},
                "after closing, an old read must neither refill the cache nor announce its answer");

        lookup.read("meteo", () -> "new rows", () -> done[0]++);
        work.runAll();
        main.runAll();
        eq(new Object[]{"new rows", 1}, new Object[]{lookup.get("meteo"), done[0]},
                "the same key can be read afresh in the next search");
    }
}
