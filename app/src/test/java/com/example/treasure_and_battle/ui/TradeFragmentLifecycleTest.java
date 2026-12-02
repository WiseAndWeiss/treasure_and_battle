package com.example.treasure_and_battle.ui;

import android.app.Application;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.game.GameSnapshotJson;
import com.example.treasure_and_battle.manager.item.TradeService.Offer;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.profession.ProfessionType;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.util.ReflectionHelpers.ClassParameter;

import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, application = Application.class)
public class TradeFragmentLifecycleTest {
    @After
    public void clearCharacter() {
        PlayerCharacterHolder.clear();
    }

    @Test
    public void recreatedViewRetainsPurchasedStockAndOriginalEquipmentRoll() {
        Character hero = new Character(1, "Hero", ProfessionType.WARRIOR, RuntimeEnvironment.getApplication());
        hero.addGold(10_000);
        PlayerCharacterHolder.restoreFrom(hero);
        try (ActivityController<Host> controller = Robolectric.buildActivity(Host.class).setup()) {
            TradeFragment before = controller.get().trade();
            Offer original = firstOffer(before);
            String originalItem = GameSnapshotJson.gson().toJson(original.sample, Item.class);
            assertEquals(1, original.getStockRemaining());
            buy(before, original);
            assertTrue(original.isSoldOut());
            assertEquals(10_000 - original.unitBuyPrice, hero.getGold());

            controller.recreate();
            TradeFragment after = controller.get().trade();
            Offer restored = firstOffer(after);
            assertNotSame(before, after);
            assertTrue(restored.isSoldOut());
            assertEquals(original.unitBuyPrice, restored.unitBuyPrice);
            assertEquals(originalItem, GameSnapshotJson.gson().toJson(restored.sample, Item.class));
            assertEquals(originalItem, GameSnapshotJson.gson().toJson(hero.getBagItems().get(0), Item.class));
            assertNotSame(restored.sample, hero.getBagItems().get(0));
            buy(after, restored);
            assertEquals(10_000 - original.unitBuyPrice, hero.getGold());
            assertNull(hero.getBagItems().get(1));
        }
    }

    @Test
    public void viewReattachmentKeepsPageAndStockWhileNewVisitStartsFresh() {
        Character hero = new Character(1, "Hero", ProfessionType.WARRIOR, RuntimeEnvironment.getApplication());
        hero.addGold(10_000);
        PlayerCharacterHolder.restoreFrom(hero);
        try (ActivityController<Host> controller = Robolectric.buildActivity(Host.class).setup()) {
            Host host = controller.get();
            TradeFragment trade = host.trade();
            Offer potion = offerAt(trade, 3);
            assertEquals(30, potion.getStockRemaining());
            buy(trade, potion);
            trade.requireView().findViewById(R.id.btn_next_page).performClick();
            assertTrue(pageLabel(trade).startsWith("第2页"));

            host.getSupportFragmentManager().beginTransaction().detach(trade).commitNow();
            host.getSupportFragmentManager().beginTransaction().attach(trade).commitNow();
            assertSame(trade, host.trade());
            assertEquals(29, offerAt(trade, 3).getStockRemaining());
            assertTrue(pageLabel(trade).startsWith("第2页"));

            host.getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragment_container, new TradeFragment(), TradeFragment.TAG).commitNow();
            assertEquals(30, offerAt(host.trade(), 3).getStockRemaining());
            assertTrue(pageLabel(host.trade()).startsWith("第1页"));
            assertEquals(10_000 - potion.unitBuyPrice, hero.getGold());
        }
    }

    private static String pageLabel(TradeFragment fragment) {
        TextView label = fragment.requireView().findViewById(R.id.tv_page_info);
        return label.getText().toString();
    }

    private static void buy(TradeFragment fragment, Offer offer) {
        ReflectionHelpers.callInstanceMethod(fragment, "tryPurchaseWithQuantity",
                ClassParameter.from(Offer.class, offer), ClassParameter.from(int.class, 1));
    }

    private static Offer firstOffer(TradeFragment fragment) {
        return offerAt(fragment, 0);
    }

    private static Offer offerAt(TradeFragment fragment, int index) {
        List<Offer> offers = ReflectionHelpers.getField(fragment, "listings");
        return offers.get(index);
    }

    public static class Host extends AppCompatActivity {
        @Override
        protected void onCreate(Bundle state) {
            setTheme(R.style.Theme_Treasure_and_battle);
            super.onCreate(state);
            FrameLayout content = new FrameLayout(this);
            content.setId(R.id.fragment_container);
            setContentView(content);
            if (state == null) {
                getSupportFragmentManager().beginTransaction()
                        .add(R.id.fragment_container, new TradeFragment(), TradeFragment.TAG)
                        .commitNow();
            }
        }

        TradeFragment trade() {
            return (TradeFragment) getSupportFragmentManager().findFragmentByTag(TradeFragment.TAG);
        }
    }
}
