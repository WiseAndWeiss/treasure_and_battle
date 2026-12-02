package com.example.treasure_and_battle.manager.game;

import android.util.Log;

import com.example.treasure_and_battle.character.Character;
import com.google.gson.JsonParseException;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Commits one complete snapshot per slot and retains the previous readable generation.
 * Each temporary file is flushed and atomically moved within its destination directory.
 */
final class SaveSlotStore {
    private static final String TAG = "SaveSlotStore";
    private static final String SAVE_FILE = "save.json";
    private static final String BACKUP_FILE = "save.json.bak";

    private final Path root;
    private final SaveCodec codec = new SaveCodec();

    SaveSlotStore(Path root) {
        this.root = root;
    }

    synchronized Character.SaveData read(String slotId) throws IOException {
        Snapshot snapshot = readLatest(root.resolve(slotId));
        return snapshot == null ? null : snapshot.data;
    }

    /**
     * Leaves the current save intact on failure. An unreadable slot can be replaced only if
     * it has a readable backup. A save from an unsupported version always blocks replacement.
     */
    synchronized void write(String slotId, Character.SaveData data) throws IOException {
        byte[] bytes = codec.encode(data);
        Path slot = root.resolve(slotId);
        Files.createDirectories(slot);
        Snapshot current = readLatest(slot);
        if (current != null && !current.backup) {
            replaceAtomically(slot.resolve(BACKUP_FILE), current.bytes);
        }
        replaceAtomically(slot.resolve(SAVE_FILE), bytes);
    }

    private Snapshot readLatest(Path slot) throws IOException {
        Exception primaryError = null;
        try {
            Snapshot current = readSnapshot(slot.resolve(SAVE_FILE), false);
            if (current != null) {
                return current;
            }
        } catch (SaveCodec.UnsupportedVersionException e) {
            throw e;
        } catch (IOException | JsonParseException e) {
            primaryError = e;
        }

        Snapshot backup;
        try {
            backup = readSnapshot(slot.resolve(BACKUP_FILE), true);
        } catch (SaveCodec.UnsupportedVersionException e) {
            throw e;
        } catch (IOException | JsonParseException e) {
            if (primaryError != null) {
                e.addSuppressed(primaryError);
            }
            throw new IOException("Cannot read save or backup in " + slot.getFileName(), e);
        }
        if (backup != null && primaryError != null) {
            Log.w(TAG, "Reading previous snapshot for " + slot.getFileName(), primaryError);
        }
        if (backup == null && primaryError != null) {
            throw new IOException("Cannot read save in " + slot.getFileName(), primaryError);
        }
        return backup;
    }

    private Snapshot readSnapshot(Path path, boolean backup) throws IOException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (NoSuchFileException e) {
            return null;
        }
        return new Snapshot(bytes, codec.decode(bytes), backup);
    }

    private static void replaceAtomically(Path destination, byte[] bytes) throws IOException {
        Path pending = Files.createTempFile(destination.getParent(), "save-", ".tmp");
        try {
            try (FileOutputStream stream = new FileOutputStream(pending.toFile())) {
                stream.write(bytes);
                stream.getFD().sync();
            }
            Files.move(pending, destination, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private static final class Snapshot {
        final byte[] bytes;
        final Character.SaveData data;
        final boolean backup;

        Snapshot(byte[] bytes, Character.SaveData data, boolean backup) {
            this.bytes = bytes;
            this.data = data;
            this.backup = backup;
        }
    }
}
