package com.example.treasure_and_battle.event;

import java.util.function.LongSupplier;

/** A monotonic deadline survives hiding the map. At most one overdue batch runs on return. */
public final class EventSchedule {
    private static final long UNSET = -1;

    private final LongSupplier clock;
    private long deadline = UNSET;
    private boolean visible;

    public EventSchedule(LongSupplier clock) {
        this.clock = clock;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    public void startAfter(long delayMs) {
        if (deadline == UNSET) resetAfter(delayMs);
    }

    public void resetAfter(long delayMs) {
        deadline = clock.getAsLong() + delayMs;
    }

    public long remainingMs() {
        return deadline == UNSET ? UNSET : Math.max(0, deadline - clock.getAsLong());
    }

    public boolean takeDueBatch(long intervalMs) {
        if (!visible || remainingMs() != 0) return false;
        resetAfter(intervalMs);
        return true;
    }

    public long deadline() {
        return deadline;
    }

    public void restoreDeadline(long restoredDeadline) {
        deadline = restoredDeadline;
    }
}
