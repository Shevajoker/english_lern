package org.od.ing.game;

public interface GameScheduler {

    long now();

    Cancellable schedule(Runnable task, long delayMs);

    interface Cancellable {
        void cancel();
    }
}