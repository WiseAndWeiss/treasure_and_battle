package com.example.treasure_and_battle.ui;

import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.ItemType;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.equip.EquipSlot;
import com.example.treasure_and_battle.model.item.material.MaterialItem;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class InventoryGridTest {
    @Test
    public void filterAndClearOnlyChangeTheProjection() {
        List<Item> bag = InventoryManager.newBag();
        EquipItem ring = equipment("ring", EquipSlot.RING);
        EquipItem sword = equipment("sword", EquipSlot.WEAPON);
        Item material = new MaterialItem("ore", "Ore", Rarity.COMMON, 5, 99, "");
        bag.set(0, material);
        bag.set(44, sword);
        bag.set(100, ring);
        List<Item> before = new ArrayList<>(bag);

        InventoryGrid grid = new InventoryGrid();
        grid.bind(bag, Collections.singletonList(ItemType.EQUIPMENT), EquipSlot.RING);
        assertSame(ring, grid.itemAt(0));
        assertEquals(100, grid.slotAt(0));
        assertEquals(-1, grid.cellOf(sword));
        assertEquals(-1, grid.cellOf(material));
        assertEquals(before, bag);

        grid.bind(bag, null, null);
        assertSame(material, grid.itemAt(0));
        assertSame(sword, grid.itemAt(44));
        assertSame(ring, grid.itemAt(100));
        assertEquals(before, bag);
    }

    @Test
    public void filteredDragCanMoveToRealEmptySlotAndCannotOverwriteHiddenItem() {
        List<Item> bag = InventoryManager.newBag();
        EquipItem ring = equipment("ring", EquipSlot.RING);
        EquipItem sword = equipment("sword", EquipSlot.WEAPON);
        bag.set(0, sword);
        bag.set(124, ring);
        InventoryGrid grid = new InventoryGrid();
        grid.bind(bag, null, EquipSlot.RING);

        assertEquals(-1, grid.slotAt(124));
        assertFalse(grid.swap(0, ring, 124));
        int destination = grid.slotAt(1);
        assertEquals(1, destination);
        assertTrue(grid.swap(0, ring, 1));
        assertSame(sword, bag.get(0));
        assertSame(ring, bag.get(destination));
        assertNull(bag.get(124));
    }

    @Test
    public void crossPageDragRejectsAnItemThatHasMovedSinceTheDragStarted() {
        List<Item> bag = InventoryManager.newBag();
        EquipItem first = equipment("same-id", EquipSlot.RING);
        EquipItem replacement = equipment("same-id", EquipSlot.RING);
        bag.set(0, first);
        InventoryGrid grid = new InventoryGrid();
        grid.bind(bag, null, null);
        bag.set(0, replacement);

        assertFalse(grid.swap(InventoryGrid.cell(1, 0), first, InventoryGrid.cell(5, 24)));
        assertSame(replacement, bag.get(0));
        assertNull(bag.get(124));
        assertEquals(-1, InventoryGrid.cell(0, 0));
        assertEquals(-1, InventoryGrid.cell(5, 25));
    }

    private static EquipItem equipment(String id, EquipSlot slot) {
        return new EquipItem(id, id, Rarity.COMMON, 10, 1, slot);
    }
}
