package com.example.treasure_and_battle.manager.game;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.ui.FloatMsgOverlay;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Coordinates player save slots, autosave and the active session clock. */
public class SaveManager {
    private static final String TAG = "SaveManager";
    private static final String SAVE_DIR = "saves";
    private static final String AUTO_SLOT = "auto";
    private static final int MANUAL_SLOT_COUNT = 19;

    private static SaveManager instance;
    private final Context context;
    private final SaveSlotStore store;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable autoSaveRunnable;
    private Runnable playTimeRunnable;
    private volatile long playTimeSeconds;
    private boolean isTracking;

    public static class SlotMeta {
        public String slotId;
        public String displayName;
        public boolean isAuto;
        public boolean isEmpty = true;
        public boolean isUnreadable;
        public String characterName;
        public int level;
        public int currentExp;
        public int expToNextLevel;
        public long timestamp;
    }

    private SaveManager(Context context) {
        this.context = context.getApplicationContext();
        File saveRoot = new File(this.context.getFilesDir(), SAVE_DIR);
        this.store = new SaveSlotStore(saveRoot.toPath());
    }

    public static synchronized SaveManager getInstance(Context context) {
        if (instance == null) {
            instance = new SaveManager(context);
        }
        return instance;
    }

    private static boolean isValidSlot(String slotId) {
        if (AUTO_SLOT.equals(slotId)) return true;
        for (int i = 0; i < MANUAL_SLOT_COUNT; i++) {
            if (("slot_" + i).equals(slotId)) return true;
        }
        return false;
    }

    public List<SlotMeta> getAllSlotMetas() {
        List<SlotMeta> list = new ArrayList<>();
        list.add(loadSlotMeta(AUTO_SLOT));
        for (int i = 0; i < MANUAL_SLOT_COUNT; i++) {
            list.add(loadSlotMeta("slot_" + i));
        }
        return list;
    }

    public SlotMeta getSlotMeta(int index) {
        if (index == 0) return loadSlotMeta(AUTO_SLOT);
        if (index >= 1 && index <= MANUAL_SLOT_COUNT) return loadSlotMeta("slot_" + (index - 1));
        return null;
    }

    private SlotMeta loadSlotMeta(String slotId) {
        SlotMeta meta = new SlotMeta();
        meta.slotId = slotId;
        meta.isAuto = AUTO_SLOT.equals(slotId);
        if (meta.isAuto) {
            meta.displayName = "自动存档";
        } else {
            int num = Integer.parseInt(slotId.substring("slot_".length())) + 1;
            meta.displayName = "存档" + num;
        }

        try {
            Character.SaveData saved = store.read(slotId);
            if (saved != null) {
                meta.characterName = saved.character.name;
                meta.level = saved.character.level;
                meta.currentExp = saved.character.currentExp;
                meta.expToNextLevel = saved.character.expToNextLevel;
                meta.timestamp = saved.timestamp;
                meta.isEmpty = false;
            }
        } catch (RuntimeException | IOException e) {
            meta.isEmpty = false;
            meta.isUnreadable = true;
            Log.w(TAG, "Cannot list save in " + slotId, e);
        }
        return meta;
    }

    /** Writes a complete snapshot while retaining the last readable generation. */
    public synchronized boolean saveGame(Character character, String slotId) {
        if (character == null || !isValidSlot(slotId)) return false;
        try {
            Character.SaveData data = character.toSaveData();
            data.timestamp = System.currentTimeMillis();
            data.playTimeSeconds = playTimeSeconds;
            store.write(slotId, data);
            return true;
        } catch (RuntimeException | IOException e) {
            Log.w(TAG, "Cannot write save in " + slotId, e);
            return false;
        }
    }

    public boolean saveToSlot(Character character, int slotIndex) {
        if (slotIndex < 1 || slotIndex > MANUAL_SLOT_COUNT) return false;
        return saveGame(character, "slot_" + (slotIndex - 1));
    }

    /** Loads the latest readable snapshot and restores the clock only after restoring the character. */
    public synchronized Character loadGame(String slotId) {
        if (!isValidSlot(slotId)) return null;
        try {
            Character.SaveData data = store.read(slotId);
            if (data == null) return null;
            Character character = Character.fromSaveData(data.character, context);
            if (character != null) {
                playTimeSeconds = Math.max(0, data.playTimeSeconds);
            }
            return character;
        } catch (RuntimeException | IOException e) {
            Log.w(TAG, "Cannot load save in " + slotId, e);
            return null;
        }
    }

    public Character loadFromSlot(int slotIndex) {
        String slotId;
        if (slotIndex == 0) {
            slotId = AUTO_SLOT;
        } else if (slotIndex >= 1 && slotIndex <= MANUAL_SLOT_COUNT) {
            slotId = "slot_" + (slotIndex - 1);
        } else {
            return null;
        }
        return loadGame(slotId);
    }

    public boolean isAutoSlot(String slotId) {
        return AUTO_SLOT.equals(slotId);
    }

    public boolean isSlotEmpty(String slotId) {
        return !isValidSlot(slotId) || loadSlotMeta(slotId).isEmpty;
    }

    public boolean autoSave(Character character) {
        if (character == null) return false;
        boolean ok = saveGame(character, AUTO_SLOT);
        if (ok) {
            FloatMsgOverlay.showFloatMsg(context, "自动存档成功");
        }
        return ok;
    }

    public void startAutoSaveTimer(Character character, long intervalMs) {
        stopAutoSaveTimer();
        autoSaveRunnable = new Runnable() {
            @Override
            public void run() {
                autoSave(character);
                handler.postDelayed(this, intervalMs);
            }
        };
        handler.postDelayed(autoSaveRunnable, intervalMs);
    }

    public void stopAutoSaveTimer() {
        if (autoSaveRunnable != null) {
            handler.removeCallbacks(autoSaveRunnable);
            autoSaveRunnable = null;
        }
    }

    public void startPlayTimeTracking() {
        if (isTracking) return;
        isTracking = true;
        playTimeRunnable = new Runnable() {
            @Override
            public void run() {
                playTimeSeconds++;
                handler.postDelayed(this, 1000);
            }
        };
        handler.postDelayed(playTimeRunnable, 1000);
    }

    public void stopPlayTimeTracking() {
        isTracking = false;
        if (playTimeRunnable != null) {
            handler.removeCallbacks(playTimeRunnable);
            playTimeRunnable = null;
        }
    }

    public long getPlayTimeSeconds() {
        return playTimeSeconds;
    }
}
