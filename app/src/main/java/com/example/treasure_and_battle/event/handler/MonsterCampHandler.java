package com.example.treasure_and_battle.event.handler;

import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.EncounterRequest;
import com.example.treasure_and_battle.event.EventUICallback;

/**
 * 休息的怪物 — 偷袭怪物，必定先手攻击。
 */
public class MonsterCampHandler extends BaseEventHandler {

    public MonsterCampHandler(EventUICallback ui) {
        super(ui);
    }

    @Override
    public void build() {
        ui.addButton("偷袭怪物", 0xFFE53935, v -> {
            int guard = ui.getGuardTemplateId();
            if (guard > 0) {
                ui.launchBattle(EncounterRequest.single(guard, BattleContext.SurpriseDirection.PLAYER_SURPRISE));
            } else {
                ui.showResult("没有发现怪物。");
                ui.switchToForwardButton();
            }
        });
        ui.addButton("悄悄离开", 0xFF888888, v -> {
            ui.showResult("你屏住呼吸，悄悄绕过了正在休息的怪物。");
            ui.switchToForwardButton();
        });
    }
}
