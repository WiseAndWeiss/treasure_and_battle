package com.example.treasure_and_battle.event;

import com.example.treasure_and_battle.affix.BaseAffix;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.manager.item.ItemManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.equip.EquipSlot;
import com.example.treasure_and_battle.model.profession.ProfessionType;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class NeutralEventSettlementTest {
    @Test
    public void travelerConsumesOneFromTheSelectedStackAndPaysOnce() {
        Character character = character();
        ConsumableItem potion = potionStack();
        character.getBagItems().set(0, potion);
        NeutralEventResolver.TravelerRequestResult request = NeutralEventResolver.buildTravelerRequest(character);

        NeutralEventResolver.TravelerRewardResult first = NeutralEventResolver.resolveTravelerReward(character, request);
        assertTrue(first.success);
        assertSame(potion, character.getBagItems().get(0));
        assertEquals(9, potion.getCount());
        assertEquals(first.goldReward, character.getGold());
        assertTrue(first.goldReward > 0);

        assertFalse(NeutralEventResolver.resolveTravelerReward(character, request).success);
        assertEquals(9, potion.getCount());
        assertEquals(first.goldReward, character.getGold());
    }

    @Test
    public void travelerRejectsAReplacementInstanceWithTheSameItemId() {
        Character character = character();
        ConsumableItem old = potionStack();
        character.getBagItems().set(0, old);
        NeutralEventResolver.TravelerRequestResult request = NeutralEventResolver.buildTravelerRequest(character);
        ConsumableItem replacement = potionStack();
        character.getBagItems().set(0, replacement);

        assertFalse(NeutralEventResolver.resolveTravelerReward(character, request).success);
        assertEquals(0, character.getGold());
        assertSame(replacement, character.getBagItems().get(0));
        assertEquals(10, replacement.getCount());
    }

    @Test
    public void reforgeDraftOnlyAppliesOnConfirmationAndCannotBeReplayed() {
        BaseAffix original = mock(BaseAffix.class);
        BaseAffix replacement = mock(BaseAffix.class);
        EquipItem equipment = equipmentWith(original);
        List<Item> bag = InventoryManager.newBag();
        bag.set(0, equipment);

        ReforgeDraft cancelled = ReforgeDraft.roll(bag, equipment, 0, ignored -> replacement);
        assertNotNull(cancelled);
        assertSame(replacement, cancelled.previewAffixes().get(0));
        assertSame(original, equipment.getAffixes().get(0));

        ReforgeDraft accepted = ReforgeDraft.roll(bag, equipment, 0, ignored -> replacement);
        assertTrue(accepted.confirm(bag));
        assertSame(replacement, equipment.getAffixes().get(0));
        assertFalse(accepted.confirm(bag));
    }

    @Test
    public void reforgeFactoryFailureAndStaleSelectionLeaveEquipmentUnchanged() {
        BaseAffix original = mock(BaseAffix.class);
        EquipItem equipment = equipmentWith(original);
        List<Item> bag = InventoryManager.newBag();
        bag.set(0, equipment);
        assertNull(ReforgeDraft.roll(bag, equipment, 0, ignored -> null));
        assertSame(original, equipment.getAffixes().get(0));

        ReforgeDraft draft = ReforgeDraft.roll(bag, equipment, 0, ignored -> mock(BaseAffix.class));
        bag.set(1, equipment);
        bag.set(0, null);
        assertFalse(draft.confirm(bag));
        assertSame(original, equipment.getAffixes().get(0));
    }

    private static Character character() {
        return new Character(1, "探险者", ProfessionType.WARRIOR, RuntimeEnvironment.getApplication());
    }

    private static ConsumableItem potionStack() {
        ConsumableItem potion = ItemManager.getInstance(RuntimeEnvironment.getApplication()).createConsumable("potion_hp_small");
        potion.setCount(10);
        return potion;
    }

    private static EquipItem equipmentWith(BaseAffix affix) {
        EquipItem equipment = new EquipItem("sword", "长剑", Rarity.COMMON, 10, 1, EquipSlot.WEAPON);
        equipment.getAffixes().add(affix);
        return equipment;
    }
}
