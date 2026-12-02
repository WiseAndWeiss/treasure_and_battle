package com.example.treasure_and_battle.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.EncounterRequest;
import com.example.treasure_and_battle.manager.battle.BattleManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.material.MaterialItem;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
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

    @Test
    public void activeBackAsksBeforeApplyingDefeat() {
        try (ActivityController<BattleActivity> controller = openBattle()) {
            BattleActivity activity = controller.get();
            BattleContext battle = ReflectionHelpers.getField(activity, "battleContext");

            activity.getOnBackPressedDispatcher().onBackPressed();

            Dialog confirmation = assertAlert("强行退出");
            assertFalse(battle.isBattleEnded);
            confirmation.findViewById(R.id.btn_treasure_alert_negative).performClick();
            assertFalse(activity.isFinishing());
            assertFalse(battle.isBattleEnded);
        }
    }

    @Test
    public void terminalBackFinishesWithoutRedispatch() {
        try (ActivityController<BattleActivity> controller = openBattle()) {
            BattleActivity activity = controller.get();
            BattleContext battle = ReflectionHelpers.getField(activity, "battleContext");
            battle.finish(BattleContext.BattleResult.ESCAPED);

            activity.getOnBackPressedDispatcher().onBackPressed();

            assertTrue(activity.isFinishing());
            assertEquals(BattleContext.BattleResult.ESCAPED, battle.battleResult);
        }
    }

    @Test
    public void lootDialogBackRequiresConfirmationBeforeDiscardingLoot() {
        try (ActivityController<BattleActivity> controller = openBattle()) {
            BattleActivity activity = controller.get();
            BattleContext battle = ReflectionHelpers.getField(activity, "battleContext");
            battle.finish(BattleContext.BattleResult.VICTORY);
            BattleManager.getInstance(activity).settleBattleResult(battle);
            battle.pendingLoot.clear();
            battle.pendingLoot.add(new MaterialItem("loot", "战利品", Rarity.COMMON, 5, 99, ""));

            // Arriving at a terminal result still presents the loot before exit.
            activity.getOnBackPressedDispatcher().onBackPressed();
            AlertDialog loot = ReflectionHelpers.getField(activity, "lootDialog");
            assertNotNull(loot);
            assertTrue(loot.isShowing());

            loot.getOnBackPressedDispatcher().onBackPressed();
            assertAlert("未领取掉落物").findViewById(R.id.btn_treasure_alert_negative).performClick();
            assertFalse(activity.isFinishing());
            assertTrue(loot.isShowing());
            assertEquals(1, battle.pendingLoot.size());

            loot.getOnBackPressedDispatcher().onBackPressed();
            assertAlert("未领取掉落物").findViewById(R.id.btn_treasure_alert_positive).performClick();
            assertTrue(activity.isFinishing());
        }
    }

    private static ActivityController<BattleActivity> openBattle() {
        EncounterRequest request = EncounterRequest.single(1001, BattleContext.SurpriseDirection.NONE);
        Intent launch = EncounterNavigation.battleIntent(RuntimeEnvironment.getApplication(), request);
        return Robolectric.buildActivity(BattleActivity.class, launch).setup();
    }

    private static Dialog assertAlert(String title) {
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        TextView titleView = dialog.findViewById(R.id.tv_treasure_alert_title);
        assertNotNull(titleView);
        assertEquals(title, titleView.getText().toString());
        return dialog;
    }

}
