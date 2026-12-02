package com.example.treasure_and_battle.event.handler;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.event.EventUICallback;
import com.example.treasure_and_battle.event.NeutralEventResolver;
import com.example.treasure_and_battle.event.NeutralEventResolver.CavePlan;
import com.example.treasure_and_battle.event.NeutralEventResolver.CaveSettlement;

import java.util.ArrayList;
import java.util.List;

/** Renders the current cave step and advances it only after a confirmed settlement. */
public class CaveTreasureHandler extends BaseEventHandler {

    /** Retained by the event session so rebuilding the view cannot reroll or replay a step. */
    public static final class State {
        private int step;
        private int totalHpLoss;
        private final List<String> rewards = new ArrayList<>();
        private CavePlan pending;
        private boolean finished;
    }

    private final State state;

    public CaveTreasureHandler(EventUICallback ui) {
        this(ui, new State());
    }

    public CaveTreasureHandler(EventUICallback ui, State state) {
        super(ui);
        this.state = state;
    }

    @Override
    public void build() {
        ui.clearButtons();
        if (state.finished) return;

        Character character = ui.getCharacter();
        if (state.pending == null) {
            state.pending = NeutralEventResolver.planCaveStep(state.step, character, ui.getContext());
        }
        CavePlan plan = state.pending;
        if (state.step == 3) {
            renderFinalStep(character, plan);
            return;
        }

        if (character.getCurrentHp() <= plan.hpLoss) {
            ui.addButton("血量太低，你已经无法继续往前走了", 0xFF888888, v -> {}).setEnabled(false);
        } else {
            String message = state.step == 0 ? "你擦破了皮肤，发现了一件宝物"
                    : state.step == 1 ? "你受了点伤，又发现了一件宝物"
                    : "你即将走到洞穴最深处";
            String reward = plan.reward == null ? "" : "，获得" + plan.reward.getName();
            ui.addButton(message + "（-" + plan.hpLoss + "点生命" + reward + "）",
                    0xFFFF9800, v -> confirm(character, plan));
        }
        ui.addButton("你感到害怕，选择离开", 0xFF888888, v -> {
            if (state.finished) return;
            StringBuilder summary = new StringBuilder("你感到害怕，转身离开了洞穴。");
            if (!state.rewards.isEmpty()) {
                summary.append("\n\n本次探险获得：");
                for (String reward : state.rewards) summary.append("\n· ").append(reward);
            }
            if (state.totalHpLoss > 0) summary.append("\n共损失生命：").append(state.totalHpLoss).append("点");
            finish(summary.toString());
        });
    }

    private void renderFinalStep(Character character, CavePlan plan) {
        if (plan.encounter != null) {
            ui.addButton("洞穴里有一只猛兽，你被迫与它战斗！", 0xFFE53935, v -> {
                if (state.finished || state.pending != plan) return;
                state.finished = true;
                ui.launchBattle(plan.encounter);
            });
        } else {
            String reward = plan.reward == null ? "" : "，获得" + plan.reward.getName();
            ui.addButton("领取洞穴宝藏（金币+" + plan.gold + reward + "）",
                    0xFF4CAF50, v -> confirm(character, plan));
        }
    }

    private void confirm(Character character, CavePlan plan) {
        if (state.finished || state.pending != plan) return;
        CaveSettlement result = NeutralEventResolver.settleCaveStep(character, plan);
        switch (result) {
            case APPLIED:
                if (state.step == 3) {
                    String reward = plan.reward == null ? "" : "，获得" + plan.reward.getName();
                    finish("你找到了埋藏的宝藏！（金币+" + plan.gold + reward + "）");
                } else {
                    state.totalHpLoss += plan.hpLoss;
                    if (plan.reward != null) state.rewards.add(plan.reward.getName());
                    state.step++;
                    state.pending = null;
                    build();
                }
                break;
            case LOW_HP:
                build();
                break;
            case BAG_FULL:
                finish("背包空间不足，未能拾取宝物。");
                break;
            case GOLD_OVERFLOW:
                finish("金币已达上限，无法领取洞穴宝藏。");
                break;
            default:
                break;
        }
    }

    private void finish(String summary) {
        state.finished = true;
        ui.showResult(summary);
        ui.switchToForwardButton();
    }
}
