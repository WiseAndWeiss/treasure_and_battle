package com.example.treasure_and_battle.ui;

import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.affix.BaseAffix;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.affix.EquipAffixManager;
import com.example.treasure_and_battle.manager.item.EquipmentManager;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.manager.item.ItemManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.profession.ProfessionType;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class NeutralEventLifecycleTest {
    private Character character;

    @Before
    public void startCharacter() {
        character = new Character(1, "探险者", ProfessionType.WARRIOR, RuntimeEnvironment.getApplication());
        PlayerCharacterHolder.restoreFrom(character);
    }

    @After
    public void clearCharacter() {
        PlayerCharacterHolder.clear();
    }

    @Test
    public void cavePreviewSurvivesRecreationAndLeavingCostsNothing() {
        character.setCurrentHp(100);
        try (ActivityController<NeutralEventActivity> controller = open("cave_treasure")) {
            String preview = action(controller.get(), 0).getText().toString();
            assertTrue(preview.contains("-10点生命"));
            assertUnchangedCaveEntrance(100);

            controller.recreate();
            assertEquals(preview, action(controller.get(), 0).getText().toString());
            assertUnchangedCaveEntrance(100);
            assertTrue(action(controller.get(), 1).performClick());
            assertUnchangedCaveEntrance(100);
        }
    }

    @Test
    public void confirmedCaveStepAddsOneRewardAndDeductsHpOnlyOnce() {
        character.setCurrentHp(100);
        try (ActivityController<NeutralEventActivity> controller = open("cave_treasure")) {
            TextView firstStep = action(controller.get(), 0);
            assertTrue(firstStep.performClick());
            assertEquals(90, character.getCurrentHp());
            assertEquals(1, InventoryManager.countOccupied(character.getBagItems()));

            // A stale event closure must not settle the prior step again.
            firstStep.performClick();
            String secondPreview = action(controller.get(), 0).getText().toString();
            controller.recreate();
            assertEquals(secondPreview, action(controller.get(), 0).getText().toString());
            assertEquals(90, character.getCurrentHp());
            assertEquals(1, InventoryManager.countOccupied(character.getBagItems()));
        }
    }

    @Test
    public void caveStepWithFullBagDoesNotDeductHp() {
        character.setCurrentHp(100);
        ItemManager items = ItemManager.getInstance(RuntimeEnvironment.getApplication());
        for (int slot = 0; slot < character.getBagItems().size(); slot++) {
            character.getBagItems().set(slot, items.createMaterial("slime_gel_common"));
        }
        assertEquals(InventoryManager.BAG_SLOTS, InventoryManager.countOccupied(character.getBagItems()));

        try (ActivityController<NeutralEventActivity> controller = open("cave_treasure")) {
            assertTrue(action(controller.get(), 0).performClick());
            assertTrue(result(controller.get()).contains("背包空间不足"));
            assertEquals(100, character.getCurrentHp());
            assertEquals(InventoryManager.BAG_SLOTS, InventoryManager.countOccupied(character.getBagItems()));
        }
    }

    @Test
    public void settledRestIsRestoredWithoutReopeningItsActions() {
        character.setCurrentHp(1);
        try (ActivityController<NeutralEventActivity> controller = open("rest")) {
            TextView rest = action(controller.get(), 0);
            assertTrue(rest.performClick());
            int healedHp = character.getCurrentHp();
            assertTrue(healedHp > 1);
            String outcome = result(controller.get());
            rest.performClick();
            assertEquals(healedHp, character.getCurrentHp());

            controller.recreate();
            assertEquals(outcome, result(controller.get()));
            assertEquals(View.GONE, actionArea(controller.get()).getVisibility());
            assertEquals(healedHp, character.getCurrentHp());
        }
    }

    @Test
    public void emptyReforgeShowsNoEligibleEquipmentAndDoesNotInventItems() {
        try (ActivityController<NeutralEventActivity> controller = open("equipment_reforge")) {
            assertTrue(action(controller.get(), 0).performClick());
            assertTrue(result(controller.get()).contains("没有可重炼的装备"));
            assertTrue(InventoryManager.isEmpty(character.getBagItems()));
        }
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void reforgePreviewSurvivesRecreationAndCanBeCancelledWithoutMutation() {
        EquipmentManager equipment = EquipmentManager.getInstance(RuntimeEnvironment.getApplication());
        EquipItem item = equipment.generateEquip(1001, 1, Rarity.RARE);
        assertNotNull(item);
        if (item.getAffixes().isEmpty()) {
            item.getAffixes().add(EquipAffixManager.getInstance(RuntimeEnvironment.getApplication())
                    .generateSingleAffixForEquipment(item));
        }
        BaseAffix original = item.getAffixes().get(0);
        assertNotNull(original);
        character.getBagItems().set(0, item);

        try (ActivityController<NeutralEventActivity> controller = open("equipment_reforge")) {
            assertTrue(action(controller.get(), 0).performClick());
            Dialog grid = ShadowDialog.getLatestDialog();
            RecyclerView items = grid.findViewById(R.id.rv_equip_grid);
            items.layout(0, 0, 480, 480);
            items.getViewTreeObserver().dispatchOnPreDraw();
            RecyclerView.Adapter adapter = items.getAdapter();
            assertNotNull(adapter);
            RecyclerView.ViewHolder cell = adapter.createViewHolder(items, adapter.getItemViewType(0));
            adapter.bindViewHolder(cell, 0);
            assertTrue(cell.itemView.performClick());

            Dialog preview = ShadowDialog.getLatestDialog();
            LinearLayout rows = preview.findViewById(R.id.ll_affix_list);
            assertTrue(rows.getChildAt(0).performClick());
            assertTrue(preview.findViewById(R.id.btn_reforge_action).performClick());
            assertEquals("确定", ((TextView) preview.findViewById(R.id.btn_reforge_action)).getText().toString());
            assertSame(original, item.getAffixes().get(0));

            controller.recreate();
            Dialog restored = ShadowDialog.getLatestDialog();
            assertNotSame(preview, restored);
            assertEquals("确定", ((TextView) restored.findViewById(R.id.btn_reforge_action)).getText().toString());
            assertTrue(restored.findViewById(R.id.btn_reforge_cancel).performClick());
            assertSame(original, item.getAffixes().get(0));
            assertTrue(result(controller.get()).contains("保留了原有词条"));
        }
    }

    private void assertUnchangedCaveEntrance(int hp) {
        assertTrue(InventoryManager.isEmpty(character.getBagItems()));
        assertEquals(hp, character.getCurrentHp());
        assertEquals(0, character.getGold());
    }

    private static ActivityController<NeutralEventActivity> open(String eventKey) {
        Intent launch = new Intent(RuntimeEnvironment.getApplication(), NeutralEventActivity.class)
                .putExtra("event_key", eventKey);
        return Robolectric.buildActivity(NeutralEventActivity.class, launch).setup();
    }

    private static LinearLayout actionArea(NeutralEventActivity activity) {
        return activity.findViewById(R.id.ll_action_area);
    }

    private static TextView action(NeutralEventActivity activity, int index) {
        return (TextView) actionArea(activity).getChildAt(index);
    }

    private static String result(NeutralEventActivity activity) {
        TextView result = activity.findViewById(R.id.tv_result);
        return result.getText().toString();
    }
}
