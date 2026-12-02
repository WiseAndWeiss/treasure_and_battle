package com.example.treasure_and_battle.event;

import java.util.function.LongSupplier;

/** A monotonic deadline survives hiding the map. At most one overdue batch runs on return. */
public final class EventSchedule {
    private static final long UNSET = -1;

    private final LongSupplier clock;
    private long deadline = UNSET;
    private boolean visible;
    private boolean hasCurrentFix;

    public EventSchedule(LongSupplier clock) {
        this.clock = clock;
    }

    public void setVisible(boolean visible) {
        if (this.visible != visible) hasCurrentFix = false;
        this.visible = visible;
    }

    /** The first fix for a visible map resumes its schedule without rebasing an existing deadline. */
    public boolean acceptLocationFix(long initialDelayMs) {
        if (!visible || hasCurrentFix) return false;
        hasCurrentFix = true;
        if (deadline == UNSET) resetAfter(initialDelayMs);
        return true;
    }

    public void resetAfter(long delayMs) {
        deadline = clock.getAsLong() + delayMs;
    }

    public long remainingMs() {
        return deadline == UNSET ? UNSET : Math.max(0, deadline - clock.getAsLong());
    }

    public boolean takeDueBatch(long intervalMs) {
        if (!hasCurrentFix || remainingMs() != 0) return false;
        resetAfter(intervalMs);
        return true;
    }

    public boolean hasCurrentFix() {
        return hasCurrentFix;
    }

    public long deadline() {
        return deadline;
    }

    public void restoreDeadline(long restoredDeadline) {
        deadline = restoredDeadline;
    }
}
