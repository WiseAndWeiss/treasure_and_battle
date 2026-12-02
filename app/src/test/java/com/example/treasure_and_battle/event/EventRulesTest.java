package com.example.treasure_and_battle.event;

import com.example.treasure_and_battle.model.event.EventType;
import com.example.treasure_and_battle.model.event.GeoPoint;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.*;

public class EventRulesTest {
    @Test
    public void weightedSelectionIncludesLegacyMinimumWeight() {
        Integer[] weights = {3, 0, -5};
        assertEquals(Integer.valueOf(3), EventRules.selectWeighted(weights, weight -> weight, roll(2)));
        assertEquals(Integer.valueOf(0), EventRules.selectWeighted(weights, weight -> weight, roll(3)));
        assertEquals(Integer.valueOf(-5), EventRules.selectWeighted(weights, weight -> weight, roll(4)));
    }

    @Test
    public void unknownRevealSlicesTheWholeProbabilityRange() {
        assertEquals(EventType.BATTLE, EventRules.revealCategory(roll(0)));
        assertEquals(EventType.BATTLE, EventRules.revealCategory(roll(69)));
        assertEquals(EventType.NEUTRAL, EventRules.revealCategory(roll(70)));
        assertEquals(EventType.NEUTRAL, EventRules.revealCategory(roll(84)));
        assertEquals(EventType.BENEFIT, EventRules.revealCategory(roll(85)));
        assertEquals(EventType.BENEFIT, EventRules.revealCategory(roll(99)));
    }

    @Test
    public void batchSizeRespectsConfiguredRangeAndAvailableSlots() {
        assertEquals(2, EventRules.batchSize(2, 4, 10, roll(0)));
        assertEquals(4, EventRules.batchSize(2, 4, 10, roll(2)));
        assertEquals(1, EventRules.batchSize(2, 4, 1, roll(2)));
        assertEquals(0, EventRules.batchSize(2, 4, 0, roll(-1)));
    }

    @Test
    public void spacingBoundariesDifferForTwoBattlesAndMixedEvents() {
        assertFalse(EventRules.canPlace(EventType.BATTLE, EventType.BATTLE, 149.99));
        assertTrue(EventRules.canPlace(EventType.BATTLE, EventType.BATTLE, 150));
        assertFalse(EventRules.canPlace(EventType.BATTLE, EventType.NEUTRAL, 59.99));
        assertTrue(EventRules.canPlace(EventType.NEUTRAL, EventType.BATTLE, 60));
        assertTrue(EventRules.inRange(70, 70));
        assertFalse(EventRules.inRange(70.01, 70));
    }

    @Test
    public void geographicOffsetKeepsMetresAcrossLatitudesAndDateline() {
        GeoPoint north = new GeoPoint(70, 179.999);
        GeoPoint east = north.offset(400, Math.PI / 2);
        assertEquals(400, north.distanceTo(east), 0.0001);
        assertTrue(east.longitude < 0);
        GeoPoint beijing = new GeoPoint(39.9, 116.4);
        assertEquals(100, beijing.distanceTo(beijing.offset(100, Math.PI)), 0.0001);
    }

    @Test
    public void elapsedTimeIsInclusiveAtExpiry() {
        assertFalse(EventRules.hasExpired(1000, 60, 1059));
        assertTrue(EventRules.hasExpired(1000, 60, 1060));
    }

    private static Random roll(int result) {
        return new Random() {
            @Override
            public int nextInt(int bound) {
                assertTrue(result >= 0 && result < bound);
                return result;
            }
        };
    }
}
