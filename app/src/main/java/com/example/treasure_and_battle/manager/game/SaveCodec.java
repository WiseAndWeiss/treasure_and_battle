package com.example.treasure_and_battle.manager.game;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.affix.AffixTypeAdapterFactory;
import com.example.treasure_and_battle.manager.item.ItemTypeAdapterFactory;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.nio.charset.StandardCharsets;

/** Decodes legacy version 1 saves and writes version 2 with stable polymorphic type IDs. */
final class SaveCodec {
    private static final int LEGACY_VERSION = 1;
    private static final int CURRENT_VERSION = 2;

    private final Gson gson = new GsonBuilder()
            .registerTypeAdapterFactory(new ItemTypeAdapterFactory())
            .registerTypeAdapterFactory(new AffixTypeAdapterFactory())
            .create();

    byte[] encode(Character.SaveData data) {
        validate(data);
        data.version = CURRENT_VERSION;
        return gson.toJson(data).getBytes(StandardCharsets.UTF_8);
    }

    Character.SaveData decode(byte[] bytes) {
        JsonObject root = gson.fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
        if (root == null) {
            throw new JsonParseException("Missing save document");
        }

        int version = readVersion(root.get("version"));
        if (version != LEGACY_VERSION && version != CURRENT_VERSION) {
            throw new UnsupportedVersionException(version);
        }

        Character.SaveData data = gson.fromJson(root, Character.SaveData.class);
        validate(data);
        return data;
    }

    private static int readVersion(JsonElement version) {
        if (version == null) {
            return LEGACY_VERSION;
        }
        if (!version.isJsonPrimitive() || !version.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException("Expected a numeric save version");
        }
        try {
            return version.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new JsonParseException("Expected an integer save version", e);
        }
    }

    private static void validate(Character.SaveData data) {
        Character.CharacterData character = data.character;
        if (character == null || character.name == null || character.level < 1
                || character.expToNextLevel < 1) {
            throw new JsonParseException("Missing or invalid character progression in save");
        }
    }

    /** Signals a recognized save document that should remain untouched for a future app version. */
    static final class UnsupportedVersionException extends JsonParseException {
        UnsupportedVersionException(int version) {
            super("Unsupported save version: " + version);
        }
    }
}
