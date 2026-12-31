package rikka.shizuku.server;

import java.util.HashMap;
import java.util.Map;

/**
 * How many calls of apps the server handles at the same time. A call can last as long as the other side wants, so
 * without a limit apps could hold every binder thread, and not even their access could be taken away then.
 */
public final class CallLimit {

    /** The server has 64 binder threads. What is left over stays free for the manager. */
    public static final CallLimit CALLS = new CallLimit(32, 48, 16, 56, 1000);

    private final Map<Integer, Integer> running = new HashMap<>();
    private final Map<Integer, Integer> waitingOf = new HashMap<>();
    private final int perApp;
    private final int all;
    private final int waitersPerApp;
    private final int threads;
    private final long waitMs;
    private int total;
    private int waiting;

    /**
     * @param waitersPerApp how many calls of one app may wait for others to end, so that a short burst goes through
     * @param threads       how many threads all calls may hold together, those that wait included
     */
    CallLimit(int perApp, int all, int waitersPerApp, int threads, long waitMs) {
        this.perApp = perApp;
        this.all = all;
        this.waitersPerApp = waitersPerApp;
        this.threads = threads;
        this.waitMs = waitMs;
    }

    /** Lets the call go on, after which {@link #leave} has to follow, or throws. */
    public synchronized void enter(int uid) {
        if (total + waiting >= threads) throw tooMany();
        if (isFull(uid)) {
            if (waitingOf.getOrDefault(uid, 0) >= waitersPerApp) throw tooMany();
            waiting++;
            waitingOf.merge(uid, 1, Integer::sum);
            try {
                long end = System.nanoTime() + waitMs * 1_000_000;
                while (isFull(uid)) {
                    long left = (end - System.nanoTime()) / 1_000_000;
                    if (left <= 0) throw tooMany();
                    wait(left);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw tooMany();
            } finally {
                waiting--;
                release(waitingOf, uid);
            }
        }
        running.merge(uid, 1, Integer::sum);
        total++;
    }

    public synchronized void leave(int uid) {
        release(running, uid);
        total--;
        notifyAll();
    }

    private static void release(Map<Integer, Integer> counts, int uid) {
        counts.computeIfPresent(uid, (key, count) -> count > 1 ? count - 1 : null);
    }

    private boolean isFull(int uid) {
        return total >= all || running.getOrDefault(uid, 0) >= perApp;
    }

    private static IllegalStateException tooMany() {
        return new IllegalStateException("Too many calls at the same time");
    }
}
