package com.example.treasure_and_battle.item;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.item.TradeService;
import com.example.treasure_and_battle.manager.item.TradeService.Offer;
import com.example.treasure_and_battle.manager.item.TradeService.Result;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.material.MaterialItem;
import com.example.treasure_and_battle.model.profession.ProfessionType;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class TradeServiceTest {
    private Character character;
    private List<Item> bag;

    @Before
    public void setUp() {
        character = new Character(1, "Hero", ProfessionType.WARRIOR, RuntimeEnvironment.getApplication());
        character.addGold(100);
        bag = character.getBagItems();
    }

    @Test
    public void fullBagPurchaseUsesExistingStackAndDebitsGoldAndStock() {
        for (int i = 0; i < bag.size(); i++) bag.set(i, material("other", 10));
        MaterialItem existing = material("ore", 10);
        existing.setCount(7);
        bag.set(0, existing);
        Offer offer = Offer.finiteStock(material("ore", 10), 4, () -> material("ore", 10), 3);

        assertEquals(3, TradeService.maxPurchasable(character, offer));
        assertEquals(Result.SUCCESS, TradeService.buy(character, offer, 3));
        assertSame(existing, bag.get(0));
        assertEquals(10, existing.getCount());
        assertEquals(88, character.getGold());
        assertEquals(0, offer.getStockRemaining());
        assertTrue(offer.isSoldOut());
    }

    @Test
    public void bulkPurchaseFillsOpenStackThenAllocatesOnlyNeededSlots() {
        MaterialItem existing = material("ore", 10);
        existing.setCount(8);
        bag.set(4, existing);
        Offer offer = Offer.infiniteStock(material("ore", 10), 2, () -> material("ore", 10));

        assertEquals(50, TradeService.maxPurchasable(character, offer));
        assertEquals(Result.SUCCESS, TradeService.buy(character, offer, 13));
        assertEquals(10, existing.getCount());
        assertEquals(10, bag.get(0).getCount());
        assertEquals(1, bag.get(1).getCount());
        assertNull(bag.get(2));
        assertEquals(74, character.getGold());
        assertTrue(offer.hasInfiniteStock());
        assertFalse(offer.isSoldOut());
    }

    @Test
    public void partialFactoryFailureDoesNotCommitEarlierItems() {
        AtomicInteger created = new AtomicInteger();
        Offer offer = Offer.finiteStock(material("ore", 1), 2,
                () -> created.getAndIncrement() == 0 ? material("ore", 1) : null, 3);

        assertEquals(Result.ITEM_UNAVAILABLE, TradeService.buy(character, offer, 2));
        assertEquals(2, created.get());
        assertEquals(3, offer.getStockRemaining());
        assertEquals(100, character.getGold());
        assertNull(bag.get(0));
    }

    @Test
    public void purchaseRejectsOwnedItemFactoryResultWithoutChangingItsCount() {
        MaterialItem existing = material("ore", 10);
        existing.setCount(5);
        bag.set(0, existing);
        Offer offer = Offer.infiniteStock(material("ore", 10), 1, () -> existing);

        assertEquals(Result.ITEM_UNAVAILABLE, TradeService.buy(character, offer, 2));
        assertEquals(5, existing.getCount());
        assertEquals(100, character.getGold());
    }

    @Test
    public void insufficientGoldStockOrSpaceDoesNotInvokeFactory() {
        AtomicInteger created = new AtomicInteger();
        Offer offer = Offer.finiteStock(material("ore", 1), 60, () -> {
            created.incrementAndGet();
            return material("ore", 1);
        }, 2);

        assertEquals(Result.INVALID_QUANTITY, TradeService.buy(character, offer, 0));
        assertEquals(Result.OUT_OF_STOCK, TradeService.buy(character, offer, 3));
        assertEquals(Result.INSUFFICIENT_GOLD, TradeService.buy(character, offer, 2));
        for (int i = 0; i < bag.size(); i++) bag.set(i, material("other", 10));
        assertEquals(Result.NO_SPACE, TradeService.buy(character, offer, 1));
        assertEquals(0, TradeService.maxPurchasable(character, offer));
        assertEquals(0, created.get());
        assertEquals(2, offer.getStockRemaining());
        assertEquals(100, character.getGold());
    }

    @Test
    public void saleValidatesIdentityAndQuantityThenCreditsGoldAndClearsSlot() {
        MaterialItem ore = material("ore", 10);
        ore.setCount(3);
        bag.set(8, ore);
        int price = TradeService.unitSellPrice(ore);

        assertEquals(Result.STALE_ITEM, TradeService.sell(character, 8, material("ore", 10), 1));
        assertEquals(Result.INVALID_QUANTITY, TradeService.sell(character, 8, ore, 4));
        assertEquals(100, character.getGold());
        assertEquals(3, ore.getCount());
        assertEquals(Result.SUCCESS, TradeService.sell(character, 8, ore, 2));
        assertEquals(1, ore.getCount());
        assertSame(ore, bag.get(8));
        assertEquals(Result.SUCCESS, TradeService.sell(character, 8, ore, 1));
        assertNull(bag.get(8));
        assertEquals(100 + 3 * price, character.getGold());
    }

    @Test
    public void tradeRejectsIntegerOverflowBeforeChangingAnything() {
        character.addGold(Integer.MAX_VALUE - character.getGold());
        MaterialItem ore = material("ore", 10);
        bag.set(0, ore);
        Offer offer = Offer.finiteStock(material("ore", 10), Integer.MAX_VALUE, () -> material("ore", 10), 2);

        assertEquals(Result.TOTAL_OVERFLOW, TradeService.sell(character, 0, ore, 1));
        assertEquals(Result.TOTAL_OVERFLOW, TradeService.buy(character, offer, 2));
        assertSame(ore, bag.get(0));
        assertEquals(1, ore.getCount());
        assertEquals(2, offer.getStockRemaining());
        assertEquals(Integer.MAX_VALUE, character.getGold());
    }

    private static MaterialItem material(String id, int maxStack) {
        return new MaterialItem(id, id, Rarity.COMMON, 10, maxStack, "");
    }
}
