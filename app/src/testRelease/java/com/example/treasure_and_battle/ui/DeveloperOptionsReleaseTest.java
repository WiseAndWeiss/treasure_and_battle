package com.example.treasure_and_battle.ui;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class DeveloperOptionsReleaseTest {
    @Test
    public void releaseIgnoresOldDebugPreferencesAndDemoExtras() {
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences prefs = context.getSharedPreferences("GameSettings", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("debugMode", true).commit();
        Bundle arguments = new Bundle();
        arguments.putBoolean("developer_demo", true);

        assertFalse(DeveloperOptions.hasTools());
        assertFalse(DeveloperOptions.mapToolsEnabled(prefs));
        assertNull(DeveloperOptions.characterForDemo(context, arguments));
        assertEquals(0, context.getResources().getIdentifier("btn_dev_seed_items", "id", context.getPackageName()));
    }
}
