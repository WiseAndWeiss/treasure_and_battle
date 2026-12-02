package com.example.treasure_and_battle.ui;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.material.MaterialItem;
import com.example.treasure_and_battle.model.profession.ProfessionType;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class DeveloperOptionsDebugTest {
    @After
    public void clearCharacter() {
        PlayerCharacterHolder.clear();
    }

    @Test
    public void debugActionsUseOnlyTheSandboxAndDemoLaunchesSelectIt() {
        Context context = RuntimeEnvironment.getApplication();
        Character hero = new Character(1, "Saved hero", ProfessionType.WARRIOR, context);
        MaterialItem keepsake = new MaterialItem("keepsake", "Keepsake", Rarity.COMMON, 5, 99, "");
        hero.getBagItems().set(23, keepsake);
        PlayerCharacterHolder.restoreFrom(hero);
        Character demo = DebugCharacterGrants.character(context);
        int originalPoints = demo.getSkillPoints();

        assertTrue(DeveloperOptions.hasTools());
        DebugCharacterGrants.seedDemoItems(context);
        DebugCharacterGrants.grantSkillPoints(context, 20);
        assertFalse(InventoryManager.isEmpty(demo.getBagItems()));
        assertEquals(originalPoints + 20, demo.getSkillPoints());
        assertSame(keepsake, hero.getBagItems().get(23));
        assertEquals(1, InventoryManager.countOccupied(hero.getBagItems()));
        assertEquals(0, hero.getSkillPoints());
        assertSame(hero, PlayerCharacterHolder.get(context));

        assertNull(DeveloperOptions.characterForDemo(context, Bundle.EMPTY));
        Bundle arguments = new Bundle();
        arguments.putBoolean("developer_demo", true);
        assertSame(demo, DeveloperOptions.characterForDemo(context, arguments));
    }

    @Test
    public void actualDemoBattleUsesTheSandboxOwner() {
        Context context = RuntimeEnvironment.getApplication();
        Character hero = new Character(1, "Saved hero", ProfessionType.WARRIOR, context);
        PlayerCharacterHolder.restoreFrom(hero);
        Intent launch = new Intent(context, BattleActivity.class).putExtra("developer_demo", true);
        try (ActivityController<BattleActivity> controller =
                     Robolectric.buildActivity(BattleActivity.class, launch).setup()) {
            BattleContext battle = ReflectionHelpers.getField(controller.get(), "battleContext");
            assertSame(DebugCharacterGrants.character(context), battle.player.owner);
            assertSame(hero, PlayerCharacterHolder.get(context));
        }
    }
}
