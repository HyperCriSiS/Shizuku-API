package rikka.shizuku.server;

import java.util.HashMap;
import java.util.Map;

/**
 * How many calls of apps the server handles at the same time. A call can last as long as the other side wants, so
 * without a limit apps could hold every binder thread, and not even their access could be taken away then.
 */
public final class CallLimit {

    /** The server has 64 binder threads. What is left over stays free for the manager. */
    public static final CallLimit CALLS = new CallLimit(32, 48, 8, 1000);

    private final Map<Integer, Integer> running = new HashMap<>();
    private final int perApp;
    private final int all;
    private final int waiters;
    private final long waitMs;
    private int total;
    private int waiting;

    /**
     * @param waiters how many calls may wait for others to end, so that a short burst goes through. Each of them holds
     *                a thread as well.
     */
    CallLimit(int perApp, int all, int waiters, long waitMs) {
        this.perApp = perApp;
        this.all = all;
        this.waiters = waiters;
        this.waitMs = waitMs;
    }

    /** Lets the call go on, after which {@link #leave} has to follow, or throws. */
    public synchronized void enter(int uid) {
        if (isFull(uid)) {
            if (waiting >= waiters) throw tooMany();
            waiting++;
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
            }
        }
        running.merge(uid, 1, Integer::sum);
        total++;
    }

    public synchronized void leave(int uid) {
        running.computeIfPresent(uid, (key, count) -> count > 1 ? count - 1 : null);
        total--;
        notifyAll();
    }

    private boolean isFull(int uid) {
        return total >= all || running.getOrDefault(uid, 0) >= perApp;
    }

    private static IllegalStateException tooMany() {
        return new IllegalStateException("Too many calls at the same time");
    }
}
