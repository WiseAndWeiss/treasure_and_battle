package com.example.treasure_and_battle.manager.event;

import com.example.treasure_and_battle.manager.event.EventManager.MapEvent;
import com.example.treasure_and_battle.manager.event.EventManager.ResolvedEvent;
import com.example.treasure_and_battle.model.event.EventConfig;
import com.example.treasure_and_battle.model.event.EventType;
import com.example.treasure_and_battle.model.event.GeoPoint;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class EventManagerTest {
    private static final GeoPoint ORIGIN = new GeoPoint(39.9, 116.4);
    private static final int GUARD_TEMPLATE = 1001;

    private final AtomicLong now = new AtomicLong(1000);
    private EventConfig config;
    private EventManager manager;
    private int revealRoll = 70;

    @Before
    public void setUp() {
        config = new EventConfig();
        EventConfig.GlobalConfig global = new EventConfig.GlobalConfig();
        global.setMaxCount(1);
        global.setMinDistance(220);
        global.setMaxDistance(240);
        global.setGenerateMinNum(1);
        global.setGenerateMaxNum(2);
        global.setGenerateInterval(10000);
        config.setGlobal(global);
        config.setEvents(new EventConfig.EventItem[]{
                definition(EventType.BATTLE, "battle_encounter"), definition(EventType.BENEFIT, "chest"),
                definition(EventType.NEUTRAL, "wandering_vendor"), definition(EventType.UNKNOWN, null)
        });
        manager = new EventManager(config, now::get, new Random() {
            @Override
            public int nextInt(int bound) { return bound == 100 ? revealRoll : 0; }
            @Override
            public double nextDouble() { return 0.5; }
        }, () -> GUARD_TEMPLATE);
    }

    @Test
    public void regularGenerationRequiresLocationAndRespectsPause() {
        assertEquals(0, manager.generateRandomEvents());
        manager.updateCurrentPosition(ORIGIN);
        manager.setPaused(true);
        assertEquals(0, manager.generateRandomEvents());
        manager.setPaused(false);
        assertEquals(1, manager.generateRandomEvents());
    }

    @Test
    public void generationUsesConfiguredDistanceAndAvailableCapacity() {
        manager.updateCurrentPosition(ORIGIN);
        assertEquals(1, manager.generateRandomEvents());
        MapEvent event = manager.getEvents().get(0);
        assertEquals(EventType.BATTLE, event.type());
        assertEquals(230, ORIGIN.distanceTo(event.position()), 0.01);
        assertEquals(GUARD_TEMPLATE, event.guardTemplateId());
        assertEquals(0, manager.generateRandomEvents());
    }

    @Test
    public void candidateTooCloseToExistingEventIsRejectedAfterBoundedRetries() {
        config.getGlobal().setMaxCount(2);
        manager.updateCurrentPosition(ORIGIN);
        assertEquals(1, manager.generateRandomEvents());
        assertEquals(0, manager.generateRandomEvents());
        assertEquals(1, manager.getEvents().size());
    }

    @Test
    public void regularGenerationReclaimsExpiredCapacityWhileMapIsHidden() {
        manager.updateCurrentPosition(ORIGIN);
        assertEquals(1, manager.generateRandomEvents());
        long first = manager.getEvents().get(0).id();
        now.addAndGet(30000);
        assertEquals(1, manager.generateRandomEvents());
        assertEquals(1, manager.getEvents().size());
        assertTrue(manager.getEvents().get(0).id() > first);
    }

    @Test
    public void forcedSpawnsBypassPauseCapacityAndSpacingButRequireLocation() {
        assertFalse(manager.forceSpawnEvent(EventType.BATTLE));
        manager.updateCurrentPosition(ORIGIN);
        manager.setPaused(true);
        assertTrue(manager.forceSpawnEvent(EventType.BATTLE));
        assertTrue(manager.forceSpawnEvent(EventType.BENEFIT));
        assertSame(ORIGIN, manager.getEvents().get(1).position());
        assertEquals(EventType.BENEFIT, manager.getEvents().get(1).type());
    }

    @Test
    public void expiredEventIsRejectedAtCommitEvenBeforeSweep() {
        MapEvent event = spawn(EventType.BATTLE);
        now.addAndGet(29999);
        assertSame(event, manager.firstBattleInRange());
        now.incrementAndGet();
        assertNull(manager.firstBattleInRange());
        assertNull(manager.consume(event));
        assertEquals(1, manager.removeExpiredEvents());
    }

    @Test
    public void outOfRangeAnimationCannotConsumeAndEventCanBeConsumedOnlyOnce() {
        MapEvent event = spawn(EventType.BATTLE);
        manager.updateCurrentPosition(ORIGIN.offset(71, 0));
        assertNull(manager.consume(event));
        assertSame(event, manager.getEvents().get(0));
        manager.updateCurrentPosition(ORIGIN.offset(69, 0));
        assertNotNull(manager.consume(event));
        assertNull(manager.consume(event));
        assertTrue(manager.getEvents().isEmpty());
    }

    @Test
    public void unknownMerchantRetainsItsNeutralCategory() {
        MapEvent event = spawn(EventType.UNKNOWN);
        ResolvedEvent outcome = manager.consume(event);
        assertEquals(EventType.NEUTRAL, outcome.type);
        assertEquals("wandering_vendor", outcome.action.getKey());
        assertEquals(0, outcome.guardTemplateId);
        assertNull(manager.consume(event));
    }

    @Test
    public void unknownBattleReceivesOneGuardTemplate() {
        revealRoll = 69;
        ResolvedEvent outcome = manager.consume(spawn(EventType.UNKNOWN));
        assertEquals(EventType.BATTLE, outcome.type);
        assertEquals(GUARD_TEMPLATE, outcome.guardTemplateId);
    }

    @Test
    public void neutralCombatEventRetainsGuardTemplateThroughConsumption() {
        EventConfig.EventItem neutral = manager.definitionFor(EventType.NEUTRAL);
        neutral.getSubEvents()[0].setKey("cursed_chest");
        MapEvent event = spawn(EventType.NEUTRAL);
        ResolvedEvent outcome = manager.consume(event);
        assertEquals(GUARD_TEMPLATE, event.guardTemplateId());
        assertEquals(GUARD_TEMPLATE, outcome.guardTemplateId);
    }

    @Test
    public void divinationUpdatesSameMarkerAndRestartsItsDeadline() {
        MapEvent unknown = spawn(EventType.UNKNOWN);
        manager.setRate(12, 30000, 30000, 30000);
        now.addAndGet(29999);
        assertTrue(manager.hasUnknownEvents());
        assertTrue(manager.revealUnknownEvent().contains("wandering_vendor"));
        assertSame(unknown, manager.getEvents().get(0));
        assertEquals(EventType.NEUTRAL, unknown.type());
        assertFalse(manager.hasUnknownEvents());
        now.addAndGet(29999);
        assertEquals(0, manager.removeExpiredEvents());
        now.incrementAndGet();
        assertEquals(1, manager.removeExpiredEvents());
    }

    @Test
    public void divinationIgnoresExpiredUnknownMarkers() {
        spawn(EventType.UNKNOWN);
        now.addAndGet(30000);
        assertFalse(manager.hasUnknownEvents());
        assertEquals("当前地图上没有未知事件可揭示。", manager.revealUnknownEvent());
    }

    @Test
    public void paidDivinationWithExpiredMarkerNeverCharges() {
        spawn(EventType.UNKNOWN);
        now.addAndGet(30000);
        AtomicInteger charges = new AtomicInteger();
        String text = manager.revealUnknownEvent(() -> charges.incrementAndGet() == 1);
        assertEquals("当前地图上没有未知事件可揭示。", text);
        assertEquals(0, charges.get());
    }

    @Test
    public void deniedPaymentLeavesMarkerUnchangedAndAValidPaymentRevealsOnce() {
        MapEvent marker = spawn(EventType.UNKNOWN);
        assertTrue(manager.revealUnknownEvent(() -> false).contains("金币不足"));
        assertEquals(EventType.UNKNOWN, marker.type());
        AtomicInteger charges = new AtomicInteger();
        assertTrue(manager.revealUnknownEvent(() -> charges.incrementAndGet() == 1).contains("占卜成功"));
        assertEquals(EventType.NEUTRAL, marker.type());
        manager.revealUnknownEvent(() -> charges.incrementAndGet() == 1);
        assertEquals(1, charges.get());
    }

    @Test
    public void rateOverridesEachCategoryAndSharesUnknownWithNeutral() {
        manager.updateCurrentPosition(ORIGIN);
        for (EventType type : EventType.values()) assertTrue(manager.forceSpawnEvent(type));
        manager.setRate(60, 3, 5, 6);
        assertEquals(60, manager.generationInterval());
        now.addAndGet(3);
        assertEquals(1, manager.removeExpiredEvents());
        now.addAndGet(2);
        assertEquals(1, manager.removeExpiredEvents());
        now.incrementAndGet();
        assertEquals(2, manager.removeExpiredEvents());
        manager.setRate(0, 0, 0, 0);
        assertEquals(10000, manager.generationInterval());
    }

    @Test
    public void distanceRemovalAndClearOnlyAffectOwnedEvents() {
        spawn(EventType.BATTLE);
        manager.updateCurrentPosition(ORIGIN.offset(300, 0));
        assertTrue(manager.forceSpawnEvent(EventType.BENEFIT));
        assertEquals(1, manager.removeEventsAtPosition(ORIGIN, 50));
        assertEquals(EventType.BENEFIT, manager.getEvents().get(0).type());
        manager.clearAllEvents();
        assertTrue(manager.getEvents().isEmpty());
    }

    @Test
    public void exposedListAndBattlePreviewRejectMutation() {
        MapEvent event = spawn(EventType.BATTLE);
        List<Integer> ids = new ArrayList<>();
        ids.add(GUARD_TEMPLATE);
        event.setBattlePreview(ids);
        ids.clear();
        assertEquals(List.of(GUARD_TEMPLATE), event.battlePreview());
        assertThrows(UnsupportedOperationException.class, () -> event.battlePreview().clear());
        assertThrows(UnsupportedOperationException.class, () -> manager.getEvents().clear());
    }

    @Test
    public void invalidGenerationBoundsAreRejected() {
        config.getGlobal().setMinDistance(1000);
        assertThrows(IllegalArgumentException.class, () -> EventManager.validate(config));
    }

    @Test
    public void unknownCategoryRequiresEveryRevealOutcome() {
        config.setEvents(new EventConfig.EventItem[]{definition(EventType.UNKNOWN, null)});
        assertThrows(IllegalArgumentException.class, () -> EventManager.validate(config));
    }

    @Test
    public void unknownOrDuplicateConfigCategoriesAreRejected() {
        EventConfig.EventItem bad = definition(EventType.BATTLE, "battle_encounter");
        bad.setType("TYPOP");
        config.setEvents(new EventConfig.EventItem[]{bad});
        assertThrows(IllegalArgumentException.class, () -> EventManager.validate(config));
        config.setEvents(new EventConfig.EventItem[]{
                definition(EventType.BATTLE, "battle1"), definition(EventType.BATTLE, "battle2")
        });
        assertThrows(IllegalArgumentException.class, () -> EventManager.validate(config));
    }

    private MapEvent spawn(EventType type) {
        manager.updateCurrentPosition(ORIGIN);
        assertTrue(manager.forceSpawnEvent(type));
        return manager.getEvents().get(manager.getEvents().size() - 1);
    }

    private static EventConfig.EventItem definition(EventType type, String key) {
        EventConfig.EventItem event = new EventConfig.EventItem();
        event.setType(type.name());
        event.setWeight(1);
        event.setRadius(50);
        event.setTriggerDistance(70);
        event.setExpireTime(30000);
        if (key != null) {
            EventConfig.EventSubItem action = new EventConfig.EventSubItem();
            action.setKey(key);
            action.setName(key);
            event.setSubEvents(new EventConfig.EventSubItem[]{action});
        }
        return event;
    }
}
