package com.example.treasure_and_battle.event;

import com.example.treasure_and_battle.model.event.EventType;

import java.util.Random;
import java.util.function.ToIntFunction;

/** Rules shared by timed generation, map input, and event resolution. */
public final class EventRules {
    private EventRules() {}

    public static <T> T selectWeighted(T[] choices, ToIntFunction<T> weight, Random random) {
        int total = 0;
        for (T choice : choices) {
            total += Math.max(1, weight.applyAsInt(choice));
        }
        int roll = random.nextInt(total);
        for (T choice : choices) {
            roll -= Math.max(1, weight.applyAsInt(choice));
            if (roll < 0) return choice;
        }
        throw new IllegalStateException("Event weights changed during selection");
    }

    public static EventType revealCategory(Random random) {
        int percentile = random.nextInt(100);
        if (percentile < 70) return EventType.BATTLE;
        if (percentile < 85) return EventType.NEUTRAL;
        return EventType.BENEFIT;
    }

    public static int batchSize(int min, int max, int slots, Random random) {
        return slots <= 0 ? 0 : Math.min(slots, min + random.nextInt(max - min + 1));
    }

    public static double spawnDistance(int minMeters, int maxMeters, Random random) {
        return minMeters + random.nextDouble() * (maxMeters - minMeters);
    }

    public static boolean canPlace(EventType candidate, EventType existing, double metersApart) {
        // Battle markers have a wider exclusion radius to avoid overlapping encounters.
        int spacing = candidate == EventType.BATTLE && existing == EventType.BATTLE ? 150 : 60;
        return metersApart >= spacing;
    }

    public static boolean inRange(double distanceMeters, double limitMeters) {
        return distanceMeters <= limitMeters;
    }

    public static boolean hasExpired(long createdAtMs, long expiryMs, long nowMs) {
        return nowMs - createdAtMs >= expiryMs;
    }
}
