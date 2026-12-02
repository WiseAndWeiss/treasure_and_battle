package com.example.treasure_and_battle.manager.event;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.example.treasure_and_battle.event.EventRules;
import com.example.treasure_and_battle.manager.battle.MonsterManager;
import com.example.treasure_and_battle.manager.game.AssetConfigLoader;
import com.example.treasure_and_battle.model.event.EventConfig;
import com.example.treasure_and_battle.model.event.EventType;
import com.example.treasure_and_battle.model.event.GeoPoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/** Holds the transient map world for the current game. Its event data has no map view or SDK handles. */
public final class EventManager {
    private static final String TAG = "EventManager";
    private static final String CONFIG_PATH = "configs/event_config.json";
    private static final int PLACEMENT_ATTEMPTS = 50;
    private static EventManager instance;

    private final EventConfig config;
    private final LongSupplier clock;
    private final Random random;
    private final IntSupplier monsterTemplate;
    private final List<MapEvent> events = new ArrayList<>();
    private final List<MapEvent> eventView = Collections.unmodifiableList(events);
    private long nextEventId;
    private GeoPoint currentPosition;
    private long generationIntervalOverride;
    private long battleExpiryOverride;
    private long benefitExpiryOverride;
    private long neutralExpiryOverride;
    private boolean paused;

    public static final class MapEvent {
        private final long id;
        private final GeoPoint position;
        private EventConfig.EventItem definition;
        private EventConfig.EventSubItem action;
        private long createdAt;
        private int guardTemplateId;
        private List<Integer> battlePreview = Collections.emptyList();

        private MapEvent(long id, GeoPoint position) {
            this.id = id;
            this.position = position;
        }

        public long id() { return id; }
        public GeoPoint position() { return position; }
        public EventConfig.EventItem definition() { return definition; }
        public EventConfig.EventSubItem action() { return action; }
        public EventType type() { return definition.category(); }
        public int guardTemplateId() { return guardTemplateId; }
        public List<Integer> battlePreview() { return battlePreview; }

        public void setBattlePreview(List<Integer> templateIds) {
            battlePreview = Collections.unmodifiableList(new ArrayList<>(templateIds));
        }
    }

    /** Category and action always come from the same configuration entry. */
    public static final class ResolvedEvent {
        public final EventType type;
        public final EventConfig.EventSubItem action;
        public final int guardTemplateId;

        private ResolvedEvent(EventType type, EventConfig.EventSubItem action, int guardTemplateId) {
            this.type = type;
            this.action = action;
            this.guardTemplateId = guardTemplateId;
        }
    }

    public static synchronized EventManager getInstance(Context context) {
        if (instance == null) {
            Context application = context.getApplicationContext();
            Random random = new Random();
            instance = new EventManager(loadConfig(application), SystemClock::elapsedRealtime,
                    random, () -> MonsterManager.getInstance(application).pickRandomMonsterTemplateId(random));
        }
        return instance;
    }

    EventManager(EventConfig config, LongSupplier clock, Random random, IntSupplier monsterTemplate) {
        validate(config);
        this.config = config;
        this.clock = clock;
        this.random = random;
        this.monsterTemplate = monsterTemplate;
    }

    private static EventConfig loadConfig(Context context) {
        try {
            return AssetConfigLoader.read(context, CONFIG_PATH, EventConfig.class, loaded -> {
                validate(loaded);
                for (EventConfig.EventItem event : loaded.getEvents()) {
                    event.getStrokeColorInt();
                    event.getFillColorInt();
                }
            });
        } catch (AssetConfigLoader.ConfigException invalid) {
            Log.e(TAG, "Using fallback events: " + invalid.getMessage(), invalid);
            return defaultConfig();
        }
    }

    static void validate(EventConfig config) {
        if (config == null || config.getGlobal() == null || config.getEvents() == null
                || config.getEvents().length == 0) {
            throw new IllegalArgumentException("Expected event definitions and generation settings");
        }
        EventConfig.GlobalConfig global = config.getGlobal();
        if (global.getMaxCount() <= 0 || global.getMinDistance() < 0
                || global.getMaxDistance() < global.getMinDistance() || global.getGenerateInterval() <= 0
                || global.getGenerateMinNum() < 0 || global.getGenerateMaxNum() < global.getGenerateMinNum()
                || global.getGenerateMaxNum() == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid event generation settings");
        }
        long totalWeight = 0;
        EnumSet<EventType> seen = EnumSet.noneOf(EventType.class);
        for (EventConfig.EventItem event : config.getEvents()) {
            if (event == null || event.getType() == null || !seen.add(event.category())
                    || event.getRadius() <= 0 || event.getTriggerDistance() <= 0
                    || event.getExpireTime() <= 0) {
                throw new IllegalArgumentException("Invalid or duplicate event definition");
            }
            totalWeight += Math.max(1, event.getWeight());
            if (totalWeight > Integer.MAX_VALUE) throw new IllegalArgumentException("Event weight overflow");
            EventConfig.EventSubItem[] actions = event.getSubEvents();
            if (actions != null) {
                for (EventConfig.EventSubItem action : actions) {
                    if (action == null || action.getKey() == null || action.getKey().trim().isEmpty()) {
                        throw new IllegalArgumentException("Missing action key for " + event.category());
                    }
                }
            }
        }
        if (seen.contains(EventType.UNKNOWN) && seen.size() != EventType.values().length) {
            throw new IllegalArgumentException("Unknown events require all reveal categories");
        }
    }

    private static EventConfig defaultConfig() {
        EventConfig fallback = new EventConfig();
        EventConfig.GlobalConfig global = new EventConfig.GlobalConfig();
        global.setMaxCount(12);
        global.setMinDistance(100);
        global.setMaxDistance(500);
        global.setGenerateInterval(10000);
        global.setGenerateMinNum(2);
        global.setGenerateMaxNum(4);
        fallback.setGlobal(global);

        EventConfig.EventItem battle = new EventConfig.EventItem();
        battle.setType(EventType.BATTLE.name());
        battle.setWeight(100);
        battle.setRadius(30);
        battle.setStrokeColor("#FFFF0000");
        battle.setFillColor("#30FF0000");
        battle.setExpireTime(30000);
        battle.setTriggerDistance(70);
        fallback.setEvents(new EventConfig.EventItem[]{battle});
        return fallback;
    }

    public void updateCurrentPosition(GeoPoint position) {
        currentPosition = position;
    }

    public GeoPoint currentPosition() {
        return currentPosition;
    }

    public int generateRandomEvents() {
        if (currentPosition == null || paused) return 0;
        removeExpiredEvents();
        EventConfig.GlobalConfig global = config.getGlobal();
        int count = EventRules.batchSize(global.getGenerateMinNum(), global.getGenerateMaxNum(),
                global.getMaxCount() - events.size(), random);
        int created = 0;
        for (int i = 0; i < count; i++) {
            EventConfig.EventItem definition = EventRules.selectWeighted(config.getEvents(),
                    EventConfig.EventItem::getWeight, random);
            GeoPoint position = findSpawnPosition(definition.category(), global);
            if (position == null) continue;
            spawn(position, definition, chooseAction(definition));
            created++;
        }
        return created;
    }

    private GeoPoint findSpawnPosition(EventType type, EventConfig.GlobalConfig global) {
        for (int i = 0; i < PLACEMENT_ATTEMPTS; i++) {
            double distance = EventRules.spawnDistance(global.getMinDistance(), global.getMaxDistance(), random);
            GeoPoint candidate = currentPosition.offset(distance, random.nextDouble() * 2 * Math.PI);
            boolean valid = true;
            for (MapEvent event : events) {
                if (!EventRules.canPlace(type, event.type(), candidate.distanceTo(event.position))) {
                    valid = false;
                    break;
                }
            }
            if (valid) return candidate;
        }
        return null;
    }

    /** Forced spawns preserve the consumable/debug behavior of bypassing normal batch limits. */
    public boolean forceSpawnEvent(EventType type) {
        EventConfig.EventItem definition = definitionFor(type);
        return currentPosition != null && definition != null
                && spawnAtCurrentPosition(definition, chooseAction(definition)) != null;
    }

    public MapEvent spawnAtCurrentPosition(EventConfig.EventItem definition, EventConfig.EventSubItem action) {
        if (currentPosition == null) return null;
        return spawn(currentPosition, definition, action);
    }

    private MapEvent spawn(GeoPoint position, EventConfig.EventItem definition, EventConfig.EventSubItem action) {
        MapEvent event = new MapEvent(++nextEventId, position);
        updateEvent(event, definition, action);
        events.add(event);
        return event;
    }

    private void updateEvent(MapEvent event, EventConfig.EventItem definition, EventConfig.EventSubItem action) {
        updateEvent(event, definition, action, guardFor(definition.category(), action));
    }

    private void updateEvent(MapEvent event, EventConfig.EventItem definition, EventConfig.EventSubItem action,
                             int guardTemplateId) {
        event.definition = definition;
        event.action = action;
        event.createdAt = clock.getAsLong();
        event.battlePreview = Collections.emptyList();
        event.guardTemplateId = guardTemplateId;
    }

    private int guardFor(EventType type, EventConfig.EventSubItem action) {
        boolean needsGuard = type == EventType.BATTLE || (type == EventType.NEUTRAL && action != null
                && ("monster_camp".equals(action.getKey()) || "cursed_chest".equals(action.getKey())));
        return needsGuard ? monsterTemplate.getAsInt() : 0;
    }

    public EventConfig.EventItem definitionFor(EventType type) {
        for (EventConfig.EventItem definition : config.getEvents()) {
            if (definition.category() == type) return definition;
        }
        return null;
    }

    public EventConfig.EventSubItem chooseAction(EventConfig.EventItem definition) {
        EventConfig.EventSubItem[] actions = definition.getSubEvents();
        return actions == null || actions.length == 0 ? null : actions[random.nextInt(actions.length)];
    }

    public int removeExpiredEvents() {
        int previous = events.size();
        long now = clock.getAsLong();
        events.removeIf(event -> isExpired(event, now));
        return previous - events.size();
    }

    private boolean isExpired(MapEvent event, long now) {
        long override;
        switch (event.type()) {
            case BATTLE: override = battleExpiryOverride; break;
            case BENEFIT: override = benefitExpiryOverride; break;
            default: override = neutralExpiryOverride;
        }
        long lifetime = override > 0 ? override : event.definition.getExpireTime();
        return EventRules.hasExpired(event.createdAt, lifetime, now);
    }

    public boolean inTriggerRange(MapEvent event) {
        return currentPosition != null && EventRules.inRange(currentPosition.distanceTo(event.position),
                event.definition.getTriggerDistance());
    }

    public MapEvent firstBattleInRange() {
        long now = clock.getAsLong();
        for (MapEvent event : events) {
            if (event.type() == EventType.BATTLE && !isExpired(event, now) && inTriggerRange(event)) return event;
        }
        return null;
    }

    /** Commit at interaction completion, so an expired marker or repeated animation cannot grant an event. */
    public ResolvedEvent consume(MapEvent event) {
        if (!events.contains(event) || !inTriggerRange(event) || isExpired(event, clock.getAsLong())) return null;
        events.remove(event);
        if (event.type() != EventType.UNKNOWN) {
            return new ResolvedEvent(event.type(), event.action, event.guardTemplateId);
        }

        EventConfig.EventItem definition = definitionFor(EventRules.revealCategory(random));
        if (definition == null) return null;
        EventConfig.EventSubItem action = chooseAction(definition);
        return new ResolvedEvent(definition.category(), action, guardFor(definition.category(), action));
    }

    public boolean hasUnknownEvents() {
        long now = clock.getAsLong();
        for (MapEvent event : events) {
            if (event.type() == EventType.UNKNOWN && !isExpired(event, now)) return true;
        }
        return false;
    }

    public String revealUnknownEvent() {
        return revealUnknownEvent(() -> true);
    }

    /** A paid reveal authorizes the charge only when an unexpired marker can change. */
    public String revealUnknownEvent(BooleanSupplier authorize) {
        removeExpiredEvents();
        List<MapEvent> unknown = new ArrayList<>();
        for (MapEvent event : events) {
            if (event.type() == EventType.UNKNOWN) unknown.add(event);
        }
        if (unknown.isEmpty()) return "当前地图上没有未知事件可揭示。";
        MapEvent target = unknown.get(random.nextInt(unknown.size()));
        EventConfig.EventItem definition = definitionFor(EventRules.revealCategory(random));
        if (definition == null) return "占卜出现误差，未能揭示事件。";
        EventConfig.EventSubItem action = chooseAction(definition);
        int guardTemplateId = guardFor(definition.category(), action);
        if (!authorize.getAsBoolean()) return "你的金币不足，无法支付占卜费用。";
        updateEvent(target, definition, action, guardTemplateId);
        return "占卜成功！一个未知事件被揭示为：" + (action == null ? target.type() : action.getName());
    }

    public int removeEventsAtPosition(GeoPoint position, double radiusMeters) {
        int previous = events.size();
        events.removeIf(event -> EventRules.inRange(position.distanceTo(event.position), radiusMeters));
        return previous - events.size();
    }

    public void clearAllEvents() { events.clear(); }
    public long generationInterval() {
        return generationIntervalOverride > 0 ? generationIntervalOverride : config.getGlobal().getGenerateInterval();
    }
    public void setRate(long generationMs, long battleMs, long benefitMs, long neutralMs) {
        generationIntervalOverride = generationMs;
        battleExpiryOverride = battleMs;
        benefitExpiryOverride = benefitMs;
        neutralExpiryOverride = neutralMs;
    }
    public boolean isPaused() { return paused; }
    public void setPaused(boolean paused) { this.paused = paused; }
    public List<MapEvent> getEvents() { return eventView; }
    public EventConfig.EventItem[] getEventItems() { return config.getEvents().clone(); }
}
