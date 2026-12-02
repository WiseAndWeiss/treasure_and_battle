package com.example.treasure_and_battle.item;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.manager.item.ItemManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.equip.EquipSlot;
import com.example.treasure_and_battle.model.item.gem.GemItem;
import com.example.treasure_and_battle.model.item.material.MaterialItem;
import com.example.treasure_and_battle.model.profession.ProfessionType;
import com.example.treasure_and_battle.utils.AttributeUtils;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class InventoryTransactionTest {
    private Character character;
    private List<Item> bag;

    @Before
    public void setUp() {
        character = new Character(1, "Hero", ProfessionType.WARRIOR, RuntimeEnvironment.getApplication());
        bag = character.getBagItems();
    }

    @Test
    public void failedInsertPreservesMatchingStackAndIncomingQuantity() {
        fillBag();
        MaterialItem existing = material("ore", 98);
        MaterialItem incoming = material("ore", 2);
        bag.set(0, existing);

        assertFalse(InventoryManager.addItem(bag, incoming));
        assertSame(existing, bag.get(0));
        assertEquals(98, existing.getCount());
        assertEquals(2, incoming.getCount());
    }

    @Test
    public void successfulInsertFillsMatchingStackAndUsesFirstEmptySlot() {
        MaterialItem existing = material("ore", 98);
        MaterialItem incoming = material("ore", 3);
        bag.set(5, existing);

        assertTrue(InventoryManager.addItem(bag, incoming));
        assertEquals(99, existing.getCount());
        assertSame(incoming, bag.get(0));
        assertEquals(2, incoming.getCount());
    }

    @Test
    public void sameInstanceCannotBeInsertedTwice() {
        Item existing = material("ore", 2);
        bag.set(0, existing);
        assertFalse(InventoryManager.addItem(bag, existing));
        assertEquals(2, existing.getCount());
        assertNull(bag.get(1));
    }

    @Test
    public void manaCrystalRestoresManaAndConsumesItsSlotOutsideCombat() {
        ConsumableItem crystal = ItemManager.getInstance(RuntimeEnvironment.getApplication())
                .createConsumable("crystal_mana");
        assertNotNull(crystal);
        bag.set(0, crystal);
        character.setCurrentMp(1);

        assertTrue(InventoryManager.useConsumable(character, bag, crystal, RuntimeEnvironment.getApplication()));
        assertEquals(AttributeUtils.calculateCharacterAttributes(character).maxMp, character.getCurrentMp());
        assertNull(bag.get(0));
        assertFalse(InventoryManager.useConsumable(character, bag, crystal, RuntimeEnvironment.getApplication()));
    }

    @Test
    public void invalidLaterEffectDoesNotHealOrConsumeOutsideCombat() {
        ConsumableItem.Effect heal = new ConsumableItem.Effect(ConsumableItem.EffectType.HEAL_HP);
        heal.value = 10;
        ConsumableItem item = new ConsumableItem("invalid", "Invalid", Rarity.COMMON, 5,
                5, true, true, Arrays.asList(heal, null), "");
        bag.set(0, item);
        character.setCurrentHp(4);

        assertFalse(InventoryManager.useConsumable(character, bag, item, RuntimeEnvironment.getApplication()));
        assertEquals(4, character.getCurrentHp());
        assertSame(item, bag.get(0));
    }

    @Test
    public void emptyingSlotPreservesLastSlotAndCapacity() {
        ConsumableItem drill = drill(1);
        Item lastSlot = material("last", 1);
        bag.set(4, drill);
        bag.set(124, lastSlot);

        assertTrue(InventoryManager.consumeDiamondDrill(character));
        assertFalse(InventoryManager.consumeDiamondDrill(character));
        assertNull(bag.get(4));
        assertSame(lastSlot, bag.get(124));
        assertEquals(InventoryManager.BAG_SLOTS, bag.size());
    }

    @Test
    public void fullBagLeavesWeaponAndRingEquipped() {
        fillBag();
        EquipItem weapon = equipment("sword", EquipSlot.WEAPON);
        EquipItem ring = equipment("ring", EquipSlot.RING);
        character.equip(weapon);
        character.equipRing(ring, false);

        assertFalse(InventoryManager.unequipFromCharacter(character, bag, EquipSlot.WEAPON, false));
        assertFalse(InventoryManager.unequipFromCharacter(character, bag, EquipSlot.RING, false));
        assertSame(weapon, character.getEquippedItem(EquipSlot.WEAPON));
        assertSame(ring, character.getRightRing());
    }

    @Test
    public void dragUnequipUsesChosenSlotAndRejectsAnOccupiedTarget() {
        EquipItem weapon = equipment("sword", EquipSlot.WEAPON);
        character.equip(weapon);
        Item other = material("ore", 1);
        bag.set(8, other);

        assertFalse(InventoryManager.unequipToSlot(character, bag, EquipSlot.WEAPON, false, 8));
        assertSame(other, bag.get(8));
        assertSame(weapon, character.getEquippedItem(EquipSlot.WEAPON));
        assertTrue(InventoryManager.unequipToSlot(character, bag, EquipSlot.WEAPON, false, 9));
        assertSame(weapon, bag.get(9));
        assertNull(character.getEquippedItem(EquipSlot.WEAPON));
    }

    @Test
    public void equipUsesIdentityAndChecksSlotCompatibility() {
        EquipItem first = equipment("same-template", EquipSlot.WEAPON);
        EquipItem second = equipment("same-template", EquipSlot.WEAPON);
        bag.set(0, first);
        bag.set(1, second);

        assertFalse(InventoryManager.autoEquipToCharacter(character, bag, 0, second));
        assertNull(InventoryManager.equipToCharacter(character, bag, 1, EquipSlot.CHEST, false));
        assertSame(second, bag.get(1));
        assertTrue(InventoryManager.autoEquipToCharacter(character, bag, 1, second));
        assertSame(first, bag.get(0));
        assertNull(bag.get(1));
        assertSame(second, character.getEquippedItem(EquipSlot.WEAPON));
    }

    @Test
    public void ringEquippingFillsBothSidesThenReplacesOnlyTheLeftRing() {
        EquipItem first = equipment("first", EquipSlot.RING);
        EquipItem second = equipment("second", EquipSlot.RING);
        EquipItem third = equipment("third", EquipSlot.RING);
        bag.set(0, first);
        bag.set(1, second);
        bag.set(2, third);

        assertTrue(InventoryManager.autoEquipToCharacter(character, bag, 0, first));
        assertTrue(InventoryManager.autoEquipToCharacter(character, bag, 1, second));
        assertTrue(InventoryManager.autoEquipToCharacter(character, bag, 2, third));
        assertSame(third, character.getLeftRing());
        assertSame(second, character.getRightRing());
        assertSame(first, bag.get(2));
    }

    @Test
    public void socketingSeparatesOneGemFromTheStack() {
        EquipItem weapon = equipment("sword", EquipSlot.WEAPON);
        GemItem ruby = ruby();
        ruby.setCount(5);
        bag.set(0, weapon);
        bag.set(1, ruby);

        assertFalse(InventoryManager.socketGemToEquip(character, bag, 2, ruby, weapon));
        assertTrue(InventoryManager.socketGemToEquip(character, bag, 1, ruby, weapon));
        GemItem socketed = weapon.getSocketedGems().get(0);
        assertEquals(4, ruby.getCount());
        assertEquals(1, socketed.getCount());
        assertNotSame(ruby, socketed);
        assertFalse(InventoryManager.socketGemToEquip(character, bag, 1, ruby, weapon));
        assertEquals(4, ruby.getCount());
    }

    @Test
    public void unsocketRejectsMissingDrillAndFullBagWithMultiDrillStack() {
        EquipItem weapon = equipment("sword", EquipSlot.WEAPON);
        GemItem ruby = ruby();
        assertTrue(weapon.socketGem(ruby));
        character.equip(weapon);
        fillBag();

        assertNull(InventoryManager.unsocketGemFromEquip(character, bag, weapon, ruby));
        ConsumableItem drills = drill(2);
        bag.set(7, drills);
        assertNull(InventoryManager.unsocketGemFromEquip(character, bag, weapon, ruby));
        assertSame(ruby, weapon.getSocketedGems().get(0));
        assertEquals(2, drills.getCount());
    }

    @Test
    public void fullBagCanRecoverGemIntoSlotFreedByLastDrill() {
        EquipItem weapon = equipment("sword", EquipSlot.WEAPON);
        GemItem ruby = ruby();
        assertTrue(weapon.socketGem(ruby));
        character.equip(weapon);
        fillBag();
        bag.set(7, drill(1));
        Item tail = bag.get(124);

        assertSame(ruby, InventoryManager.unsocketGemFromEquip(character, bag, weapon, ruby));
        assertSame(ruby, bag.get(7));
        assertSame(tail, bag.get(124));
        assertTrue(weapon.getSocketedGems().isEmpty());
    }

    @Test
    public void fullBagCanRecoverGemIntoMatchingStack() {
        EquipItem weapon = equipment("sword", EquipSlot.WEAPON);
        GemItem ruby = ruby();
        GemItem existing = ruby();
        existing.setCount(3);
        assertTrue(weapon.socketGem(ruby));
        character.equip(weapon);
        fillBag();
        bag.set(7, drill(2));
        bag.set(8, existing);

        assertSame(ruby, InventoryManager.unsocketGemFromEquip(character, bag, weapon, ruby));
        assertEquals(1, bag.get(7).getCount());
        assertSame(existing, bag.get(8));
        assertEquals(4, existing.getCount());
    }

    @Test
    public void unsocketUsesSelectedGemAndNormalizesAnOlderSocketedStack() {
        EquipItem weapon = equipment("sword", EquipSlot.WEAPON);
        GemItem ruby = ruby();
        ruby.setCount(4);
        assertTrue(weapon.socketGem(ruby));
        character.equip(weapon);
        bag.set(7, drill(2));

        assertNull(InventoryManager.unsocketGemFromEquip(character, bag, weapon, ruby()));
        GemItem recovered = InventoryManager.unsocketGemFromEquip(character, bag, weapon, ruby);
        assertNotNull(recovered);
        assertEquals(1, recovered.getCount());
        assertSame(recovered, bag.get(0));
        assertEquals(1, bag.get(7).getCount());
    }

    private void fillBag() {
        for (int i = 0; i < bag.size(); i++) bag.set(i, material("slot-" + i, 1));
    }

    private static MaterialItem material(String id, int quantity) {
        MaterialItem item = new MaterialItem(id, id, Rarity.COMMON, 5, 99, "");
        item.setCount(quantity);
        return item;
    }

    private static EquipItem equipment(String id, EquipSlot slot) {
        return new EquipItem(id, id, Rarity.COMMON, 10, 1, slot);
    }

    private static GemItem ruby() {
        return new GemItem("ruby", "Ruby", Rarity.COMMON, 5, "ruby");
    }

    private static ConsumableItem drill(int quantity) {
        ConsumableItem item = new ConsumableItem("diamond_drill", "Drill", Rarity.COMMON, 1,
                99, false, false, null, "");
        item.setCount(quantity);
        return item;
    }
}
