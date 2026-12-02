package com.example.treasure_and_battle.manager.item;

import com.example.treasure_and_battle.manager.game.GameSnapshotJson;
import com.example.treasure_and_battle.manager.item.TradeService.Offer;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.merchant.MerchantConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** One visit's rolled offers. Recreating the shop view must keep prices, item rolls and stock. */
public final class MerchantSession {
    public static final int CAPACITY = 8;
    private final List<Offer> offers;

    private MerchantSession(List<Offer> offers) {
        this.offers = Collections.unmodifiableList(new ArrayList<>(offers));
    }

    public List<Offer> offers() { return offers; }

    public static MerchantSession empty() {
        return new MerchantSession(Collections.emptyList());
    }

    public static MerchantSession open(MerchantConfig.Type type, int playerLevel, Random random,
                                       EquipmentManager equipment, ItemManager items) {
        List<Offer> offers = new ArrayList<>(CAPACITY);
        if (type == null) {
            int level = equipmentLevel(playerLevel, random);
            add(offers, equipment.generateEquip(1001, level, Rarity.COMMON), 1);
            add(offers, equipment.generateEquip(4001, level, Rarity.COMMON), 1);
            add(offers, equipment.generateEquip(3001, level, Rarity.COMMON), 1);
            add(offers, items.createConsumable("potion_hp_small"), 30);
            add(offers, items.createConsumable("potion_mp_small"), 30);
            add(offers, items.createConsumable("potion_hp_medium"), 20);
            add(offers, items.createMaterial("slime_gel_common"), 99);
            add(offers, items.createMaterial("wolf_fang"), 99);
        } else {
            for (MerchantConfig.MerchantSlot slot : MerchantConfig.generateSlots(type, random)) {
                if (offers.size() == CAPACITY) break;
                switch (slot.itemType) {
                    case EQUIPMENT:
                        add(offers, equipment.generateRandomEquip(equipmentLevel(playerLevel, random), slot.rarity), 1);
                        break;
                    case GEM:
                        add(offers, items.getRandomGemByRarity(slot.rarity), 1 + random.nextInt(5));
                        break;
                    case CONSUMABLE:
                        add(offers, items.getRandomConsumableByRarity(slot.rarity), 1 + random.nextInt(8));
                        break;
                    default:
                        break;
                }
            }
        }
        return new MerchantSession(offers);
    }

    private static int equipmentLevel(int playerLevel, Random random) {
        return Math.max(1, playerLevel + random.nextInt(7) - 3);
    }

    private static void add(List<Offer> offers, Item sample, int stock) {
        if (sample == null) return;
        int price = Math.max(1, Math.round(TradeService.unitSellPrice(sample) * 2.2f));
        offers.add(makeOffer(sample, price, stock));
    }

    private static Offer makeOffer(Item sample, int price, int stock) {
        // Freeze the rolled item once. Purchases receive independent copies, including nested affixes.
        String item = GameSnapshotJson.gson().toJson(sample, Item.class);
        return Offer.finiteStock(sample, price, () -> GameSnapshotJson.gson().fromJson(item, Item.class), stock);
    }

    public String snapshot() {
        List<OfferState> state = new ArrayList<>(offers.size());
        for (Offer offer : offers) state.add(new OfferState(offer.sample, offer.unitBuyPrice, offer.getStockRemaining()));
        return GameSnapshotJson.gson().toJson(state.toArray(new OfferState[0]));
    }

    public static MerchantSession restore(String snapshot) {
        OfferState[] state = GameSnapshotJson.gson().fromJson(snapshot, OfferState[].class);
        if (state == null || state.length > CAPACITY) throw new IllegalArgumentException("Invalid merchant snapshot");
        List<Offer> offers = new ArrayList<>(state.length);
        for (OfferState row : state) {
            if (row == null || row.sample == null || row.sample.getId() == null) {
                throw new IllegalArgumentException("Invalid merchant offer");
            }
            offers.add(makeOffer(row.sample, row.price, row.stock));
        }
        return new MerchantSession(offers);
    }

    private static final class OfferState {
        final Item sample;
        final int price;
        final int stock;

        OfferState(Item sample, int price, int stock) {
            this.sample = sample;
            this.price = price;
            this.stock = stock;
        }
    }
}
