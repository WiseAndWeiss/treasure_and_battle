package com.example.treasure_and_battle.skill.active.ranger;

import com.example.treasure_and_battle.battle.log.LogType;
import com.example.treasure_and_battle.skill.active.ActiveSkill;
import com.example.treasure_and_battle.skill.active.ActiveSkillTestBase;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * 点射技能测试
 * 技能效果：对目标造成{x}%物理攻击伤害，该次攻击以{y}%的概率增加一轮额外的暴击判定
 */
public class ActiveSkillShotTest extends ActiveSkillTestBase {

    @Before
    public void disableUncontrolledCrits() {
        testPlayer.getBaseAttributes().physicalCritRate = 0f;
        testPlayer.markAttributeCacheDirty();
    }

    /**
     * 测试等级1：110%物理伤害，0%额外暴击概率
     * 预期：50点物攻的110%减去20点物防，造成35点伤害。
     */
    @Test
    public void testShotLevel1() {
        // Given
        ActiveSkill shot = createSkill("shot", 1);
        int monsterHpBefore = testMonster.getCurrentHp();

        // When
        int damage = executeSkillAndDamage(shot, testPlayer, testMonster);

        // Then
        assertEquals("等级1伤害：55点基础伤害减去20点物防", 35, damage);

        // 验证HP正确扣除
        assertEquals("怪物HP应该正确扣除", monsterHpBefore - damage, testMonster.getCurrentHp());

        // 验证日志
        assertLogExists(LogType.DAMAGE);
        assertLogContains(LogType.DAMAGE, "【点射】");
        printBattleLogs();
    }

    /**
     * 测试等级3：130%物理伤害，10%额外暴击概率
     * 预期：造成45点非暴击伤害。
     */
    @Test
    public void testShotLevel3() {
        // Given
        ActiveSkill shot = createSkill("shot", 3);
        int monsterHpBefore = testMonster.getCurrentHp();

        // When
        int damage = executeSkillAndDamage(shot, testPlayer, testMonster);

        // Then
        assertEquals("等级3伤害：65点基础伤害减去20点物防", 45, damage);

        // 验证HP正确扣除
        assertEquals("怪物HP应该正确扣除", monsterHpBefore - damage, testMonster.getCurrentHp());

        // 验证日志（可能包含额外暴击判定的日志）
        assertLogContains(LogType.DAMAGE, "【点射】");
        printBattleLogs();
    }

    /**
     * 测试等级5：150%物理伤害，20%额外暴击概率
     * 预期：造成55点非暴击伤害。
     */
    @Test
    public void testShotLevel5() {
        // Given
        ActiveSkill shot = createSkill("shot", 5);
        int monsterHpBefore = testMonster.getCurrentHp();

        // When
        int damage = executeSkillAndDamage(shot, testPlayer, testMonster);

        // Then
        assertEquals("等级5伤害：75点基础伤害减去20点物防", 55, damage);

        // 验证HP正确扣除
        assertEquals("怪物HP应该正确扣除", monsterHpBefore - damage, testMonster.getCurrentHp());

        // 验证日志
        assertLogContains(LogType.DAMAGE, "【点射】");
        printBattleLogs();
    }

    /**
     * 测试点射的额外暴击机制
     * 通过设置高暴击率和多次测试来验证额外暴击判定
     */
    @Test
    public void testShotExtraCritMechanic() {
        // Given
        testPlayer.getBaseAttributes().physicalCritRate = 1.0f; // 100%基础暴击
        testPlayer.getBaseAttributes().physicalCritDmg = 2.0f; // 2倍暴击伤害
        testPlayer.markAttributeCacheDirty();

        ActiveSkill shot = createSkill("shot", 5); // 20%额外暴击概率

        // When - 执行多次以期望触发额外暴击
        boolean triggeredExtraCrit = false;
        for (int i = 0; i < 20; i++) {
            testMonster.setCurrentHp(testMonster.getBaseAttributes().maxHp);
            battleContext.battleLogs.clear();

            battleManager.executeSkill(testPlayer, shot,
                java.util.Arrays.asList(testMonster), battleContext);

            // 检查日志中是否有额外暴击判定的记录
            boolean hasExtraCritLog = battleContext.battleLogs.stream()
                .anyMatch(log -> log.getType() == LogType.DODGE_CRIT
                    && log.getFormattedMessage().contains("额外暴击判定"));

            if (hasExtraCritLog) {
                triggeredExtraCrit = true;
                break;
            }
        }

        // Then - 由于有20%概率，执行20次应该至少触发一次
        assertTrue("20%额外暴击概率在20次测试中应该至少触发一次", triggeredExtraCrit);
        printBattleLogs();
    }

    /**
     * 测试点射对无防御目标的效果
     */
    @Test
    public void testShotAgainstZeroDefense() {
        // Given
        testMonster.getBaseAttributes().physicalDef = 0;
        testMonster.markAttributeCacheDirty();
        testMonster.setCurrentHp(testMonster.getBaseAttributes().maxHp);

        ActiveSkill shot = createSkill("shot", 1);

        // When
        int damage = executeSkillAndDamage(shot, testPlayer, testMonster);

        // Then
        assertEquals("0物防时承受50点物攻的110%伤害", 55, damage);
        printBattleLogs();
    }

    /**
     * 测试点射的消耗
     * 预期：消耗1行动点，不消耗MP和HP
     */
    @Test
    public void testShotCost() {
        // Given
        ActiveSkill shot = createSkill("shot", 1);
        int apBefore = testPlayer.getCurrentActionPoints();
        int mpBefore = testPlayer.getCurrentMp();
        int hpBefore = testPlayer.getCurrentHp();

        // When
        battleManager.executeSkill(testPlayer, shot,
            java.util.Arrays.asList(testMonster), battleContext);

        // Then
        assertEquals("应该消耗1行动点", apBefore - 1, testPlayer.getCurrentActionPoints());
        assertEquals("不应该消耗MP", mpBefore, testPlayer.getCurrentMp());
        assertEquals("不应该消耗HP", hpBefore, testPlayer.getCurrentHp());
    }

    /**
     * 测试点射在不同暴击设置下的表现
     */
    @Test
    public void testShotWithDifferentCritRates() {
        testPlayer.getBaseAttributes().physicalCritRate = 0f;
        testPlayer.getBaseAttributes().physicalCritDmg = 2f;
        testPlayer.markAttributeCacheDirty();
        testMonster.getBaseAttributes().physicalDef = 0;
        testMonster.markAttributeCacheDirty();

        ActiveSkill shot = createSkill("shot", 1);
        assertEquals("0%暴击率时造成50点物攻的110%伤害", 55,
                executeSkillAndDamage(shot, testPlayer, testMonster));

        testPlayer.getBaseAttributes().physicalCritRate = 1f;
        testPlayer.markAttributeCacheDirty();
        testMonster.setCurrentHp(testMonster.getBaseAttributes().maxHp);
        assertEquals("100%暴击率时伤害翻倍", 110,
                executeSkillAndDamage(shot, testPlayer, testMonster));
    }

    /**
     * 测试不同等级的伤害递增
     */
    @Test
    public void testShotDamageScaling() {
        // 测试等级1
        testMonster.setCurrentHp(testMonster.getBaseAttributes().maxHp);
        ActiveSkill shot1 = createSkill("shot", 1);
        int damage1 = executeSkillAndDamage(shot1, testPlayer, testMonster);

        // 测试等级5
        testMonster.setCurrentHp(testMonster.getBaseAttributes().maxHp);
        ActiveSkill shot5 = createSkill("shot", 5);
        int damage5 = executeSkillAndDamage(shot5, testPlayer, testMonster);

        // 验证等级5的伤害明显大于等级1
        assertTrue("等级5伤害应该大于等级1", damage5 > damage1);
        System.out.println("等级1伤害: " + damage1 + ", 等级5伤害: " + damage5);
        printBattleLogs();
    }
}
