package com.example.treasure_and_battle.ui;

import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import android.app.Application;

import com.example.treasure_and_battle.battle.BattleContext;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class BattleActivityLifecycleTest {
    @Test
    public void activityRecreationKeepsTheSameEncounter() {
        try (ActivityController<BattleActivity> controller = Robolectric.buildActivity(BattleActivity.class).setup()) {
            BattleActivity first = controller.get();
            BattleContext original = ReflectionHelpers.getField(first, "battleContext");

            controller.recreate();

            BattleActivity recreated = controller.get();
            assertNotSame(first, recreated);
            assertSame(original, ReflectionHelpers.getField(recreated, "battleContext"));
        }
    }
}
