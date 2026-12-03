package org.od.ing.game;

public final class GameTiming {

    public static final long ANNOUNCE_MS = 800;
    public static final long COUNTDOWN_MS = 3000;
    public static final long FIGHT_MS = 15_000;
    public static final long RESOLVE_MS = 1500;
    public static final long TRANSITION_MS = 700;
    public static final long PENALTY_MS = 1500;
    public static final long CLOSE_GRACE_MS = 100;
    public static final long RECONNECT_GRACE_MS = 10_000;
    public static final long HEARTBEAT_MS = 4500;

    private GameTiming() {
    }
}