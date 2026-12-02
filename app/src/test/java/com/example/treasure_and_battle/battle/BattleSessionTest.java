package com.example.treasure_and_battle.battle;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerThornsAffix;
import com.example.treasure_and_battle.affix.impl.monster.trigger.MonsterTriggerOnDeathExplodeAffix;
import com.example.treasure_and_battle.buff.impl.control.FrozenDebuff;
import com.example.treasure_and_battle.buff.impl.periodic.BurningDebuff;
import com.example.treasure_and_battle.battle.BattleContext.BattleResult;
import com.example.treasure_and_battle.battle.BattleContext.RevealedIntent;
import com.example.treasure_and_battle.battle.BattleContext.SurpriseDirection;
import com.example.treasure_and_battle.battle.action.ActionIntent;
import com.example.treasure_and_battle.battle.action.BattleAction;
import com.example.treasure_and_battle.battle.damage.DamageConfig;
import com.example.treasure_and_battle.battle.damage.DamageSource;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.battle.BattleManager;
import com.example.treasure_and_battle.manager.battle.BuffManager;
import com.example.treasure_and_battle.manager.battle.DamageManager;
import com.example.treasure_and_battle.manager.battle.MonsterManager;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.manager.item.ItemManager;
import com.example.treasure_and_battle.manager.skill.SkillManager;
import com.example.treasure_and_battle.model.attribute.AttributeSet;
import com.example.treasure_and_battle.model.buff.BuffType;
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
import com.example.treasure_and_battle.skill.Skill;
import com.example.treasure_and_battle.skill.SkillTree;
import com.example.treasure_and_battle.skill.active.ActiveSkill;
import com.example.treasure_and_battle.skill.passive.PassiveSkill;
import com.example.treasure_and_battle.skill.passive.mage.PassiveSkill_ReviveOnce;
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

    @Test
    public void freezeBeforeAnEnemyTurnSkipsItAndConsumesOneTurn() {
        Player player = makePlayer();
        Monster enemy = makeMonster("slow", 5, 1);
        addBasicIntent(enemy);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);
        List<RevealedIntent> intents = session.monsterRevealedIntents.get(enemy.getBattleKey());
        int before = player.getCurrentHp();

        freeze(enemy);
        assertTrue(manager.endPlayerTurn(session));
        assertNull(manager.advanceBattle(session));
        assertEquals(RevealedIntent.Resolution.SKIPPED, intents.get(0).resolution);
        assertEquals(before, player.getCurrentHp());
        assertFalse(BuffManager.isFrozen(enemy));

        assertTrue(manager.endPlayerTurn(session));
        assertSame(enemy, manager.advanceBattle(session));
        assertTrue(player.getCurrentHp() < before);
    }

    @Test
    public void freezeAfterAnEnemyAlreadyActedSurvivesTheRoundBoundary() {
        Player player = makePlayer();
        Monster enemy = makeMonster("fast", 80, 1);
        addBasicIntent(enemy);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);
        int before = player.getCurrentHp();

        freeze(enemy);
        assertTrue(manager.endPlayerTurn(session));
        assertNull(manager.advanceBattle(session));
        assertEquals(2, session.currentRound);
        assertEquals(before, player.getCurrentHp());
        assertFalse(BuffManager.isFrozen(enemy));

        assertTrue(manager.endPlayerTurn(session));
        assertSame(enemy, manager.advanceBattle(session));
        assertTrue(player.getCurrentHp() < before);
    }

    @Test
    public void frozenPlayerCommandsCannotSpendResources() {
        Player player = makePlayer();
        Monster enemy = makeMonster("slow", 5, 0);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);
        ConsumableItem healing = potion(heal(25));
        assertTrue(InventoryManager.addItem(player.owner.getBagItems(), healing));
        ActiveSkill skill = (ActiveSkill) SkillManager.getInstance(context).createSkillBySkillId("slash", 1);
        int enemyHp = enemy.getCurrentHp();
        int ap = player.getCurrentActionPoints();

        freeze(player);
        assertFalse(manager.submitPlayerAttack(session, enemy));
        assertFalse(manager.submitPlayerItem(session, healing, null));
        assertFalse(manager.submitPlayerSkill(session, skill, enemy));
        assertFalse(manager.executePlayerEscape(session));
        assertTrue(player.owner.getBagItems().contains(healing));
        assertEquals(ap, player.getCurrentActionPoints());
        assertEquals(enemyHp, enemy.getCurrentHp());
        assertTrue(manager.endPlayerTurn(session));
        assertFalse(BuffManager.isFrozen(player));
    }

    @Test
    public void monsterPlansCooldownSkillOnlyOnceAndSeparatesSkippedIntent() {
        Player player = makePlayer();
        Monster enemy = MonsterManager.getInstance(context).createMonsterWithoutAffixes(3001);
        initAttributes(enemy, 80, 2, 200, 15);
        enemy.setIntentPool(Arrays.asList(
                new ActionIntent("Attack", "", ActionIntent.IntentType.ATTACK, 1, 0, 1.0, 1),
                new ActionIntent("Throw Sand", "", ActionIntent.IntentType.SKILL, 1, 0, 1.0,
                        1, 1, -1f, -1f, "monster_throw_sand")));
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE, false);
        List<RevealedIntent> intents = session.monsterRevealedIntents.get(enemy.getBattleKey());
        assertEquals(2, intents.size());
        assertEquals("monster_throw_sand", intents.get(0).intent.getActionRefId());
        assertEquals(ActionIntent.IntentType.ATTACK, intents.get(1).intent.getType());

        // The skill becomes unavailable between planning and execution.
        enemy.getMonsterSkill("monster_throw_sand").resetCooldown();
        assertSame(enemy, manager.advanceBattle(session));
        assertEquals(RevealedIntent.Resolution.SKIPPED, intents.get(0).resolution);
        assertEquals(2, enemy.getCurrentActionPoints());
        assertSame(enemy, manager.advanceBattle(session));
        assertEquals(RevealedIntent.Resolution.EXECUTED, intents.get(1).resolution);
        assertEquals(1, enemy.getCurrentActionPoints());
    }

    @Test
    public void twoNormalEncountersUseFreshCooldownAndReviveState() {
        Character mage = new Character(23, "mage", ProfessionType.MAGE, context);
        SkillTree passive = mage.getProfession().getPassiveSkillTree();
        assertTrue(passive.levelUpSkill("tough_guard"));
        for (int rank = 1; rank <= 4; rank++) assertTrue(passive.levelUpSkill("purify"));
        for (int rank = 1; rank <= 5; rank++) assertTrue(passive.levelUpSkill("glow_protect"));
        assertTrue(passive.levelUpSkill("revive_once"));
        SkillTree active = mage.getProfession().getActiveSkillTree();
        assertTrue(active.levelUpSkill("regulate_breath"));
        Skill learnedRevive = passive.getLearnedSkill("revive_once");
        Skill learnedHeal = active.getLearnedSkill("regulate_breath");

        Player first = mage.generatePlayer();
        Monster enemy = makeMonster("first", 1, 1);
        initAttributes(enemy, 1, 1, 200, 50);
        List<BattleEntity> kills = recordKills(enemy);
        BattleContext firstBattle = manager.bootstrapBattleForUi(
                first, Collections.singletonList(enemy), SurpriseDirection.NONE);
        ActiveSkill healSkill = first.getActiveSkillList().get(0);
        PassiveSkill_ReviveOnce firstRevive = getRevive(first);
        assertTrue(manager.submitPlayerSkill(firstBattle, healSkill, null));
        assertEquals(2, healSkill.getCurrentCooldown());
        assertEquals(0, ((ActiveSkill) learnedHeal).getCurrentCooldown());

        assertTrue(manager.endPlayerTurn(firstBattle));
        assertSame(enemy, manager.advanceBattle(firstBattle));
        assertTrue(firstRevive.isHasTriggered());
        assertEquals(3, first.getCurrentHp());
        assertTrue(kills.isEmpty());
        assertFalse(firstBattle.isBattleEnded);

        Player second = mage.generatePlayer();
        ActiveSkill secondHeal = second.getActiveSkillList().get(0);
        PassiveSkill_ReviveOnce secondRevive = getRevive(second);
        assertNotSame(firstRevive, secondRevive);
        assertNotSame(healSkill, secondHeal);
        assertEquals(2, healSkill.getCurrentCooldown());
        assertEquals(0, secondHeal.getCurrentCooldown());
        assertFalse(secondRevive.isHasTriggered());
        assertFalse(((PassiveSkill_ReviveOnce) learnedRevive).isHasTriggered());

        assertNull(manager.advanceBattle(firstBattle));
        assertTrue(manager.endPlayerTurn(firstBattle));
        assertSame(enemy, manager.advanceBattle(firstBattle));
        assertEquals(BattleResult.DEFEAT, firstBattle.battleResult);
        assertEquals(Collections.singletonList(first), kills);

        Monster secondEnemy = makeMonster("second", 1, 1);
        initAttributes(secondEnemy, 1, 1, 200, 50);
        BattleContext secondBattle = manager.bootstrapBattleForUi(
                second, Collections.singletonList(secondEnemy), SurpriseDirection.NONE);
        assertTrue(manager.endPlayerTurn(secondBattle));
        assertSame(secondEnemy, manager.advanceBattle(secondBattle));
        assertTrue(secondRevive.isHasTriggered());
        assertEquals(3, second.getCurrentHp());
        assertFalse(secondBattle.isBattleEnded);
    }

    @Test
    public void lethalPeriodicDamageWithoutActorStillAllowsRevive() {
        Player player = makePlayer();
        player.addPassiveSkill((PassiveSkill) SkillManager.getInstance(context).createSkillBySkillId("revive_once", 1));
        Monster enemy = makeMonster("no-ap", 5, 0);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);
        player.setCurrentHp(1);
        BurningDebuff burn = new BurningDebuff("test_burn", "燃烧", "", BuffType.DEBUFF,
                true, -1, 20, true, 1f);
        burn.setStack(20);
        BuffManager.getInstance(context).addBuff(player, burn);

        assertTrue(manager.endPlayerTurn(session));
        assertNull(manager.advanceBattle(session));
        assertFalse(session.isBattleEnded);
        assertEquals(45, player.getCurrentHp());
    }

    @Test
    public void twoHitSlashTriggersKillAndExplosionOnce() {
        Player player = makePlayer();
        Monster enemy = explodingMonster();
        List<BattleEntity> kills = recordKills(player);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);
        ActiveSkill slash = (ActiveSkill) SkillManager.getInstance(context).createSkillBySkillId("slash", 3);
        int before = player.getCurrentHp();

        assertTrue(manager.submitPlayerSkill(session, slash, enemy));
        assertEquals(BattleResult.VICTORY, session.battleResult);
        assertEquals(Collections.singletonList(enemy), kills);
        assertEquals(1, explosionCount(session));
        assertTrue(player.getCurrentHp() < before);
    }

    @Test
    public void fireBombCreditsThrowerAndTriggersDeathExplosion() {
        Player player = makePlayer();
        Monster enemy = explodingMonster();
        List<BattleEntity> kills = recordKills(player);
        BattleContext session = manager.bootstrapBattleForUi(
                player, Collections.singletonList(enemy), SurpriseDirection.NONE);
        ConsumableItem bomb = ItemManager.getInstance(context).createConsumable("bomb_fire");
        assertTrue(InventoryManager.addItem(player.owner.getBagItems(), bomb));
        int before = player.getCurrentHp();

        assertTrue(manager.submitPlayerItem(session, bomb, null));
        assertEquals(Collections.singletonList(enemy), kills);
        assertEquals(1, explosionCount(session));
        assertTrue(player.getCurrentHp() < before);
        assertEquals(BattleResult.VICTORY, session.battleResult);
    }

    private static PassiveSkill_ReviveOnce getRevive(Player player) {
        return player.getPassiveSkillList().stream()
                .filter(PassiveSkill_ReviveOnce.class::isInstance)
                .map(PassiveSkill_ReviveOnce.class::cast)
                .findFirst().orElseThrow(AssertionError::new);
    }

    private void freeze(BattleEntity target) {
        BuffManager.getInstance(context).addBuff(target,
                new FrozenDebuff("test_freeze", "冻结", "", BuffType.DEBUFF, false, 1, 1, false, 0f));
    }

    private Monster explodingMonster() {
        Monster enemy = makeMonster("exploding", 5, 1);
        enemy.setCurrentHp(1);
        enemy.addAffix(new MonsterTriggerOnDeathExplodeAffix(6007, "自爆", "", Rarity.RARE,
                TriggerType.ON_DEATH, 0.1f));
        return enemy;
    }

    private static long explosionCount(BattleContext session) {
        return session.battleLogs.stream()
                .filter(log -> log.getFormattedMessage().contains("自爆对"))
                .count();
    }

    private static List<BattleEntity> recordKills(BattleEntity actor) {
        List<BattleEntity> kills = new ArrayList<>();
        SkillTemplate template = new SkillTemplate();
        template.setSkillType(SkillType.PASSIVE);
        template.setSkillTriggerTypes(Collections.singletonList(TriggerType.ON_KILL));
        template.setSkillName("kill observer");
        actor.addPassiveSkill(new PassiveSkill(template) {
            @Override
            public void onKill(BattleEntity owner, BattleEntity target, BattleContext ctx) {
                kills.add(target);
            }
        });
        return kills;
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
