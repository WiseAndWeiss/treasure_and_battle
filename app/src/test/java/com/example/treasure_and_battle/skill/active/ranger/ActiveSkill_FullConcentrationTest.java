package com.example.treasure_and_battle.skill.active.ranger;

import com.example.treasure_and_battle.battle.log.LogType;
import com.example.treasure_and_battle.buff.impl.attribute.AttributeBuff;
import com.example.treasure_and_battle.manager.battle.BuffManager;
import com.example.treasure_and_battle.skill.active.ActiveSkill;
import com.example.treasure_and_battle.skill.active.ActiveSkillTestBase;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * 全神贯注技能测试
 * 技能效果：自身暴击率提升x%，暴击伤害提升y%
 */
public class ActiveSkill_FullConcentrationTest extends ActiveSkillTestBase {

    @Test
    public void testFullConcentrationLevel1() {
        assertConcentrationBonuses(1, 0.04f, 0.05f);
        assertLogContains(LogType.BUFF, "【全神贯注】");
    }

    @Test
    public void testFullConcentrationLevel3() {
        assertConcentrationBonuses(3, 0.12f, 0.15f);
    }

    @Test
    public void testFullConcentrationLevel5() {
        assertConcentrationBonuses(5, 0.20f, 0.25f);
    }

    private void assertConcentrationBonuses(int level, float rateBonus, float damageBonus) {
        float critRateBefore = testPlayer.getFinalAttributes().physicalCritRate;
        float critDamageBefore = testPlayer.getFinalAttributes().physicalCritDmg;
        ActiveSkill skill = createSkill("full_concentration", level);

        battleManager.executeSkill(testPlayer, skill, java.util.Collections.emptyList(), battleContext);

        assertEquals(critRateBefore + rateBonus, testPlayer.getFinalAttributes().physicalCritRate, 0.0001f);
        assertEquals(critDamageBefore + damageBonus, testPlayer.getFinalAttributes().physicalCritDmg, 0.0001f);
    }

    /**
     * 测试buff是否正确添加
     */
    @Test
    public void testFullConcentrationBuffsAdded() {
        // Given
        ActiveSkill fullConcentration = createSkill("full_concentration", 1);

        // When - 施放技能
        battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);

        // Then - 验证暴击率提升buff存在
        AttributeBuff critRateBuff = (AttributeBuff) testPlayer.getActiveBuffList().stream()
                .filter(buff -> buff instanceof AttributeBuff)
                .filter(buff -> buff.getBuffId().equals("full_concentration_crit_rate"))
                .findFirst()
                .orElse(null);

        assertNotNull("应该有暴击率提升buff", critRateBuff);
        assertFalse("暴击率增益不能驱散", critRateBuff.isDispellable());

        // 验证暴击伤害提升buff存在
        AttributeBuff critDamageBuff = (AttributeBuff) testPlayer.getActiveBuffList().stream()
                .filter(buff -> buff instanceof AttributeBuff)
                .filter(buff -> buff.getBuffId().equals("full_concentration_crit_damage"))
                .findFirst()
                .orElse(null);

        assertNotNull("应该有暴击伤害提升buff", critDamageBuff);
        assertFalse("暴击伤害增益不能驱散", critDamageBuff.isDispellable());

        printBattleLogs();
    }

    @Test
    public void testFullConcentrationPersistsAcrossRounds() {
        float critRateBefore = testPlayer.getFinalAttributes().physicalCritRate;
        float critDamageBefore = testPlayer.getFinalAttributes().physicalCritDmg;
        ActiveSkill skill = createSkill("full_concentration", 1);
        battleManager.executeSkill(testPlayer, skill, java.util.Collections.emptyList(), battleContext);

        BuffManager buffs = BuffManager.getInstance(context);
        buffs.tickBuffs(testPlayer);
        buffs.tickBuffs(testPlayer);

        assertEquals(critRateBefore + 0.04f, testPlayer.getFinalAttributes().physicalCritRate, 0.0001f);
        assertEquals(critDamageBefore + 0.05f, testPlayer.getFinalAttributes().physicalCritDmg, 0.0001f);
    }

    /**
     * 测试buff效果确实生效
     */
    @Test
    public void testFullConcentrationBuffEffectiveness() {
        // Given
        ActiveSkill fullConcentration = createSkill("full_concentration", 1);

        // 记录初始暴击率和暴击伤害
        float initialCritRate = testPlayer.getFinalAttributes().physicalCritRate;
        float initialCritDmg = testPlayer.getFinalAttributes().physicalCritDmg;

        // When - 施放技能
        battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);

        // Then - 验证暴击率和暴击伤害确实改变了
        float currentCritRate = testPlayer.getFinalAttributes().physicalCritRate;
        float currentCritDmg = testPlayer.getFinalAttributes().physicalCritDmg;

        assertNotEquals("暴击率应该改变", initialCritRate, currentCritRate);
        assertNotEquals("暴击伤害应该改变", initialCritDmg, currentCritDmg);

        printBattleLogs();
    }

    /**
     * 测试对自身施放（无目标）
     */
    @Test
    public void testFullConcentrationSelfTarget() {
        // Given
        ActiveSkill fullConcentration = createSkill("full_concentration", 1);

        // When - 对自身施放技能（空目标列表）
        battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);

        // Then - 验证buff添加到施法者
        AttributeBuff critRateBuff = (AttributeBuff) testPlayer.getActiveBuffList().stream()
                .filter(buff -> buff instanceof AttributeBuff)
                .filter(buff -> buff.getBuffId().equals("full_concentration_crit_rate"))
                .findFirst()
                .orElse(null);

        assertNotNull("应该有暴击率提升buff", critRateBuff);

        printBattleLogs();
    }

    /**
     * 测试多次施放不重复添加buff
     */
    @Test
    public void testFullConcentrationNoDuplicateBuffs() {
        // Given
        ActiveSkill fullConcentration = createSkill("full_concentration", 1);

        // When - 施放技能两次
        battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);
        battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);

        // Then - 应该不会重复添加buff
        long critRateBuffCount = testPlayer.getActiveBuffList().stream()
                .filter(buff -> buff instanceof AttributeBuff)
                .filter(buff -> buff.getBuffId().equals("full_concentration_crit_rate"))
                .count();

        long critDamageBuffCount = testPlayer.getActiveBuffList().stream()
                .filter(buff -> buff instanceof AttributeBuff)
                .filter(buff -> buff.getBuffId().equals("full_concentration_crit_damage"))
                .count();

        assertEquals("应该只有1个暴击率buff", 1, critRateBuffCount);
        assertEquals("应该只有1个暴击伤害buff", 1, critDamageBuffCount);

        printBattleLogs();
    }

    /**
     * 测试MP消耗
     */
    @Test
    public void testFullConcentrationMpCost() {
        // Given
        ActiveSkill fullConcentration = createSkill("full_concentration", 1);
        int mpBefore = testPlayer.getCurrentMp();

        // When - 施放技能
        battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);

        // Then - 验证MP消耗
        int mpAfter = testPlayer.getCurrentMp();
        int mpCost = mpBefore - mpAfter;
        assertEquals("应该消耗5点MP", 5, mpCost);

        printBattleLogs();
    }

    /**
     * 测试不同等级的MP消耗
     */
    @Test
    public void testFullConcentrationMpCostDifferentLevels() {
        int[] expectedMpCosts = {5, 5, 6, 6, 7};

        for (int level = 1; level <= 5; level++) {
            // 重置MP
            testPlayer.setCurrentMp(testPlayer.getFinalAttributes().maxMp);

            ActiveSkill fullConcentration = createSkill("full_concentration", level);
            int mpBefore = testPlayer.getCurrentMp();

            // When - 施放技能
            battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);

            // Then - 验证MP消耗
            int mpAfter = testPlayer.getCurrentMp();
            int mpCost = mpBefore - mpAfter;

            System.out.println("等级" + level + "，MP消耗：" + mpCost + "，预期：" + expectedMpCosts[level - 1]);
            assertEquals("等级" + level + "的MP消耗不正确", expectedMpCosts[level - 1], mpCost);
        }

        printBattleLogs();
    }

    /**
     * 测试暴击属性提升
     */
    @Test
    public void testFullConcentrationCritAttributes() {
        // Given
        ActiveSkill fullConcentration = createSkill("full_concentration", 1);

        // 设置较低的初始暴击率以便观察提升效果
        testPlayer.getBaseAttributes().physicalCritRate = 0.1f;
        testPlayer.markAttributeCacheDirty();

        float initialCritRate = testPlayer.getFinalAttributes().physicalCritRate;

        // When - 施放技能
        battleManager.executeSkill(testPlayer, fullConcentration, java.util.Arrays.asList(), battleContext);

        // Then - 验证暴击率提升
        float finalCritRate = testPlayer.getFinalAttributes().physicalCritRate;
        assertTrue("暴击率应该提升", finalCritRate > initialCritRate);

        printBattleLogs();
    }
}
