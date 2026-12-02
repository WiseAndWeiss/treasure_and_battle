package com.example.treasure_and_battle.manager.item;

import android.content.Context;

import androidx.annotation.Nullable;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.equip.EquipSlot;
import com.example.treasure_and_battle.model.item.gem.GemItem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class InventoryManager {

    public static final int BAG_SLOTS = 125;
    private static final String DIAMOND_DRILL = "diamond_drill";

    private InventoryManager() {}

    public static void initBag(List<Item> bag) {
        if (bag.size() == BAG_SLOTS) {
            clearAll(bag);
            return;
        }
        bag.clear();
        for (int i = 0; i < BAG_SLOTS; i++) {
            bag.add(null);
        }
    }

    /** A character's bag keeps stable indices, including for empty slots. */
    public static List<Item> newBag() {
        return Arrays.asList(new Item[BAG_SLOTS]);
    }

    /** Adds the entire stack or leaves the existing slots and incoming item untouched. */
    public static boolean addItem(List<Item> bag, Item newItem) {
        Insertion insertion = planInsertion(bag, Collections.singletonList(newItem));
        if (insertion == null) return false;
        insertion.commit();
        return true;
    }

    static int capacityFor(List<Item> bag, Item sample, int limit) {
        long capacity = 0;
        for (Item item : bag) {
            if (item == null) {
                capacity += sample.getMaxStack();
            } else if (canCombine(item, sample)) {
                capacity += Math.max(0, item.getMaxStack() - item.getCount());
            }
            if (capacity >= limit) return limit;
        }
        return (int) capacity;
    }

    private static boolean canCombine(Item existing, Item incoming) {
        return existing.canStack() && incoming.canStack()
                && existing.getType() == incoming.getType()
                && Objects.equals(existing.getId(), incoming.getId());
    }

    @Nullable
    static Insertion planInsertion(List<Item> bag, List<? extends Item> items) {
        Insertion insertion = new Insertion(bag);
        Set<Item> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.addAll(bag);
        for (Item item : items) {
            if (item == null || item.getCount() <= 0 || item.getCount() > item.getMaxStack()
                    || !seen.add(item) || !insertion.place(item)) return null;
        }
        return insertion;
    }

    /** Slot/count changes are staged on the game thread before an inventory or trade commit. */
    static final class Insertion {
        private final List<Item> bag;
        private final Item[] slots;
        private final int[] counts;

        private Insertion(List<Item> bag) {
            this.bag = bag;
            slots = bag.toArray(new Item[0]);
            counts = new int[slots.length];
            for (int slot = 0; slot < slots.length; slot++) {
                if (slots[slot] != null) counts[slot] = slots[slot].getCount();
            }
        }

        private boolean place(Item incoming) {
            int remaining = incoming.getCount();
            int empty = -1;
            for (int slot = 0; slot < slots.length; slot++) {
                Item current = slots[slot];
                if (current == null) {
                    if (empty < 0) empty = slot;
                } else if (canCombine(current, incoming)) {
                    int moved = Math.min(remaining, Math.max(0, current.getMaxStack() - counts[slot]));
                    counts[slot] += moved;
                    remaining -= moved;
                    if (remaining == 0) return true;
                }
            }
            if (empty < 0) return false;
            slots[empty] = incoming;
            counts[empty] = remaining;
            return true;
        }

        void commit() {
            for (int slot = 0; slot < slots.length; slot++) {
                Item item = slots[slot];
                if (item != null && item.getCount() != counts[slot]) item.setCount(counts[slot]);
                if (bag.get(slot) != item) bag.set(slot, item);
            }
        }
    }

    public static void removeItem(List<Item> bag, Item item) {
        if (item == null) {
            return;
        }
        for (int i = 0; i < bag.size(); i++) {
            if (bag.get(i) == item) {
                bag.set(i, null);
                return;
            }
        }
    }

    public static List<ConsumableItem> getBattleUsableConsumables(List<Item> bag) {
        List<ConsumableItem> result = new ArrayList<>();
        for (Item item : bag) {
            if (item instanceof ConsumableItem) {
                ConsumableItem c = (ConsumableItem) item;
                if (c.isUsableInBattle() && c.getCount() > 0) {
                    result.add(c);
                }
            }
        }
        return result;
    }

    public static boolean consumeOne(List<Item> bag, String consumableId) {
        if (consumableId == null || consumableId.isEmpty()) return false;
        for (int i = 0; i < bag.size(); i++) {
            Item item = bag.get(i);
            if (item instanceof ConsumableItem && consumableId.equals(item.getId()) && item.getCount() > 0) {
                return removeQuantity(bag, i, item, 1);
            }
        }
        return false;
    }

    /** Debits exactly the selected instance, rejecting a stale slot or an invalid quantity. */
    public static boolean removeQuantity(List<Item> bag, int index, Item expected, int quantity) {
        if (index < 0 || index >= bag.size() || expected == null || bag.get(index) != expected
                || quantity <= 0 || quantity > expected.getCount()) return false;
        if (expected.getCount() == quantity) {
            bag.set(index, null);
        } else {
            expected.setCount(expected.getCount() - quantity);
        }
        return true;
    }

    public static boolean isEmpty(List<Item> bag) {
        for (Item item : bag) {
            if (item != null) {
                return false;
            }
        }
        return true;
    }

    public static int countOccupied(List<Item> bag) {
        int n = 0;
        for (Item item : bag) {
            if (item != null) {
                n++;
            }
        }
        return n;
    }

    public static void clearAll(List<Item> bag) {
        for (int i = 0; i < bag.size(); i++) {
            bag.set(i, null);
        }
    }

    /**
     * 将可堆叠且 id 相同的物品合并到靠前格子里。
     *
     * @return 是否发生过合并
     */
    public static boolean autoStackInPlace(List<Item> bag) {
        if (bag == null || bag.isEmpty()) return false;
        boolean changed = false;
        for (int i = 0; i < bag.size(); i++) {
            Item destination = bag.get(i);
            if (destination == null || !destination.canStack() || destination.getCount() >= destination.getMaxStack()) {
                continue;
            }
            for (int j = i + 1; j < bag.size(); j++) {
                Item source = bag.get(j);
                if (source == null || !canCombine(destination, source)) continue;
                int moved = Math.min(destination.getMaxStack() - destination.getCount(), source.getCount());
                if (moved <= 0) continue;
                destination.setCount(destination.getCount() + moved);
                removeQuantity(bag, j, source, moved);
                changed = true;
                if (destination.getCount() == destination.getMaxStack()) break;
            }
        }
        return changed;
    }

    /** 非空物品前移，尾部补空位 */
    public static void compactForward(List<Item> bag) {
        if (bag == null || bag.isEmpty()) {
            return;
        }
        List<Item> nonEmpty = new ArrayList<>();
        for (Item item : bag) {
            if (item != null) {
                nonEmpty.add(item);
            }
        }
        int write = 0;
        for (Item item : nonEmpty) {
            bag.set(write++, item);
        }
        while (write < bag.size()) {
            bag.set(write++, null);
        }
    }

    /** 先堆叠同类可堆叠物品，再向前紧凑 */
    public static void organizeBag(List<Item> bag) {
        autoStackInPlace(bag);
        compactForward(bag);
    }

    // ====================== 背包物品查询/操作 ======================

    /**
     * 在背包中按物品 ID 查找首个匹配的索引。
     *
     * @return 匹配索引，未找到返回 -1
     */
    public static int findItemIndex(List<Item> bag, String itemId) {
        if (itemId == null) return -1;
        for (int i = 0; i < bag.size(); i++) {
            Item existing = bag.get(i);
            if (existing != null && itemId.equals(existing.getId())) {
                return i;
            }
        }
        return -1;
    }

    /** 找到第一个空格子索引 */
    public static int findEmptySlot(List<Item> bag) {
        for (int i = 0; i < bag.size(); i++) {
            if (bag.get(i) == null) return i;
        }
        return -1;
    }

    /** 将物品放入第一个空格（不堆叠），返回是否成功 */
    public static boolean putItemIntoEmptySlot(List<Item> bag, Item item) {
        if (item == null) return false;
        int idx = findEmptySlot(bag);
        if (idx >= 0) {
            bag.set(idx, item);
            return true;
        }
        return false;
    }

    /** 丢弃指定索引的物品（置 null） */
    public static void discardAt(List<Item> bag, int index) {
        if (index >= 0 && index < bag.size()) {
            bag.set(index, null);
        }
    }

    /**
     * 按装备槽位筛选并前移匹配物品（原地重排）。
     * 匹配指定槽位的 EquipItem 移到前面，其余物品后置。
     */
    public static void compactByEquipSlot(List<Item> bag, EquipSlot slot) {
        if (bag == null || slot == null) return;
        List<Item> matches = new ArrayList<>();
        List<Item> others = new ArrayList<>();
        for (Item item : bag) {
            if (item instanceof EquipItem && ((EquipItem) item).getSlot() == slot) {
                matches.add(item);
            } else {
                others.add(item);
            }
        }
        int writeIndex = 0;
        for (Item item : matches) {
            bag.set(writeIndex++, item);
        }
        for (Item item : others) {
            bag.set(writeIndex++, item);
        }
    }

    // ====================== 消耗品 / 特定物品查询与消耗 ======================

    /** 检查 Character 背包中是否存在指定 ID 的物品 */
    public static boolean hasItem(Character ch, String itemId) {
        if (ch == null || itemId == null) return false;
        List<Item> bag = ch.getBagItems();
        for (Item it : bag) {
            if (it != null && it.getCount() > 0 && itemId.equals(it.getId())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 从 Character 背包中消耗 1 个指定 ID 的物品。
     * 最后一个物品用空值清除，保留其余物品的槽位索引。
     *
     * @return 是否成功消耗
     */
    public static boolean consumeItem(Character ch, String itemId) {
        if (ch == null || itemId == null) return false;
        List<Item> bag = ch.getBagItems();
        for (int i = 0; i < bag.size(); i++) {
            Item it = bag.get(i);
            if (it != null && it.getCount() > 0 && itemId.equals(it.getId())) {
                return removeQuantity(bag, i, it, 1);
            }
        }
        return false;
    }

    /** 检查角色背包中是否有金刚钻 */
    public static boolean hasDiamondDrill(Character ch) {
        return hasItem(ch, DIAMOND_DRILL);
    }

    /** 从角色背包消耗 1 个金刚钻 */
    public static boolean consumeDiamondDrill(Character ch) {
        return consumeItem(ch, DIAMOND_DRILL);
    }

    /**
     * 使用消耗品（委托 {@link ConsumableManager#executeOutBattle}），
     * 使用成功后自动从背包扣除对应数量。
     *
     * @param ch    角色
     * @param bag   当前背包网格列表
     * @param item  消耗品实例
     * @return 是否使用成功
     */
    public static boolean useConsumable(Character ch, List<Item> bag, ConsumableItem item, Context context) {
        if (item == null || !item.isUsableOutBattle() || item.getCount() <= 0) return false;
        int index = bag.indexOf(item);
        return index >= 0 && ConsumableManager.executeOutBattle(ch, item, context)
                && removeQuantity(bag, index, item, 1);
    }

    // ====================== 装备管理 ======================

    /**
     * 判断装备类型与目标槽位是否兼容。
     */
    public static boolean canEquipToSlot(EquipSlot itemSlot, EquipSlot targetSlot) {
        if (itemSlot == null || targetSlot == null) return false;
        return itemSlot == targetSlot;
    }

    /**
     * 将装备从背包装备到角色指定槽位，返回被换下的旧装备（可能为 null）。
     *
     * @param ch        角色
     * @param bag       背包网格列表
     * @param bagIndex  背包格子索引
     * @param slot      目标装备槽位
     * @param isLeftRing 仅当 slot==RING 时用于区分左右（true=左戒）
     * @return 被换下的旧装备
     */
    @Nullable
    public static EquipItem equipToCharacter(Character ch, List<Item> bag, int bagIndex,
                                             EquipSlot slot, boolean isLeftRing) {
        if (ch == null || bag == null || bagIndex < 0 || bagIndex >= bag.size()) return null;
        Item bagItem = bag.get(bagIndex);
        if (!(bagItem instanceof EquipItem)) return null;

        EquipItem newEquip = (EquipItem) bagItem;
        if (!canEquipToSlot(newEquip.getSlot(), slot)) return null;
        EquipItem oldEquip = slot == EquipSlot.RING ? ch.equipRing(newEquip, isLeftRing) : ch.equip(newEquip);
        bag.set(bagIndex, oldEquip);
        return oldEquip;
    }

    /** Moves an equipped item to the first free slot. A full bag leaves equipment unchanged. */
    public static boolean unequipFromCharacter(Character ch, List<Item> bag, EquipSlot slot, boolean isLeftRing) {
        return bag != null && unequipToSlot(ch, bag, slot, isLeftRing, findEmptySlot(bag));
    }

    /** Moves equipment to a specific free slot, as selected by a drag operation. */
    public static boolean unequipToSlot(Character ch, List<Item> bag, EquipSlot slot,
                                        boolean isLeftRing, int bagIndex) {
        if (ch == null || bag == null || slot == null || bagIndex < 0 || bagIndex >= bag.size()
                || bag.get(bagIndex) != null) return false;
        EquipItem removed = slot == EquipSlot.RING ? ch.unequipRing(isLeftRing) : ch.unequip(slot);
        if (removed == null) return false;
        bag.set(bagIndex, removed);
        return true;
    }

    /** Rings fill the left and then the right slot, replacing the left ring if both are occupied. */
    public static boolean autoEquipToCharacter(Character ch, List<Item> bag, int bagIndex, EquipItem equip) {
        if (ch == null || bag == null || equip == null || equip.getSlot() == null
                || bagIndex < 0 || bagIndex >= bag.size()
                || bag.get(bagIndex) != equip) return false;
        boolean leftRing = ch.getLeftRing() == null || ch.getRightRing() != null;
        equipToCharacter(ch, bag, bagIndex, equip.getSlot(), leftRing);
        return true;
    }

    /**
     * 从角色读取已装备物品，返回 slot→EquipItem 的映射。
     * Key 使用 EquipSlot.name() 作为标识；戒指额外使用 "RING_LEFT"/"RING_RIGHT"。
     */
    public static Map<String, EquipItem> getEquippedItemsMap(Character ch) {
        Map<String, EquipItem> map = new LinkedHashMap<>();
        if (ch == null) return map;
        for (EquipItem item : ch.getEquippedItems()) {
            if (item == null) continue;
            if (item.getSlot() == EquipSlot.RING) continue;
            map.put(item.getSlot().name(), item);
        }
        EquipItem leftRing = ch.getLeftRing();
        if (leftRing != null) map.put("RING_LEFT", leftRing);
        EquipItem rightRing = ch.getRightRing();
        if (rightRing != null) map.put("RING_RIGHT", rightRing);
        return map;
    }

    // ====================== 宝石管理 ======================

    /** Sockets one gem from the specified slot. The remaining stack owns a separate gem instance. */
    public static boolean socketGemToEquip(Character ch, List<Item> bag, int gemBagIndex,
                                            GemItem gem, EquipItem equip) {
        if (gem == null || gemBagIndex < 0 || gemBagIndex >= bag.size() || bag.get(gemBagIndex) != gem
                || gem.getCount() <= 0 || !ownsEquipment(ch, bag, equip)) return false;
        if (!equip.socketGem(gem.singleCopy())) return false;
        return removeQuantity(bag, gemBagIndex, gem, 1);
    }

    /** Removes the chosen gem and spends one drill. The last drill can free the destination slot. */
    @Nullable
    public static GemItem unsocketGemFromEquip(Character ch, List<Item> bag, EquipItem equip, GemItem gem) {
        if (gem == null || !ownsEquipment(ch, bag, equip)) return null;
        int gemIndex = equip.getSocketedGems().indexOf(gem);
        int drillIndex = findItemIndex(bag, DIAMOND_DRILL);
        if (gemIndex < 0 || drillIndex < 0) return null;
        Item drill = bag.get(drillIndex);
        if (drill.getCount() <= 0) return null;
        // Older saves can contain a socketed stack through the former shared gem reference.
        GemItem recovered = gem.getCount() == 1 ? gem : gem.singleCopy();
        Insertion insertion = planInsertion(bag, Collections.singletonList(recovered));
        if (insertion == null && drill.getCount() != 1) return null;

        equip.unsocketGem(gemIndex);
        if (insertion != null) insertion.commit();
        removeQuantity(bag, drillIndex, drill, 1);
        if (insertion == null) bag.set(drillIndex, recovered);
        return recovered;
    }

    private static boolean ownsEquipment(Character ch, List<Item> bag, EquipItem equip) {
        return ch != null && equip != null && (bag.contains(equip) || ch.getEquippedItems().contains(equip));
    }
}
