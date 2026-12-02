package com.example.treasure_and_battle.skill.passive.warrior;

import com.example.treasure_and_battle.model.common.TriggerType;
import com.example.treasure_and_battle.battle.damage.DamageConfig;

import com.example.treasure_and_battle.battle.log.LogType;
import com.example.treasure_and_battle.manager.skill.PassiveSkillManager;
import com.example.treasure_and_battle.manager.battle.DamageManager;
import com.example.treasure_and_battle.buff.BaseBuff;
import com.example.treasure_and_battle.buff.impl.damage.DamageReductionBuff;
import com.example.treasure_and_battle.skill.passive.PassiveSkill;
import com.example.treasure_and_battle.skill.passive.PassiveSkillTestBase;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * 强健体魄技能测试
 * 技能效果：战斗开始时，获得x点体魄，整场战斗受到所有伤害降低y%
 */
public class PassiveSkill_StrongBodyTest extends PassiveSkillTestBase {

    /**
     * 测试等级1：获得5点体魄，受到所有伤害降低3%
     */
    @Test
    public void testStrongBodyLevel1() {
        // Given
        PassiveSkill strongBody = createPassiveSkill("strong_body", 1);

        // When - 添加被动技能
        testPlayer.addPassiveSkill(strongBody);
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        // Then - 验证体魄增加
        assertEquals("体魄应该增加5点", 15, testPlayer.getBaseAttributes().physique);

        // 验证伤害降低buff
        boolean hasDamageReductionBuff = false;
        for (BaseBuff buff : testPlayer.getActiveBuffList()) {
            if (buff instanceof DamageReductionBuff) {
                hasDamageReductionBuff = true;
                DamageReductionBuff drBuff = (DamageReductionBuff) buff;
                assertEquals("伤害降低应该为3%", 3, drBuff.getDamageReductionPercent());
            }
        }

        assertTrue("应该有伤害降低buff", hasDamageReductionBuff);

        printBattleLogs();
    }

    /**
     * 测试伤害降低效果
     */
    @Test
    public void testDamageReductionEffect() {
        // Given
        PassiveSkill strongBody = createPassiveSkill("strong_body", 3); // 7%伤害降低
        testPlayer.addPassiveSkill(strongBody);
        testPlayer.getBaseAttributes().physicalDef = 0;
        testPlayer.markAttributeCacheDirty();
        int hpBefore = testPlayer.getCurrentHp();
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        int damage = DamageManager.getInstance(context).dealDamage(
                DamageConfig.buffPhysical(), testMonster, testPlayer, 100, battleContext);

        assertEquals("等级3减免7%的伤害", 93, damage);
        assertEquals(hpBefore - 93, testPlayer.getCurrentHp());

        printBattleLogs();
    }

    /**
     * 测试体魄提升效果
     */
    @Test
    public void testPhysiqueBonus() {
        // Given
        PassiveSkill strongBody = createPassiveSkill("strong_body", 3);
        int originalPhysique = testPlayer.getBaseAttributes().physique;

        // When
        testPlayer.addPassiveSkill(strongBody);
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        // Then
        assertEquals("等级3应该增加7点体魄", originalPhysique + 7, testPlayer.getBaseAttributes().physique);

        printBattleLogs();
    }

    /**
     * 测试等级递增效果
     */
    @Test
    public void testScalingByLevel() {
        int originalPhysique = testPlayer.getBaseAttributes().physique;

        // 测试等级1（3%伤害降低）
        testPlayer.addPassiveSkill(createPassiveSkill("strong_body", 1));
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        DamageReductionBuff buff1 = null;
        for (BaseBuff buff : testPlayer.getActiveBuffList()) {
            if (buff instanceof DamageReductionBuff) {
                buff1 = (DamageReductionBuff) buff;
            }
        }

        assertNotNull("等级1应该有伤害降低buff", buff1);
        assertEquals(3, buff1.getDamageReductionPercent());
        assertEquals(originalPhysique + 5, testPlayer.getBaseAttributes().physique);

        // 测试等级5（12%伤害降低）
        testPlayer.getBaseAttributes().physique = originalPhysique;
        resetEntityStates();

        testPlayer.addPassiveSkill(createPassiveSkill("strong_body", 5));
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        DamageReductionBuff buff5 = null;
        for (BaseBuff buff : testPlayer.getActiveBuffList()) {
            if (buff instanceof DamageReductionBuff) {
                buff5 = (DamageReductionBuff) buff;
            }
        }

        assertNotNull("等级5应该有伤害降低buff", buff5);
        assertEquals(12, buff5.getDamageReductionPercent());
        assertEquals(originalPhysique + 10, testPlayer.getBaseAttributes().physique);

        System.out.println("等级1伤害降低: " + buff1.getDamageReductionPercent() + "%");
        System.out.println("等级5伤害降低: " + buff5.getDamageReductionPercent() + "%");

        printBattleLogs();
    }

    /**
     * 测试战斗开始触发
     */
    @Test
    public void testTriggerOnBattleStart() {
        // Given
        PassiveSkill strongBody = createPassiveSkill("strong_body", 1);
        testPlayer.addPassiveSkill(strongBody);

        // When
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        // Then - 验证日志
        assertLogExists(LogType.BUFF);
        assertLogContains(LogType.BUFF, "【强健体魄】");

        printBattleLogs();
    }

    /**
     * 测试buff不可驱散
     */
    @Test
    public void testBuffNotDispellable() {
        // Given
        PassiveSkill strongBody = createPassiveSkill("strong_body", 1);
        testPlayer.addPassiveSkill(strongBody);
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        // 查找伤害降低buff
        DamageReductionBuff drBuff = null;
        for (BaseBuff buff : testPlayer.getActiveBuffList()) {
            if (buff instanceof DamageReductionBuff) {
                drBuff = (DamageReductionBuff) buff;
                break;
            }
        }

        assertNotNull("应该有伤害降低buff", drBuff);
        assertFalse("伤害降低buff应该不可驱散", drBuff.isDispellable());

        printBattleLogs();
    }

    /**
     * 测试日志记录
     */
    @Test
    public void testBattleLog() {
        // Given
        PassiveSkill strongBody = createPassiveSkill("strong_body", 2);
        testPlayer.addPassiveSkill(strongBody);

        // When
        PassiveSkillManager.getInstance().trigger(testPlayer, battleContext, TriggerType.ON_BATTLE_START);

        // Then - 验证日志
        assertLogExists(LogType.BUFF);
        assertLogContains(LogType.BUFF, "【强健体魄】");
        assertLogContains(LogType.BUFF, "体魄");
        assertLogContains(LogType.BUFF, "伤害降低");

        printBattleLogs();
    }
}
