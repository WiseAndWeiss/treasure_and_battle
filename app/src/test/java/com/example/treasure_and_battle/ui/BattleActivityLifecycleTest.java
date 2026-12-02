package com.example.treasure_and_battle.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import android.app.Application;
import android.content.Intent;

import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.EncounterRequest;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class BattleActivityLifecycleTest {
    @Test
    public void activityRecreationKeepsTheSameEncounter() {
        EncounterRequest request = EncounterRequest.single(1001, BattleContext.SurpriseDirection.MONSTER_SURPRISE);
        Intent launch = EncounterNavigation.battleIntent(RuntimeEnvironment.getApplication(), request);
        try (ActivityController<BattleActivity> controller =
                     Robolectric.buildActivity(BattleActivity.class, launch).setup()) {
            BattleActivity first = controller.get();
            BattleContext original = ReflectionHelpers.getField(first, "battleContext");
            assertEquals(BattleContext.SurpriseDirection.MONSTER_SURPRISE, original.surpriseAttacker);
            assertEquals(1, original.getAliveMonsters().size());
            assertEquals(1001, original.getAliveMonsters().get(0).getTemplateId());

            controller.recreate();

            BattleActivity recreated = controller.get();
            assertNotSame(first, recreated);
            assertSame(original, ReflectionHelpers.getField(recreated, "battleContext"));
        }
    }
}
