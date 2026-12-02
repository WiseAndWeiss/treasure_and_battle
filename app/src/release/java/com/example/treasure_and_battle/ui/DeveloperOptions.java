package com.example.treasure_and_battle.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;

import com.example.treasure_and_battle.character.Character;

/** Release builds have no developer UI or sandbox actions. */
final class DeveloperOptions {
    private DeveloperOptions() {}

    static boolean hasTools() { return false; }
    static boolean mapToolsEnabled(SharedPreferences preferences) { return false; }
    static void bind(SettingsFragment fragment, View view, SharedPreferences preferences) {}

    @Nullable
    static Character characterForDemo(Context context, @Nullable Bundle arguments) {
        return null;
    }
}
