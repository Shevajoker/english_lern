package org.od.ing.api;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JoinRateLimiter {

    private static final int LIMIT = 30;
    private static final long WINDOW_MS = 60_000L;

    private record Window(long resetAt, int count) {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public JoinRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public boolean allow(String key) {
        long now = clock.millis();
        synchronized (this) {
            Window window = windows.get(key);
            if (window == null || window.resetAt() <= now) {
                windows.put(key, new Window(now + WINDOW_MS, 1));
                return true;
            }
            if (window.count() >= LIMIT) {
                return false;
            }
            windows.put(key, new Window(window.resetAt(), window.count() + 1));
            return true;
        }
    }
}