package dev.dragonhearts;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-player ability timers for the Dragon Gem (kept in memory). */
public final class GemState {

    public enum Slot { LEFT, MIDDLE, RIGHT }

    public enum Phase { READY, ACTIVE, COOLDOWN }

    public record Status(Phase phase, long remainingMs) { }

    private final Map<UUID, long[]> cooldownUntil = new HashMap<>();
    private final Map<UUID, long[]> activeUntil = new HashMap<>();

    public Status status(UUID id, Slot slot) {
        long now = System.currentTimeMillis();
        int i = slot.ordinal();
        long[] act = activeUntil.get(id);
        long[] cd = cooldownUntil.get(id);
        if (act != null && now < act[i]) {
            return new Status(Phase.ACTIVE, act[i] - now);
        }
        if (cd != null && now < cd[i]) {
            return new Status(Phase.COOLDOWN, cd[i] - now);
        }
        return new Status(Phase.READY, 0);
    }

    /** Starts the cooldown and marks the ability as active for {@code activeMs}. */
    public void start(UUID id, Slot slot, long cooldownMs, long activeMs) {
        long now = System.currentTimeMillis();
        cooldownUntil.computeIfAbsent(id, k -> new long[3])[slot.ordinal()] = now + cooldownMs;
        activeUntil.computeIfAbsent(id, k -> new long[3])[slot.ordinal()] = now + activeMs;
    }

    public void endActive(UUID id, Slot slot) {
        long[] act = activeUntil.get(id);
        if (act != null) {
            act[slot.ordinal()] = 0;
        }
    }

    public void resetAll(UUID id) {
        cooldownUntil.remove(id);
        activeUntil.remove(id);
    }

    /** 9s, 1m, 1m 30s ... */
    public static String formatTime(long ms) {
        long secs = (ms + 999) / 1000;
        if (secs < 60) {
            return secs + "s";
        }
        long m = secs / 60;
        long s = secs % 60;
        return s == 0 ? m + "m" : m + "m " + s + "s";
    }
}
