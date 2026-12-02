package com.example.treasure_and_battle.event.handler;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.event.EventUICallback;
import com.example.treasure_and_battle.event.NeutralEventResolver;

/**
 * 许愿古井 — 递归状态机，每次投入金币许愿，获得随机品质奖励。
 * State: wishingRound, lastWishResult
 */
public class WishingWellHandler extends BaseEventHandler {

    public static final class State {
        private int round;
        private String lastResult;
    }

    private final State state;

    public WishingWellHandler(EventUICallback ui) {
        this(ui, new State());
    }

    public WishingWellHandler(EventUICallback ui, State state) {
        super(ui);
        this.state = state;
    }

    @Override
    public void build() {
        ui.clearButtons();
        Character ch = ui.getCharacter();
        int round = state.round;
        int coins = NeutralEventResolver.getWishingCost(round);

        if (state.lastResult != null) ui.addInfoText(state.lastResult);

        if (ch.getGold() < coins) {
            ui.addButton("金币不足" + coins + "，无法继续许愿", 0xFF888888, v -> {});
            ui.addButton("离开古井", 0xFF888888, v -> {
                ui.showResult("许愿之旅到此结束。\n（当前金币：" + ch.getGold() + "）");
                ui.switchToForwardButton();
            });
        } else {
            ui.addButton("投入" + coins + "金币许愿（第" + (round + 1) + "次）", 0xFF448AFF, v -> {
                if (state.round != round || !ch.spendGold(coins)) return;
                NeutralEventResolver.WishingResult r = NeutralEventResolver.resolveWishingWellWish(ch, ui.getContext(), round, coins);
                if (r.rarity == null) {
                    state.lastResult = "水面泛起涟漪，什么都没发生...\n（当前金币：" + r.currentGold + "）";
                } else {
                    state.lastResult = "古井涌出" + r.rarityDisplay + "光芒！\n 获得：" + r.rewardName + "（" + r.rarityDisplay + "）"
                            + (r.added ? "" : "\n 但背包已满！") + "\n（当前金币：" + r.currentGold + "）";
                }
                state.round++;
                build();
            });
            ui.addButton("离开古井", 0xFF888888, v -> {
                ui.showResult("你对着古井默默祈祷。\n（当前金币：" + ch.getGold() + "）");
                ui.switchToForwardButton();
            });
        }
    }
}
