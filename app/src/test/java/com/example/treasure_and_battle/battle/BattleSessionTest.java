package com.example.treasure_and_battle.battle;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerThornsAffix;
import com.example.treasure_and_battle.battle.BattleContext.BattleResult;
import com.example.treasure_and_battle.battle.BattleContext.SurpriseDirection;
import com.example.treasure_and_battle.battle.action.ActionIntent;
import com.example.treasure_and_battle.battle.action.BattleAction;
import com.example.treasure_and_battle.battle.damage.DamageConfig;
import com.example.treasure_and_battle.battle.damage.DamageSource;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.battle.BattleManager;
import com.example.treasure_and_battle.manager.battle.DamageManager;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.model.attribute.AttributeSet;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.common.TriggerType;
import com.example.treasure_and_battle.model.entity.BattleEntity;
import com.example.treasure_and_battle.model.entity.Monster;
import com.example.treasure_and_battle.model.entity.Player;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.model.item.equip.EquipCategory;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.equip.EquipSlot;
import com.example.treasure_and_battle.model.profession.ProfessionType;
import com.example.treasure_and_battle.model.skill.SkillRangeType;
import com.example.treasure_and_battle.model.skill.SkillTemplate;
import com.example.treasure_and_battle.model.skill.SkillType;
import com.example.treasure_and_battle.skill.active.ActiveSkill;
import com.example.treasure_and_battle.skill.passive.PassiveSkill;
import com.example.treasure_and_battle.utils.RandomUtils;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class BattleSessionTest {
    private Context context;
    private BattleManager manager;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.application;
        manager = BattleManager.getInstance(context);
        RandomUtils.setSeed(123456L);
    }

    @Test
    public void openingTriggerRunsBeforeRoundAndOnlyOnce() {
        Player player = makePlayer();
        List<String> stages = new ArrayList<>();
        player.addPassiveSkill(recordStages(stages));
        BattleContext session = manager.prepareBattle(
                player, Collections.singletonList(makeMonster("enemy", 5, 1)), SurpriseDirection.NONE);

        assertTrue(stages.isEmpty());
        assertTrue(manager.beginBattle(session));
        assertTrue(manager.beginBattle(session));
        manager.dispatchOnBattleStart(session);

        assertEquals(Arrays.asList("battle:0", "round:1"), stages);
    }

    @Test
    public void automaticBattleUsesSameOpeningTriggerAndSettlesOnce() {
        Player player = makePlayer();
        List<String> stages = new ArrayList<>();
        player.addPassiveSkill(recordStages(stages));
        Monster fragile = makeMonster("fragile", 1, 0);
        fragile.setCurrentHp(1);
        BattleContext session = manager.startBattle(player, Collections.singletonList(fragile), SurpriseDirection.NONE);

        assertEquals(Arrays.asList("battle:0", "round:1"), stages);
        assertEquals(BattleResult.VICTORY, session.battleResult);
        assertTrue(session.rewardGold > 0);
        assertFalse(manager.settleBattleResult(session));
    }

    @Test
    public void steppedAndDrainedCommandsProduceTheSameReplay() {
        BattleContext stepped = replayOnePlayerTurn(true);
        BattleContext drained = replayOnePlayerTurn(false);

        assertTrue(stepped.isPlayerTurn);
        assertTrue(drained.isPlayerTurn);
        assertEquals(2, stepped.currentRound);
        assertEquals(stepped.currentRound, drained.currentRound);
        assertEquals(stepped.actionOrderIndex, drained.actionOrderIndex);
        assertEquals(stepped.player.getCurrentHp(), drained.player.getCurrentHp());
        assertEquals(stepped.monsters.get(1).getCurrentHp(), drained.monsters.get(1).getCurrentHp());
        assertEquals(stepped.battleLogs.stream().map(Object::toString).collect(Collectors.toList()),
                drained.battleLogs.stream().map(Object::toString).collect(Collectors.toList()));
    }

    @Test
    public void fallbackAttackIsCommittedOnceAndZeroApMonsterHandsOff() {
        Player player = makePlayer();
        Monster emptyIntents = makeMonster("fallback", 60, 2);
        Monster noAp = makeMonster("no-ap", 50, 0);
        BattleContext session = manager.prepareBattle(
                player, Arrays.asList(emptyIntents, noAp), SurpriseDirection.NONE);
        assertTrue(manager.beginBattle(session));
        int hpBefore = player.getCurrentHp();

        assertSame(emptyIntents, manager.advanceBattle(session));
        int actualDamage = session.finalDamage;
        assertTrue(actualDamage > 0);
        assertEquals(hpBefore - actualDamage, player.getCurrentHp());
        assertEquals(1, emptyIntents.getCurrentActionPoints());
        assertNull(manager.advanceBattle(session));
        assertTrue(session.isPlayerTurn);
        assertEquals(hpBefore - actualDamage, player.getCurrentHp());
        assertEquals(0, noAp.getCurrentActionPoints());

        // The synchronous entry must use the same fallback and still yield.
        BattleContext drained = manager.bootstrapBattleForUi(makePlayer(),
                Collections.singletonList(makeMonster("fallback", 60, 2)), SurpriseDirection.NONE);
        assertTrue(drained.isPlayerTurn);
        assertEquals(1, drained.monsters.get(0).getCurrentActionPoints());
    }

    @Test
    public void preparedActionIsNotOverwrittenBeforeSubmission() {
        Player player = makePlayer();
        Monster fast = makeMonster("fast", 50, 2);
        addBasicIntent(fast);
        BattleContext session = manager.prepareBattle(
                player, Collections.singletonList(fast), SurpriseDirection.NONE);
        assertTrue(manager.beginBattle(session));
        int hpBefore = player.getCurrentHp();

        assertSame(fast, manager.stepOneMonsterAction(session));
        BattleAction pending = session.pendingMonsterAction;
        assertNotNull(pending);
        assertSame(fast, manager.stepOneMonsterAction(session));
        assertSame(pending, session.pendingMonsterAction);
        assertEquals(hpBefore, player.getCurrentHp());

        manager.executePendingMonsterAction(session);
        int hpAfterFirst = player.getCurrentHp();
        assertTrue(hpAfterFirst < hpBefore);
        manager.executePendingMonsterAction(session);
        assertEquals(hpAfterFirst, player.getCurrentHp());
        assertEquals(1, fast.getCurrentActionPoints());
        assertSame(fast, manager.advanceBattle(session));
        assertEquals(0, fast.getCurrentActionPoints());
        assertNull(manager.advanceBattle(session));
        assertTrue(session.isPlayerTurn);
    }

    @Test
    public void winningRewardsAndLootAreSettledExactlyOnce() {
        Player player = makePlayer();
        Monster enemy = makeMonster("weak", 5, 1);
        enemy.setCurrentHp(1);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);

        assertFalse(manager.settleBattleResult(session));
        assertTrue(manager.submitPlayerAttack(session, enemy));
        assertEquals(BattleResult.VICTORY, session.battleResult);
        int beforeGold = player.owner.getGold();
        assertTrue(manager.settleBattleResult(session));
        List<Item> drops = session.pendingLoot;
        int logCount = session.battleLogs.size();

        assertFalse(manager.settleBattleResult(session));
        assertEquals(beforeGold + session.rewardGold, player.owner.getGold());
        assertSame(drops, session.pendingLoot);
        assertEquals(logCount, session.battleLogs.size());
    }

    @Test
    public void finishingPreservesEscapeResultAndCanOnlyDeductGoldOnce() {
        Player player = makePlayer();
        player.owner.addGold(100);
        Monster enemy = makeMonster("enemy", 5, 1);
        BattleContext defeated = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);
        int gold = player.owner.getGold();
        manager.finishBattle(defeated, BattleResult.DEFEAT);

        assertTrue(manager.settleBattleResult(defeated));
        assertFalse(manager.settleBattleResult(defeated));
        assertEquals(gold - gold / 2, player.owner.getGold());

        BattleContext escaped = manager.prepareBattle(
                makePlayer(), Collections.emptyList(), SurpriseDirection.NONE);
        manager.finishBattle(escaped, BattleResult.ESCAPED);
        manager.checkDeath(escaped);
        assertEquals(BattleResult.ESCAPED, escaped.battleResult);
    }

    @Test
    public void validBattleItemAppliesAndConsumesExactlyOnceWithoutAnimation() {
        Player player = makePlayer();
        player.setCurrentHp(60);
        ConsumableItem healing = potion(heal(25));
        assertTrue(InventoryManager.addItem(player.owner.getBagItems(), healing));
        BattleContext session = manager.bootstrapBattleForUi(player,
                Collections.singletonList(makeMonster("enemy", 5, 1)), SurpriseDirection.NONE);
        int ap = player.getCurrentActionPoints();

        assertTrue(manager.submitPlayerItem(session, healing, null));
        assertEquals(85, player.getCurrentHp());
        assertEquals(ap - 1, player.getCurrentActionPoints());
        assertFalse(player.owner.getBagItems().contains(healing));
        assertFalse(manager.submitPlayerItem(session, healing, null));
        assertEquals(ap - 1, player.getCurrentActionPoints());
    }

    @Test
    public void rejectedItemChangesNeitherResourcesNorEarlierEffects() {
        Player player = makePlayer();
        player.setCurrentHp(60);
        ConsumableItem invalid = potion(heal(25), null);
        assertTrue(InventoryManager.addItem(player.owner.getBagItems(), invalid));
        BattleContext session = manager.bootstrapBattleForUi(player,
                Collections.singletonList(makeMonster("enemy", 5, 1)), SurpriseDirection.NONE);
        int ap = player.getCurrentActionPoints();

        assertFalse(manager.submitPlayerItem(session, null, null));
        assertFalse(manager.submitPlayerItem(session, invalid, null));
        assertEquals(60, player.getCurrentHp());
        assertEquals(ap, player.getCurrentActionPoints());
        assertTrue(player.owner.getBagItems().contains(invalid));
    }

    @Test
    public void rejectedTurnOrInvalidTargetDoesNotDamageOrSpendAp() {
        Player player = makePlayer();
        Monster enemy = makeMonster("enemy", 60, 1);
        Monster foreign = makeMonster("foreign", 60, 1);
        BattleContext session = manager.bootstrapBattleForUi(player,
                Collections.singletonList(enemy), SurpriseDirection.NONE, false);
        int ap = player.getCurrentActionPoints();
        int enemyHp = enemy.getCurrentHp();
        int foreignHp = foreign.getCurrentHp();

        assertFalse(manager.endPlayerTurn(session));
        assertFalse(manager.submitPlayerAttack(session, enemy));
        manager.runMonsterTurnsUntilPlayerTurn(session);
        assertFalse(manager.submitPlayerAttack(session, foreign));
        assertEquals(ap, player.getCurrentActionPoints());
        assertEquals(enemyHp, enemy.getCurrentHp());
        assertEquals(foreignHp, foreign.getCurrentHp());
    }

    @Test
    public void freeSingleTargetSkillUsesTheChosenEnemyAndPreservesManualTurnEnd() {
        Player player = makePlayer();
        Monster first = makeMonster("first", 10, 1);
        Monster selected = makeMonster("selected", 5, 1);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Arrays.asList(first, selected), SurpriseDirection.NONE);
        player.setCurrentActionPoints(0);

        SkillTemplate template = new SkillTemplate();
        template.setSkillType(SkillType.ACTIVE);
        template.setSkillRangeType(SkillRangeType.SINGLE_ENEMY);
        template.setSkillName("direct hit");
        ActiveSkill skill = new ActiveSkill(template) {
            @Override
            public void onCast(BattleEntity caster, List<BattleEntity> targets, BattleManager battleManager) {
                battleManager.dealPiercingDamage(caster, targets.get(0), 30, battleManager.getContext());
            }
        };

        assertTrue(manager.submitPlayerSkill(session, skill, selected));
        assertEquals(200, first.getCurrentHp());
        assertEquals(170, selected.getCurrentHp());
        assertTrue(session.isPlayerTurn);
        assertTrue(manager.endPlayerTurn(session));
        assertFalse(manager.endPlayerTurn(session));
    }

    @Test
    public void singleTargetItemRejectsAbsentTargetAndHitsChosenEnemy() {
        Player player = makePlayer();
        Monster first = makeMonster("first", 10, 1);
        Monster selected = makeMonster("selected", 5, 1);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Arrays.asList(first, selected), SurpriseDirection.NONE);
        ConsumableItem.Effect damage = new ConsumableItem.Effect(ConsumableItem.EffectType.DAMAGE);
        damage.value = 25;
        damage.valueType = "FIXED";
        ConsumableItem item = potion(damage);
        assertTrue(InventoryManager.addItem(player.owner.getBagItems(), item));
        int apBefore = player.getCurrentActionPoints();

        assertFalse(manager.submitPlayerItem(session, item, null));
        assertEquals(apBefore, player.getCurrentActionPoints());
        assertTrue(manager.submitPlayerItem(session, item, selected));
        assertEquals(apBefore - 1, player.getCurrentActionPoints());
        assertEquals(200, first.getCurrentHp());
        assertEquals(175, selected.getCurrentHp());
        assertFalse(player.owner.getBagItems().contains(item));
    }

    @Test
    public void thornsDamageCannotOverwriteTheEnclosingHit() {
        Player player = makePlayer();
        Monster enemy = makeMonster("enemy", 5, 1);
        EquipItem armor = new EquipItem("armor", "Armor", Rarity.COMMON, 5, 1, EquipSlot.CHEST);
        armor.getAffixes().add(new EquipTriggerThornsAffix(6007, "荆棘", "反弹 %.0f%%", Rarity.RARE,
                TriggerType.ON_AFTER_DAMAGE_TAKEN, new EquipCategory[]{EquipCategory.ARMOR}, 0.5f));
        player.equip(armor);
        BattleContext session = new BattleContext(player, enemy, SurpriseDirection.NONE);
        int playerHp = player.getCurrentHp();
        int enemyHp = enemy.getCurrentHp();

        int originalDamage = DamageManager.getInstance(context).dealDamage(
                DamageConfig.piercing(DamageSource.PIERCING), enemy, player, 40, session);

        assertEquals(40, originalDamage);
        assertEquals(playerHp - 40, player.getCurrentHp());
        assertEquals(enemyHp - 20, enemy.getCurrentHp());
        assertEquals(40, session.finalDamage);
        assertSame(enemy, session.currentActor);
        assertSame(player, session.currentTarget);
        assertEquals(DamageSource.PIERCING, session.damageSource);
    }

    private BattleContext replayOnePlayerTurn(boolean step) {
        RandomUtils.setSeed(123456L);
        Player player = makePlayer();
        Monster fast = makeMonster("fast", 60, 2);
        Monster slow = makeMonster("slow", 5, 1);
        addBasicIntent(fast);
        addBasicIntent(slow);
        BattleContext session = manager.prepareBattle(player, Arrays.asList(fast, slow), SurpriseDirection.NONE);
        advanceToPlayer(session, step);
        assertTrue(manager.submitPlayerAttack(session, slow));
        assertTrue(manager.endPlayerTurn(session));
        advanceToPlayer(session, step);
        return session;
    }

    private void advanceToPlayer(BattleContext session, boolean step) {
        if (step) {
            for (int i = 0; i < 10; i++) {
                if (manager.advanceBattle(session) == null) return;
            }
            throw new AssertionError("Battle did not reach player input");
        }
        manager.runMonsterTurnsUntilPlayerTurn(session);
    }

    private Player makePlayer() {
        Player player = new Player("hero", context);
        player.owner = new Character(0, "hero", ProfessionType.WARRIOR, context);
        initAttributes(player, 30, 3, 300, 30);
        return player;
    }

    private Monster makeMonster(String id, int speed, int ap) {
        Monster monster = new Monster(id, id, 1, Rarity.COMMON, 5, 5, 5, 5, 5, 5,
                20, 10, 1f, 1f, 1f, 1f, context);
        initAttributes(monster, speed, ap, 200, 15);
        return monster;
    }

    private void initAttributes(BattleEntity entity, int speed, int ap, int hp, int attack) {
        AttributeSet attributes = entity.getBaseAttributes();
        attributes.speed = speed;
        attributes.maxActionPoints = ap;
        attributes.maxHp = hp;
        attributes.physicalAtk = attack;
        attributes.physicalDef = 0;
        attributes.hitRate = 1f;
        attributes.dodgeRate = 0f;
        attributes.physicalCritRate = 0f;
        entity.markAttributeCacheDirty();
        entity.setCurrentHp(hp);
    }

    private void addBasicIntent(Monster monster) {
        monster.addIntent(new ActionIntent("普攻", "", ActionIntent.IntentType.ATTACK,
                1, 0, 1f, 1, 1, -1f, -1f, null));
    }

    private static PassiveSkill recordStages(List<String> stages) {
        SkillTemplate template = new SkillTemplate();
        template.setSkillType(SkillType.PASSIVE);
        template.setSkillName("recordStages");
        template.setSkillTriggerTypes(Arrays.asList(TriggerType.ON_BATTLE_START, TriggerType.ON_ROUND_START));
        return new PassiveSkill(template) {
            @Override
            public void onBattleStart(BattleEntity owner, BattleContext battle) {
                stages.add("battle:" + battle.currentRound);
            }

            @Override
            public void onRoundStart(BattleEntity owner, BattleContext battle) {
                stages.add("round:" + battle.currentRound);
            }
        };
    }

    private static ConsumableItem.Effect heal(float value) {
        ConsumableItem.Effect effect = new ConsumableItem.Effect(ConsumableItem.EffectType.HEAL_HP);
        effect.value = value;
        effect.valueType = "FIXED";
        return effect;
    }

    private static ConsumableItem potion(ConsumableItem.Effect... effects) {
        ConsumableItem potion = new ConsumableItem("potion", "potion", Rarity.COMMON,
                10, 5, true, true, Arrays.asList(effects), "");
        potion.setCount(1);
        return potion;
    }
}
