package org.od.ing.game;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ManualScheduler implements GameScheduler {

    private record Task(long time, long seq, Runnable action, boolean[] cancelled) implements Comparable<Task> {
        @Override
        public int compareTo(Task other) {
            int byTime = Long.compare(time, other.time);
            return byTime != 0 ? byTime : Long.compare(seq, other.seq);
        }
    }

    private final List<Task> tasks = new ArrayList<>();
    private long now;
    private long seq;

    @Override
    public long now() {
        return now;
    }

    @Override
    public Cancellable schedule(Runnable action, long delayMs) {
        boolean[] cancelled = {false};
        Task task = new Task(now + delayMs, seq++, action, cancelled);
        tasks.add(task);
        return () -> cancelled[0] = true;
    }

    public void advance(long ms) {
        long target = now + ms;
        while (true) {
            Task next = tasks.stream()
                    .filter(t -> !t.cancelled()[0] && t.time() <= target)
                    .min(Comparator.naturalOrder())
                    .orElse(null);
            if (next == null) {
                break;
            }
            tasks.remove(next);
            now = Math.max(now, next.time());
            next.action().run();
        }
        now = target;
    }

    public void setTime(long value) {
        this.now = value;
    }
}