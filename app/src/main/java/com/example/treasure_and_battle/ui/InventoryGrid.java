package com.example.treasure_and_battle.ui;

import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.ItemType;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.equip.EquipSlot;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Project filtered cells onto real slots. A blank caused by filtering is never a drop target. */
final class InventoryGrid {
    static final int PAGE_SIZE = 25;
    static final int PAGE_COUNT = InventoryManager.BAG_SLOTS / PAGE_SIZE;
    private static final int NO_SLOT = -1;

    private List<Item> bag = Collections.emptyList();
    private int[] slots = new int[0];

    static int cell(int page, int position) {
        return page < 1 || page > PAGE_COUNT || position < 0 || position >= PAGE_SIZE
                ? NO_SLOT : (page - 1) * PAGE_SIZE + position;
    }

    void bind(List<Item> bag, List<ItemType> types, EquipSlot equipmentSlot) {
        this.bag = bag;
        if (slots.length != bag.size()) slots = new int[bag.size()];
        boolean filterTypes = types != null && !types.isEmpty();
        if (equipmentSlot == null && !filterTypes) {
            for (int i = 0; i < slots.length; i++) slots[i] = i;
            return;
        }
        int next = 0;
        for (int i = 0; i < bag.size(); i++) {
            Item item = bag.get(i);
            if (item != null && (!filterTypes || types.contains(item.getType()))
                    && (equipmentSlot == null || item instanceof EquipItem
                    && ((EquipItem) item).getSlot() == equipmentSlot)) {
                slots[next++] = i;
            }
        }
        for (int i = 0; i < bag.size(); i++) {
            if (bag.get(i) == null) slots[next++] = i;
        }
        Arrays.fill(slots, next, slots.length, NO_SLOT);
    }

    int slotAt(int cell) {
        return cell < 0 || cell >= slots.length ? NO_SLOT : slots[cell];
    }

    Item itemAt(int cell) {
        int slot = slotAt(cell);
        return slot == NO_SLOT ? null : bag.get(slot);
    }

    int cellOf(Item expected) {
        if (expected == null) return NO_SLOT;
        for (int i = 0; i < slots.length; i++) {
            if (itemAt(i) == expected) return i;
        }
        return NO_SLOT;
    }

    /** Reordering is explicit and checks the dragged instance, since a slot may have changed. */
    boolean swap(int fromCell, Item expected, int toCell) {
        int from = slotAt(fromCell);
        int to = slotAt(toCell);
        if (expected == null || from == NO_SLOT || to == NO_SLOT || from == to || bag.get(from) != expected) {
            return false;
        }
        Collections.swap(bag, from, to);
        return true;
    }
}
