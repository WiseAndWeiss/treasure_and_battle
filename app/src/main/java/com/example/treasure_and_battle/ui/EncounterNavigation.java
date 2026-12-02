package com.example.treasure_and_battle.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.EncounterRequest;

import java.util.ArrayList;

/** Explicit Activity payload, portable across configuration changes and process recreation. */
final class EncounterNavigation {
    private static final String ENCOUNTER = "encounter";
    private static final String TEMPLATES = "templates";
    private static final String LEVEL = "level";
    private static final String SURPRISE = "surprise";

    private EncounterNavigation() {}

    static Intent battleIntent(Context context, EncounterRequest request) {
        return write(new Intent(context, BattleActivity.class), request);
    }

    static Intent write(Intent intent, EncounterRequest request) {
        Bundle payload = new Bundle();
        payload.putIntegerArrayList(TEMPLATES, new ArrayList<>(request.templateIds()));
        payload.putInt(LEVEL, request.scalingLevel());
        payload.putString(SURPRISE, request.surprise().name());
        return intent.putExtra(ENCOUNTER, payload);
    }

    static EncounterRequest read(Intent intent) {
        if (intent == null) return null;
        Bundle payload = intent.getBundleExtra(ENCOUNTER);
        if (payload == null) return null;
        ArrayList<Integer> ids = payload.getIntegerArrayList(TEMPLATES);
        String surprise = payload.getString(SURPRISE);
        if (ids == null || surprise == null) return null;
        try {
            return new EncounterRequest(ids, payload.getInt(LEVEL),
                    BattleContext.SurpriseDirection.valueOf(surprise));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
