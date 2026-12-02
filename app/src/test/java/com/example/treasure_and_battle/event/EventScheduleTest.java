package com.example.treasure_and_battle.event;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.*;

public class EventScheduleTest {
    private final AtomicLong now = new AtomicLong(100);
    private final EventSchedule schedule = new EventSchedule(now::get);

    @Test
    public void firstFixStartsOneDeadlineAndLaterFixesCannotRebaseIt() {
        assertEquals(-1, schedule.remainingMs());
        schedule.setVisible(true);
        assertFalse(schedule.takeDueBatch(10000));
        assertTrue(schedule.acceptLocationFix(1000));
        now.addAndGet(400);
        assertFalse(schedule.acceptLocationFix(1000));
        assertEquals(600, schedule.remainingMs());
        assertFalse(schedule.takeDueBatch(10000));
    }

    @Test
    public void visibilityPausesExecutionAndResumeRunsOnlyOneOverdueBatch() {
        schedule.setVisible(true);
        assertTrue(schedule.acceptLocationFix(1000));
        schedule.setVisible(false);
        now.addAndGet(20000);
        assertFalse(schedule.acceptLocationFix(1000));
        assertFalse(schedule.takeDueBatch(10000));
        assertEquals(0, schedule.remainingMs());
        schedule.setVisible(true);
        assertFalse(schedule.takeDueBatch(10000));
        assertTrue(schedule.acceptLocationFix(1000));
        assertTrue(schedule.takeDueBatch(10000));
        assertFalse(schedule.takeDueBatch(10000));
        assertEquals(10000, schedule.remainingMs());
    }

    @Test
    public void changingRatePlacesTheNextBatchOneFullIntervalAway() {
        schedule.setVisible(true);
        schedule.acceptLocationFix(1000);
        now.addAndGet(1000);
        schedule.resetAfter(60000);
        assertFalse(schedule.takeDueBatch(60000));
        now.addAndGet(60000);
        assertTrue(schedule.takeDueBatch(60000));
        assertEquals(60000, schedule.remainingMs());
    }

    @Test
    public void recreationRestoresTheOriginalDeadline() {
        schedule.setVisible(true);
        schedule.acceptLocationFix(1000);
        now.addAndGet(800);
        EventSchedule recreated = new EventSchedule(now::get);
        recreated.restoreDeadline(schedule.deadline());
        recreated.setVisible(true);
        assertTrue(recreated.acceptLocationFix(1000));
        assertEquals(200, recreated.remainingMs());
        now.addAndGet(200);
        assertTrue(recreated.takeDueBatch(10000));
    }
}
