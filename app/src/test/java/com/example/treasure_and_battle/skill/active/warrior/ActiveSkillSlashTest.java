package com.example.treasure_and_battle.skill.active.warrior;

import com.example.treasure_and_battle.battle.log.LogType;
import com.example.treasure_and_battle.skill.active.ActiveSkill;
import com.example.treasure_and_battle.skill.active.ActiveSkillTestBase;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * 斩击技能测试
 * 技能效果：对目标造成{x}%物理攻击伤害，附加{y}%无视防御与护盾的破甲伤害
 */
public class ActiveSkillSlashTest extends ActiveSkillTestBase {

    @Before
    @Override
    public void setUp() {
        super.setUp();
        testPlayer.getBaseAttributes().physicalCritRate = 0f;
        testPlayer.markAttributeCacheDirty();
    }

    /**
     * 测试等级1：110%物理伤害，0%破甲
     * 预期：造成 (50 * 110% - 20防御) = 35点物理伤害
     */
    @Test
    public void testSlashLevel1() {
        // Given
        ActiveSkill slash = createSkill("slash", 1);
        int monsterHpBefore = testMonster.getCurrentHp();

        // When
        int damage = executeSkillAndDamage(slash, testPlayer, testMonster);

        // Then
        // 预期伤害：50(攻击) * 110% - 20(防御) = 35
        assertEquals("等级1无穿甲伤害", 35, damage);

        // 验证HP正确扣除
        assertEquals("怪物HP应该正确扣除", monsterHpBefore - damage, testMonster.getCurrentHp());

        // 验证日志记录
        assertLogExists(LogType.DAMAGE);
        assertLogContains(LogType.DAMAGE, "【斩击】");
        printBattleLogs();
    }

    /**
     * 测试等级3：120%物理伤害，7%破甲
     * 预期：造成 (50 * 120% - 20防御) + 向下取整(50 * 7%) = 43点总伤害
     */
    @Test
    public void testSlashLevel3() {
        // Given
        ActiveSkill slash = createSkill("slash", 3);
        int monsterHpBefore = testMonster.getCurrentHp();

        // When
        int damage = executeSkillAndDamage(slash, testPlayer, testMonster);

        // Then
        assertEquals("等级3物理与穿甲伤害合计", 43, damage);

        assertEquals("怪物HP应该正确扣除", monsterHpBefore - damage, testMonster.getCurrentHp());

        // 验证日志记录
        assertLogContains(LogType.DAMAGE, "【斩击】");
        printBattleLogs();
    }

    /**
     * 测试等级5：130%物理伤害，15%破甲
     * 预期：造成 (50 * 130% - 20防御) + 向下取整(50 * 15%) = 52点总伤害
     */
    @Test
    public void testSlashLevel5() {
        // Given
        ActiveSkill slash = createSkill("slash", 5);
        int monsterHpBefore = testMonster.getCurrentHp();

        // When
        int damage = executeSkillAndDamage(slash, testPlayer, testMonster);

        // Then
        assertEquals("等级5物理与穿甲伤害合计", 52, damage);

        assertEquals("怪物HP应该正确扣除", monsterHpBefore - damage, testMonster.getCurrentHp());

        // 验证破甲效果生效
        assertLogContains(LogType.DAMAGE, "【斩击】");
        printBattleLogs();
    }

    /**
     * 测试斩击的消耗
     * 预期：消耗1行动点，不消耗MP和HP
     */
    @Test
    public void testSlashCost() {
        // Given
        ActiveSkill slash = createSkill("slash", 1);
        int apBefore = testPlayer.getCurrentActionPoints();
        int mpBefore = testPlayer.getCurrentMp();
        int hpBefore = testPlayer.getCurrentHp();

        // When
        battleManager.executeSkill(testPlayer, slash,
            java.util.Arrays.asList(testMonster), battleContext);

        // Then
        assertEquals("应该消耗1行动点", apBefore - 1, testPlayer.getCurrentActionPoints());
        assertEquals("不应该消耗MP", mpBefore, testPlayer.getCurrentMp());
        assertEquals("不应该消耗HP", hpBefore, testPlayer.getCurrentHp());
    }

    /**
     * 测试斩击对无防御目标的效果
     * 使用物理防御为0的怪物
     */
    @Test
    public void testSlashAgainstZeroDefense() {
        // Given
        testMonster.getBaseAttributes().physicalDef = 0;
        testMonster.markAttributeCacheDirty();
        testMonster.setCurrentHp(testMonster.getBaseAttributes().maxHp);

        ActiveSkill slash = createSkill("slash", 1);

        // When
        int damage = executeSkillAndDamage(slash, testPlayer, testMonster);

        // Then
        // 无防御时：50 * 110% = 55点伤害
        assertEquals("无防御目标承受完整物理伤害", 55, damage);
        printBattleLogs();
    }
}
