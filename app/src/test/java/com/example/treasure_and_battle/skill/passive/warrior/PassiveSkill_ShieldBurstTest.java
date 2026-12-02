package com.example.treasure_and_battle.skill.passive.warrior;

import com.example.treasure_and_battle.battle.log.LogType;
import com.example.treasure_and_battle.buff.impl.defensive.ShieldBuff;
import com.example.treasure_and_battle.manager.battle.MonsterManager;
import com.example.treasure_and_battle.model.buff.BuffType;
import com.example.treasure_and_battle.model.entity.BattleEntity;
import com.example.treasure_and_battle.model.entity.Monster;
import com.example.treasure_and_battle.skill.passive.PassiveSkillTestBase;

import org.junit.Test;

import static org.junit.Assert.*;

/** Covers shield-break damage, its formation limits and its configured rank scaling. */
public class PassiveSkill_ShieldBurstTest extends PassiveSkillTestBase {

    @Test
    public void testShieldBreakTriggersAOEDamage() {
        testPlayer.addPassiveSkill(createPassiveSkill("shield_burst", 1));
        Monster secondMonster = addMonster();
        int firstHp = testMonster.getCurrentHp();
        int secondHp = secondMonster.getCurrentHp();

        ShieldBuff shield = addShield(testPlayer, 10);
        strikePlayer(150);

        assertEquals(0, shield.getStackCount());
        assertEquals("主目标受到50防御力的40%", firstHp - 20, testMonster.getCurrentHp());
        assertEquals("另一名敌人受到同等范围伤害", secondHp - 20, secondMonster.getCurrentHp());
        assertLogContains(LogType.ACTION, "对 2 个敌人发动反击");
    }

    @Test
    public void testNoTriggerWithoutShield() {
        testPlayer.addPassiveSkill(createPassiveSkill("shield_burst", 1));
        int monsterHp = testMonster.getCurrentHp();
        int playerHp = testPlayer.getCurrentHp();

        strikePlayer(150);

        assertEquals("玩家实际受到物理伤害", playerHp - 100, testPlayer.getCurrentHp());
        assertEquals(monsterHp, testMonster.getCurrentHp());
        assertFalse(hasShieldBurstLog());
    }

    @Test
    public void testScalingByLevel() {
        assertEquals("等级1按40%防御力反击", 20, breakShieldAndMeasureDamage(1));
        resetEntityStates();
        assertEquals("等级5按120%防御力反击", 60, breakShieldAndMeasureDamage(5));
    }

    @Test
    public void testNoTriggerWhenShieldNotBroken() {
        testPlayer.addPassiveSkill(createPassiveSkill("shield_burst", 1));
        int monsterHp = testMonster.getCurrentHp();
        int playerHp = testPlayer.getCurrentHp();

        ShieldBuff shield = addShield(testPlayer, 100);
        strikePlayer(80);

        assertEquals("护盾消耗30点且仍存在", 70, shield.getStackCount());
        assertEquals(playerHp, testPlayer.getCurrentHp());
        assertEquals(monsterHp, testMonster.getCurrentHp());
        assertFalse(hasShieldBurstLog());
    }

    @Test
    public void testNoDamageToDeadEnemy() {
        testPlayer.addPassiveSkill(createPassiveSkill("shield_burst", 1));
        Monster deadMonster = addMonster();
        deadMonster.takeDamage(deadMonster.getCurrentHp());
        int livingHp = testMonster.getCurrentHp();

        addShield(testPlayer, 10);
        strikePlayer(150);

        assertEquals(0, deadMonster.getCurrentHp());
        assertEquals(livingHp - 20, testMonster.getCurrentHp());
        assertLogContains(LogType.ACTION, "对 1 个敌人发动反击");
    }

    @Test
    public void testTrueDamageType() {
        testMonster.getBaseAttributes().physicalDef = 1000;
        testMonster.markAttributeCacheDirty();
        ShieldBuff enemyShield = addShield(testMonster, 50);

        assertEquals("碎盾冲击伤害无视高额防御", 20, breakShieldAndMeasureDamage(1));
        assertEquals("真实伤害不会消耗敌人的护盾", 50, enemyShield.getStackCount());
    }

    @Test
    public void testBattleLog() {
        assertEquals(40, breakShieldAndMeasureDamage(3));

        assertLogContains(LogType.ACTION, "【碎盾冲击】");
        assertLogContains(LogType.ACTION, "护盾被击碎");
        assertLogContains(LogType.ACTION, "总共造成 40 点防御反击伤害（基于防御力的80%）");
    }

    private int breakShieldAndMeasureDamage(int rank) {
        testPlayer.addPassiveSkill(createPassiveSkill("shield_burst", rank));
        int monsterHp = testMonster.getCurrentHp();
        ShieldBuff shield = addShield(testPlayer, 10);
        strikePlayer(150);
        assertEquals(0, shield.getStackCount());
        return monsterHp - testMonster.getCurrentHp();
    }

    private ShieldBuff addShield(BattleEntity owner, int amount) {
        ShieldBuff shield = new ShieldBuff("test_shield", "测试护盾", "吸收%d点伤害",
                BuffType.BUFF, false, -1, amount, false, 1.0f);
        owner.getActiveBuffList().add(shield);
        owner.markAttributeCacheDirty();
        return shield;
    }

    private Monster addMonster() {
        Monster monster = MonsterManager.getInstance(context).createMonsterWithoutAffixes(1001);
        monster.getBaseAttributes().maxHp = 300;
        monster.markAttributeCacheDirty();
        monster.setCurrentHp(300);
        battleContext.monsters.add(monster);
        return monster;
    }

    private void strikePlayer(int damage) {
        battleManager.dealPhysicalDamage(testMonster, testPlayer, damage, battleContext);
    }

    private boolean hasShieldBurstLog() {
        return battleContext.battleLogs.stream()
                .anyMatch(log -> log.getType() == LogType.ACTION && log.getFormattedMessage().contains("【碎盾冲击】"));
    }
}
