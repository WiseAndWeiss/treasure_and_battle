package com.example.treasure_and_battle.manager.item;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.model.item.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/** Applies trade requests on the game thread using the character's authoritative inventory. */
public final class TradeService {
    public static final int MAX_PURCHASE_QUANTITY = 999;

    private TradeService() {}

    public enum Result {
        SUCCESS, INVALID_QUANTITY, OUT_OF_STOCK, INSUFFICIENT_GOLD, NO_SPACE,
        ITEM_UNAVAILABLE, STALE_ITEM, NOT_FOR_SALE, TOTAL_OVERFLOW
    }

    /** A merchant's stock for one item. The factory supplies a fresh instance per purchased stack. */
    public static final class Offer {
        public final Item sample;
        public final int unitBuyPrice;
        private final Supplier<? extends Item> factory;
        private final boolean infiniteStock;
        private int stockRemaining;

        private Offer(Item sample, int unitBuyPrice, Supplier<? extends Item> factory,
                      boolean infiniteStock, int stockRemaining) {
            this.sample = Objects.requireNonNull(sample);
            this.factory = Objects.requireNonNull(factory);
            if (unitBuyPrice < 0 || stockRemaining < 0 || sample.getMaxStack() < 1) {
                throw new IllegalArgumentException("Invalid price, stock or stack size");
            }
            this.unitBuyPrice = unitBuyPrice;
            this.infiniteStock = infiniteStock;
            this.stockRemaining = stockRemaining;
        }

        public static Offer finiteStock(Item sample, int price, Supplier<? extends Item> factory, int stock) {
            return new Offer(sample, price, factory, false, stock);
        }

        public static Offer infiniteStock(Item sample, int price, Supplier<? extends Item> factory) {
            return new Offer(sample, price, factory, true, 0);
        }

        public boolean hasInfiniteStock() { return infiniteStock; }
        public int getStockRemaining() { return stockRemaining; }
        public boolean isSoldOut() { return !infiniteStock && stockRemaining == 0; }
    }

    public static int unitSellPrice(Item item) {
        return item.getRarity() == null
                ? Math.max(0, item.getBaseValue())
                : Math.max(0, Math.round(item.getBaseValue() * item.getRarity().getSellPriceMultiplier()));
    }

    public static int maxPurchasable(Character character, Offer offer) {
        int byGold = offer.unitBuyPrice == 0 ? MAX_PURCHASE_QUANTITY : character.getGold() / offer.unitBuyPrice;
        int byStock = offer.infiniteStock ? MAX_PURCHASE_QUANTITY : offer.stockRemaining;
        int limit = Math.max(0, Math.min(MAX_PURCHASE_QUANTITY, Math.min(byGold, byStock)));
        return InventoryManager.capacityFor(character.getBagItems(), offer.sample, limit);
    }

    /** A failed purchase leaves stock, inventory and gold unchanged. */
    public static Result buy(Character character, Offer offer, int quantity) {
        if (quantity <= 0 || quantity > MAX_PURCHASE_QUANTITY) return Result.INVALID_QUANTITY;
        if (!offer.infiniteStock && quantity > offer.stockRemaining) return Result.OUT_OF_STOCK;
        long total = (long) offer.unitBuyPrice * quantity;
        if (total > Integer.MAX_VALUE) return Result.TOTAL_OVERFLOW;
        if (character.getGold() < total) return Result.INSUFFICIENT_GOLD;

        List<Item> bag = character.getBagItems();
        if (InventoryManager.capacityFor(bag, offer.sample, quantity) < quantity) return Result.NO_SPACE;

        List<Item> purchased = new ArrayList<>();
        Set<Item> allocated = Collections.newSetFromMap(new IdentityHashMap<>());
        allocated.add(offer.sample);
        allocated.addAll(bag);
        int remaining = quantity;
        while (remaining > 0) {
            Item item = offer.factory.get();
            if (item == null || !allocated.add(item) || !matchesOffer(offer.sample, item)) {
                return Result.ITEM_UNAVAILABLE;
            }
            int amount = Math.min(remaining, item.getMaxStack());
            item.setCount(amount);
            purchased.add(item);
            remaining -= amount;
        }

        InventoryManager.Insertion insertion = InventoryManager.planInsertion(bag, purchased);
        if (insertion == null) return Result.NO_SPACE;
        if (!character.spendGold((int) total)) return Result.INSUFFICIENT_GOLD;
        insertion.commit();
        if (!offer.infiniteStock) offer.stockRemaining -= quantity;
        return Result.SUCCESS;
    }

    private static boolean matchesOffer(Item sample, Item item) {
        return sample.getType() == item.getType() && Objects.equals(sample.getId(), item.getId())
                && sample.getMaxStack() == item.getMaxStack();
    }

    /** Rejects a stale selection or an overflowing payment before removing any items. */
    public static Result sell(Character character, int slot, Item expected, int quantity) {
        List<Item> bag = character.getBagItems();
        if (expected == null || slot < 0 || slot >= bag.size() || bag.get(slot) != expected) {
            return Result.STALE_ITEM;
        }
        if (quantity <= 0 || quantity > expected.getCount()) return Result.INVALID_QUANTITY;
        int unitPrice = unitSellPrice(expected);
        if (unitPrice == 0) return Result.NOT_FOR_SALE;
        long total = (long) unitPrice * quantity;
        if (total > Integer.MAX_VALUE || character.getGold() + total > Integer.MAX_VALUE) {
            return Result.TOTAL_OVERFLOW;
        }
        if (!InventoryManager.removeQuantity(bag, slot, expected, quantity)) return Result.STALE_ITEM;
        character.addGold((int) total);
        return Result.SUCCESS;
    }
}
