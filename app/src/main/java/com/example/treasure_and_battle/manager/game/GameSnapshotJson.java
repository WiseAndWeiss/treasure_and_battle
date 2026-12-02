package com.example.treasure_and_battle.manager.game;

import com.example.treasure_and_battle.manager.affix.AffixTypeAdapterFactory;
import com.example.treasure_and_battle.manager.item.ItemTypeAdapterFactory;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/** JSON with the same stable item and affix types for saves and temporary gameplay snapshots. */
public final class GameSnapshotJson {
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapterFactory(new ItemTypeAdapterFactory())
            .registerTypeAdapterFactory(new AffixTypeAdapterFactory())
            .create();

    private GameSnapshotJson() {}

    public static Gson gson() {
        return GSON;
    }
}
