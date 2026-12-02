package com.example.treasure_and_battle.event.handler;

import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.EncounterRequest;
import com.example.treasure_and_battle.event.EventUICallback;
import com.example.treasure_and_battle.manager.battle.MonsterManager;
import com.example.treasure_and_battle.model.entity.MonsterTemplate;

/**
 * 诅咒宝箱 — 打开后触发怪物先手偷袭。
 */
public class CursedChestHandler extends BaseEventHandler {

    public CursedChestHandler(EventUICallback ui) {
        super(ui);
    }

    @Override
    public void build() {
        ui.addButton("打开宝箱", 0xFF9C27B0, v -> {
            int guard = ui.getGuardTemplateId();
            MonsterTemplate monster = MonsterManager.getInstance(ui.getContext()).getTemplate(guard);
            if (monster == null) {
                ui.showResult("紫黑色的雾气逐渐散去。");
                ui.switchToForwardButton();
                return;
            }
            ui.showResult("紫黑色雾气喷涌而出！\n\n" + monster.getName() + "从暗处扑来，怪物获得了先手攻击！");
            ui.switchToBattleButton(EncounterRequest.single(guard, BattleContext.SurpriseDirection.MONSTER_SURPRISE));
        });
        ui.addButton("就此离开", 0xFF888888, v -> {
            ui.showResult("你绕过了散发不祥气息的宝箱。");
            ui.switchToForwardButton();
        });
    }
}
