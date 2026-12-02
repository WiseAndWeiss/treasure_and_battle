package com.example.treasure_and_battle.manager.game;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.ui.FloatMsgOverlay;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Coordinates player save slots, autosave and the active session clock. */
public class SaveManager {
    private static final String TAG = "SaveManager";
    private static final String SAVE_DIR = "saves";
    private static final String AUTO_SLOT = "auto";
    private static final int MANUAL_SLOT_COUNT = 19;

    private static SaveManager instance;
    private final Context context;
    private final SaveCodec codec = new SaveCodec();
    private final SaveSlotStore store;
    private final ExecutorService saveIo = createSaveExecutor();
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
        this.store = new SaveSlotStore(saveRoot.toPath(), codec);
    }

    public static synchronized SaveManager getInstance(Context context) {
        if (instance == null) {
            instance = new SaveManager(context);
        }
        return instance;
    }

    private static ExecutorService createSaveExecutor() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(), task -> {
                    Thread thread = new Thread(task, "save-io");
                    thread.setDaemon(true);
                    return thread;
                });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    private static boolean isValidSlot(String slotId) {
        if (AUTO_SLOT.equals(slotId)) return true;
        for (int i = 0; i < MANUAL_SLOT_COUNT; i++) {
            if (("slot_" + i).equals(slotId)) return true;
        }
        return false;
    }

    public List<SlotMeta> getAllSlotMetas() {
        return CompletableFuture.supplyAsync(this::readAllSlotMetas, saveIo).join();
    }

    private List<SlotMeta> readAllSlotMetas() {
        List<SlotMeta> list = new ArrayList<>();
        list.add(loadSlotMeta(AUTO_SLOT));
        for (int i = 0; i < MANUAL_SLOT_COUNT; i++) {
            list.add(loadSlotMeta("slot_" + i));
        }
        return list;
    }

    public SlotMeta getSlotMeta(int index) {
        if (index == 0) return getSlotMeta(AUTO_SLOT);
        if (index >= 1 && index <= MANUAL_SLOT_COUNT) return getSlotMeta("slot_" + (index - 1));
        return null;
    }

    private SlotMeta getSlotMeta(String slotId) {
        return CompletableFuture.supplyAsync(() -> loadSlotMeta(slotId), saveIo).join();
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

    /** Writes a complete snapshot and waits for its turn in the save queue. */
    public boolean saveGame(Character character, String slotId) {
        return queueSave(character, slotId).join();
    }

    /**
     * Captures the character on its owner thread, then writes the encoded snapshot in the
     * background. Invokes completion on the main thread after the write succeeds or fails.
     */
    public void saveGameAsync(Character character, String slotId, Consumer<Boolean> completion) {
        queueSave(character, slotId).thenAccept(success -> handler.post(() -> completion.accept(success)));
    }

    private synchronized CompletableFuture<Boolean> queueSave(Character character, String slotId) {
        if (character == null || !isValidSlot(slotId)) return CompletableFuture.completedFuture(false);
        try {
            Character.SaveData data = character.toSaveData();
            data.timestamp = System.currentTimeMillis();
            data.playTimeSeconds = playTimeSeconds;
            byte[] snapshot = codec.encode(data);
            return CompletableFuture.supplyAsync(() -> writeSnapshot(slotId, snapshot), saveIo);
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot capture save in " + slotId, e);
            return CompletableFuture.completedFuture(false);
        }
    }

    private boolean writeSnapshot(String slotId, byte[] snapshot) {
        try {
            store.write(slotId, snapshot);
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
            Character.SaveData data = CompletableFuture.supplyAsync(() -> readSave(slotId), saveIo).join();
            if (data == null) return null;
            Character character = Character.fromSaveData(data.character, context);
            if (character != null) {
                playTimeSeconds = Math.max(0, data.playTimeSeconds);
            }
            return character;
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot load save in " + slotId, e);
            return null;
        }
    }

    private Character.SaveData readSave(String slotId) {
        try {
            return store.read(slotId);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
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
        return !isValidSlot(slotId) || getSlotMeta(slotId).isEmpty;
    }

    public boolean autoSave(Character character) {
        if (character == null) return false;
        boolean ok = saveGame(character, AUTO_SLOT);
        if (ok) {
            FloatMsgOverlay.showFloatMsg(context, "自动存档成功");
        }
        return ok;
    }

    /** Queues an autosave without waiting for disk I/O. */
    public void autoSaveAsync(Character character) {
        if (character == null) return;
        saveGameAsync(character, AUTO_SLOT, success -> {
            if (success) {
                FloatMsgOverlay.showFloatMsg(context, "自动存档成功");
            }
        });
    }

    public void startAutoSaveTimer(Character character, long intervalMs) {
        stopAutoSaveTimer();
        autoSaveRunnable = new Runnable() {
            @Override
            public void run() {
                autoSaveAsync(character);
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
