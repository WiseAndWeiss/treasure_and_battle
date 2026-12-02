package com.example.treasure_and_battle.manager.battle;

import android.content.Context;

import androidx.annotation.Nullable;

import com.example.treasure_and_battle.battle.RewardCalculator;
import com.example.treasure_and_battle.battle.action.BattleAction;
import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.BattleContext.RevealedIntent;
import com.example.treasure_and_battle.battle.BattleContext.SurpriseDirection;
import com.example.treasure_and_battle.battle.damage.DamageConfig;
import com.example.treasure_and_battle.battle.EscapeCalculator;
import com.example.treasure_and_battle.battle.SkillTargetResolver;
import com.example.treasure_and_battle.battle.log.LogType;
import com.example.treasure_and_battle.model.entity.BattleEntity;
import com.example.treasure_and_battle.model.entity.Player;
import com.example.treasure_and_battle.model.entity.Monster;
import com.example.treasure_and_battle.battle.action.ActionIntent;
import com.example.treasure_and_battle.skill.active.ActiveSkill;
import com.example.treasure_and_battle.model.skill.SkillRangeType;
import com.example.treasure_and_battle.model.attribute.AttributeSet;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.manager.item.ConsumableManager;
import com.example.treasure_and_battle.manager.item.InventoryManager;

import com.example.treasure_and_battle.model.common.TriggerType;
import com.example.treasure_and_battle.utils.RandomUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 战斗管理器 (BattleManager)
 * 职责：战斗流程的唯一驱动者，封装所有战斗规则
 * 设计模式：状态机 + 全局速度优先队列
 */
public class BattleManager {
    private static BattleManager instance;
    private final Context context;
    private BattleContext currentBattleContext;

    public interface MonsterActListener {
        void onMonsterWillAct(Monster monster);
        void onMonsterEscaped(Monster monster);
        void onMonsterEscapeFailed(Monster monster);
    }

    @Nullable
    private MonsterActListener monsterActListener;

    public void setMonsterActListener(@Nullable MonsterActListener listener) {
        this.monsterActListener = listener;
    }

    public interface ShieldAbsorbListener {
        void onShieldAbsorbed(BattleEntity target, int amount);
    }

    @Nullable
    private ShieldAbsorbListener shieldAbsorbListener;

    public void setShieldAbsorbListener(@Nullable ShieldAbsorbListener listener) {
        this.shieldAbsorbListener = listener;
    }

    public void notifyShieldAbsorbed(BattleEntity target, int amount) {
        if (shieldAbsorbListener != null) {
            shieldAbsorbListener.onShieldAbsorbed(target, amount);
        }
    }

    private BattleManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public BattleContext getContext() {
        return currentBattleContext;
    }

    public static synchronized BattleManager getInstance(Context context) {
        if (instance == null) {
            instance = new BattleManager(context);
        }
        return instance;
    }

    public static synchronized void releaseInstance() {
        instance = null;
    }

    // ====================== 【入口】1. 初始化战斗 ======================
    public BattleContext startBattle(Player player, List<Monster> monsters, SurpriseDirection surpriseAttacker) {
        BattleContext ctx = prepareBattle(player, monsters, surpriseAttacker);
        while (!ctx.isBattleEnded) {
            runMonsterTurnsUntilPlayerTurn(ctx);
            if (!ctx.isBattleEnded) {
                playerActionPhase(ctx);
                endPlayerTurn(ctx);
            }
        }
        settleBattleResult(ctx);
        return ctx;
    }

    /**
     * UI 驱动战斗：完成开局与第一回合开始，按速度条执行到「玩家」行动前暂停；之后由界面在玩家耗光行动点后调用
     * {@link #onPlayerTurnFullySpent(BattleContext)} 继续。
     */
    public BattleContext bootstrapBattleForUi(Player player, List<Monster> monsters, SurpriseDirection surpriseAttacker) {
        return bootstrapBattleForUi(player, monsters, surpriseAttacker, true);
    }

    /**
     * runMonsters 为 false 时仅初始化第一轮。后续可按步调用 advanceBattle。
     */
    public BattleContext bootstrapBattleForUi(Player player, List<Monster> monsters,
                                              SurpriseDirection surpriseAttacker, boolean runMonsters) {
        BattleContext ctx = prepareBattle(player, monsters, surpriseAttacker);
        if (!beginBattle(ctx)) {
            return ctx;
        }
        if (runMonsters) {
            runMonsterTurnsUntilPlayerTurn(ctx);
        }
        return ctx;
    }

    /** 建立独立战局。界面可以先绑定显示，再触发开战并推进第一轮。 */
    public BattleContext prepareBattle(Player player, List<Monster> monsters, SurpriseDirection surpriseAttacker) {
        BattleContext ctx = new BattleContext(player, monsters, surpriseAttacker);

        player.setDead(false);
        player.resetActionPoints();
        for (Monster m : ctx.monsters) {
            if (m == null) continue;
            m.setDead(false);
            m.setEscaped(false);
            m.resetActionPoints();
        }

        if (ctx.surpriseAttacker != SurpriseDirection.NONE) {
            ctx.addLog(LogType.INIT, "【偷袭】一方发起突袭，获得先手行动权。");
        }

        ctx.addLog(LogType.INIT, "战斗开始：[%s] VS [%d个怪物]",
                player.getName(), ctx.getAliveMonsters().size());
        return ctx;
    }

    public void dispatchOnBattleStart(BattleContext ctx) {
        if (!ctx.isBattleEnded && ctx.markStarted()) {
            TriggerDispatcher.dispatch(ctx, TriggerType.ON_BATTLE_START, context);
        }
    }

    public boolean beginBattle(BattleContext ctx) {
        if (ctx.isBattleEnded) return false;
        if (ctx.currentRound > 0) return true;
        dispatchOnBattleStart(ctx);
        checkDeath(ctx);
        return !ctx.isBattleEnded && beginRound(ctx);
    }

    private boolean beginRound(BattleContext ctx) {
        ctx.currentRound++;
        ctx.isPlayerTurn = false;
        ctx.resetDamageData();

        if (ctx.currentRound >= 100) {
            finishBattle(ctx, BattleContext.BattleResult.DEFEAT);
            ctx.addLog(LogType.SYSTEM, "【系统】达到回合数上限(100)，战斗强制判定为失败。");
            return false;
        }

        ctx.addLog(LogType.ROUND_INFO, "======== 第 %d 回合开始 ========", ctx.currentRound);
        onRoundStart(ctx);
        checkDeath(ctx);
        return !ctx.isBattleEnded;
    }

    /** 同步和自动战斗复用逐步推进，直到下一次玩家输入或结算。 */
    public void runMonsterTurnsUntilPlayerTurn(BattleContext ctx) {
        while (advanceBattle(ctx) != null) {
            // 一个怪物动作已提交，可继续推进。
        }
    }

    public void onPlayerTurnFullySpent(BattleContext ctx) {
        if (ctx != null && ctx.player.getCurrentActionPoints() == 0 && endPlayerTurn(ctx)) {
            runMonsterTurnsUntilPlayerTurn(ctx);
        }
    }

    /** 玩家可以保留剩余行动点并结束当前回合。 */
    public boolean endPlayerTurn(BattleContext ctx) {
        if (ctx == null || ctx.isBattleEnded || !ctx.isPlayerTurn) return false;
        BuffManager.getInstance(context).skipFrozenTurn(ctx.player, ctx);
        ctx.isPlayerTurn = false;
        ctx.actionOrderIndex++;
        return true;
    }

    /** 提交下一次怪物行动，再将行动者交给界面播放。 */
    @Nullable
    public Monster advanceBattle(BattleContext ctx) {
        Monster monster = stepOneMonsterAction(ctx);
        if (monster != null) executePendingMonsterAction(ctx);
        return monster;
    }

    /**
     * 兼容先查询动作的调用方。准备好的动作重读时保持不变，
     * 下一次真正推进前必须通过 executePendingMonsterAction 提交。
     */
    @Nullable
    public Monster stepOneMonsterAction(BattleContext ctx) {
        if (ctx == null || !beginBattle(ctx)) return null;
        if (ctx.pendingMonsterAction != null) {
            return (Monster) ctx.pendingMonsterAction.getActor();
        }

        while (!ctx.isBattleEnded) {
            if (ctx.actionOrderIndex >= ctx.roundActionOrder.size()) {
                onRoundEnd(ctx);
                if (ctx.isBattleEnded || !beginRound(ctx)) return null;
                continue;
            }

            BattleEntity actor = ctx.roundActionOrder.get(ctx.actionOrderIndex);
            if (actor == null || actor.isDead() || (actor instanceof Monster && ((Monster) actor).isEscaped())) {
                ctx.actionOrderIndex++;
                continue;
            }

            // 在实体自己的行动时机消耗冻结，确保行动后受到的冻结延续到下一回合。
            if (BuffManager.getInstance(context).skipFrozenTurn(actor, ctx)) {
                if (actor instanceof Monster) {
                    skipRemainingIntents(ctx, (Monster) actor);
                }
                ctx.isPlayerTurn = false;
                ctx.actionOrderIndex++;
                continue;
            }

            if (actor == ctx.player) {
                if (!ctx.isPlayerTurn) {
                    ctx.isPlayerTurn = true;
                    ctx.currentActor = actor;
                    ctx.currentTarget = ctx.getPrimaryMonsterTarget();
                    ctx.currentActionPoints = actor.getCurrentActionPoints();
                    ctx.addLog(LogType.ROUND_INFO, "轮到 [%s] 行动", actor.getName());
                    ctx.addLog(LogType.ROUND_INFO, "玩家回合，行动点: %d", ctx.currentActionPoints);
                }
                return null;
            }

            if (!(actor instanceof Monster)) {
                ctx.actionOrderIndex++;
                continue;
            }

            Monster monster = (Monster) actor;
            String battleKey = monster.getBattleKey();
            if (!ctx.monsterIntentStepIndex.containsKey(battleKey)) {
                ctx.addLog(LogType.ROUND_INFO, "轮到 [%s] 行动", actor.getName());
            }

            boolean hasMore = prepareMonsterAction(ctx, monster);
            if (!hasMore) {
                ctx.actionOrderIndex++;
                ctx.monsterIntentStepIndex.remove(battleKey);
            }
            if (ctx.pendingMonsterAction != null) {
                if (monsterActListener != null) monsterActListener.onMonsterWillAct(monster);
                return monster;
            }
        }
        return null;
    }

    // ====================== 3. 回合开始阶段 ======================
    private void onRoundStart(BattleContext ctx) {
        // 3.1 所有实体重置行动点
        for (BattleEntity e : ctx.playerParty) {
            if (e != null && !e.isDead()) e.resetActionPoints();
        }
        for (Monster m : ctx.getAliveMonsters()) {
            m.resetActionPoints();
        }

        // 3.2 所有怪物统一下达本轮意图 + 看破判定
        ctx.monsterRevealedIntents.clear();
        ctx.monsterIntentStepIndex.clear();
        for (Monster m : ctx.getAliveMonsters()) {
            List<ActionIntent> intents = m.decideNextTurnIntents();
            if (intents == null) intents = new ArrayList<>();

            double seeThroughChance = calculateSeeThroughChance(ctx.player, m);
            List<RevealedIntent> revealed = new ArrayList<>();
            for (ActionIntent intent : intents) {
                boolean seen = RandomUtils.checkProbability((float) seeThroughChance);
                revealed.add(new RevealedIntent(intent, seen));
            }
            ctx.monsterRevealedIntents.put(m.getBattleKey(), revealed);

            ctx.addLog(LogType.DODGE_CRIT,
                    "【意图看破判定】vs[%s] 看破率:%.1f%% 意图数:%d",
                    m.getName(), seeThroughChance * 100, intents.size());
            for (RevealedIntent ri : revealed) {
                String label = ri.seenThrough ? ri.intent.getType().name() : "?";
                ctx.addLog(LogType.ACTION, "  [%s] 意图: %s", m.getName(), label);
            }
        }

        // 构建全局速度优先队列
        buildSpeedQueue(ctx);

        // 触发回合开始 Buff/词缀/被动（全部实体）
        TriggerDispatcher.dispatch(ctx, TriggerType.ON_ROUND_START, context);
    }
    // ====================== 4. 构建速度优先队列 ======================
    public void buildSpeedQueue(BattleContext ctx) {
        List<BattleEntity> actors = new ArrayList<>();
        for (BattleEntity e : ctx.playerParty) {
            if (e != null && !e.isDead()) actors.add(e);
        }
        actors.addAll(ctx.getAliveMonsters());

        actors.sort(Comparator.comparingInt(e -> -e.getFinalAttributes().speed));

        ctx.roundActionOrder = applySurpriseToQueue(ctx, actors);
        ctx.actionOrderIndex = 0;

        StringBuilder orderDesc = new StringBuilder("行动顺序: ");
        for (BattleEntity e : ctx.roundActionOrder) {
            orderDesc.append("[").append(e.getName()).append("(速").append(e.getFinalAttributes().speed).append(")] ");
        }
        ctx.addLog(LogType.ROUND_INFO, orderDesc.toString().trim());
    }

    // ====================== 5. 偷袭阵营偏移 ======================
    public List<BattleEntity> applySurpriseToQueue(BattleContext ctx, List<BattleEntity> actors) {
        if (ctx.surpriseAttacker == SurpriseDirection.NONE) return new ArrayList<>(actors);

        List<BattleEntity> playerSide = new ArrayList<>();
        List<BattleEntity> monsterSide = new ArrayList<>();

        for (BattleEntity e : actors) {
            if (e instanceof Player || ctx.playerParty.contains(e)) {
                playerSide.add(e);
            } else {
                monsterSide.add(e);
            }
        }

        List<BattleEntity> ordered = new ArrayList<>();
        if (ctx.surpriseAttacker == SurpriseDirection.PLAYER_SURPRISE) {
            ordered.addAll(playerSide);
            ordered.addAll(monsterSide);
            ctx.addLog(LogType.INIT, "【偷袭】玩家方发起突袭，全阵营先行动。");
        } else {
            ordered.addAll(monsterSide);
            ordered.addAll(playerSide);
            ctx.addLog(LogType.INIT, "【伏击】怪物方发起伏击，全阵营先行动。");
        }
        return ordered;
    }

    // ====================== 技能系统支持 ======================

    /**
     * 技能施放的核心方法
     * 负责处理技能消耗、目标选择、效果触发等
     * @param caster 施法者
     * @param skill 技能
     * @param targets 目标列表
     * @param context 战斗上下文
     */
    public boolean executeSkill(BattleEntity caster, com.example.treasure_and_battle.skill.active.ActiveSkill skill,
                            List<BattleEntity> targets, BattleContext context) {
        BattleContext previousContext = currentBattleContext;
        this.currentBattleContext = context;
        try {
            skill.applyCastCost(caster);
            TriggerDispatcher.dispatch(caster, context, TriggerType.ON_SKILL_CAST, this.context);
            skill.onCast(caster, targets, this);
            context.addLog(LogType.ACTION, "[%s] 释放了 [%s]",
                    caster.getName(), skill.getSkillName());
            return true;
        } catch (Exception e) {
            context.addLog(LogType.SYSTEM, "[%s] 释放技能 [%s] 失败: %s",
                    caster.getName(), skill.getSkillName(), e.getMessage());
            e.printStackTrace();
            return false;
        } finally {
            this.currentBattleContext = previousContext;
        }
    }

    /**
     * 造成物理伤害（用于技能）- 委托给 DamageManager
     */
    public int dealPhysicalDamage(BattleEntity attacker, BattleEntity target,
                                   int baseDamage, BattleContext context) {
        return DamageManager.getInstance(this.context).dealPhysicalDamage(attacker, target, baseDamage, context);
    }

    /**
     * 造成穿甲伤害（无视防御与减伤，受护盾吸收）
     */
    public int dealPiercingDamage(BattleEntity attacker, BattleEntity target,
                                   int piercingDamage, BattleContext context) {
        return DamageManager.getInstance(this.context).dealPiercingDamage(attacker, target, piercingDamage, context);
    }

    /**
     * 造成真实伤害（无视防御、护盾、减伤等一切防御机制）
     */
    public void dealTrueDamage(BattleEntity target, int trueDamage, BattleContext context) {
        DamageManager.getInstance(this.context).dealTrueDamage(target, trueDamage, context);
    }

    /**
     * 造成法术伤害（用于技能）- 委托给 DamageManager
     */
    public int dealMagicalDamage(BattleEntity attacker, BattleEntity target,
                                  int baseDamage, BattleContext context) {
        return DamageManager.getInstance(this.context).dealMagicalDamage(attacker, target, baseDamage, context);
    }

    /**
     * 施加buff到目标
     */
    public void applyBuff(BattleEntity target, com.example.treasure_and_battle.buff.BaseBuff buff) {
        BuffManager.getInstance(this.context).addBuff(target, buff);
        target.markAttributeCacheDirty();
    }

    // ====================== 【核心规则实现】功能清单具体逻辑 ======================

    // ====================== 7. 怪物行动阶段（UI驱动：改为逐步执行） ======================
    private static void skipRemainingIntents(BattleContext ctx, Monster monster) {
        String key = monster.getBattleKey();
        List<RevealedIntent> intents = ctx.monsterRevealedIntents.get(key);
        if (intents != null) {
            for (RevealedIntent intent : intents) {
                if (intent.resolution == RevealedIntent.Resolution.PLANNED) {
                    intent.resolution = RevealedIntent.Resolution.SKIPPED;
                }
            }
        }
        ctx.monsterIntentStepIndex.remove(key);
    }

    private boolean prepareMonsterAction(BattleContext ctx, Monster m) {
        List<RevealedIntent> revealed = ctx.monsterRevealedIntents.get(m.getBattleKey());
        if (revealed == null || revealed.isEmpty()) {
            if (m.getCurrentActionPoints() > 0) {
                ctx.pendingMonsterAction = BattleAction.normalAttack(m, ctx.player);
            }
            return false;
        }

        Integer stepIdxObj = ctx.monsterIntentStepIndex.get(m.getBattleKey());
        int idx = (stepIdxObj == null) ? 0 : stepIdxObj;

        if (idx < 0 || idx >= revealed.size()) {
            ctx.pendingMonsterAction = null;
            return false;
        }

        RevealedIntent intent = revealed.get(idx);
        ctx.pendingMonsterAction = toBattleAction(ctx, m, intent.intent);
        ctx.pendingMonsterIntent = intent;

        int nextIdx = idx + 1;
        boolean hasMore = nextIdx < revealed.size();
        ctx.monsterIntentStepIndex.put(m.getBattleKey(), hasMore ? nextIdx : -1);

        return hasMore;
    }

    public void executePendingMonsterAction(BattleContext ctx) {
        BattleAction action = ctx.pendingMonsterAction;
        RevealedIntent intent = ctx.pendingMonsterIntent;
        ctx.pendingMonsterAction = null;
        ctx.pendingMonsterIntent = null;
        if (action == null || ctx.isBattleEnded) return;

        Monster monster = (Monster) action.getActor();
        if (BuffManager.getInstance(context).skipFrozenTurn(monster, ctx)) {
            skipRemainingIntents(ctx, monster);
            if (ctx.actionOrderIndex < ctx.roundActionOrder.size()
                    && ctx.roundActionOrder.get(ctx.actionOrderIndex) == monster) {
                ctx.actionOrderIndex++;
            }
            return;
        }

        ctx.resetDamageData();
        boolean executed = submitBattleAction(ctx, action);
        if (intent != null) {
            intent.resolution = executed ? RevealedIntent.Resolution.EXECUTED : RevealedIntent.Resolution.SKIPPED;
        }
        checkDeath(ctx);
    }

    // ====================== 8. 玩家行动阶段 ======================
    private void playerActionPhase(BattleContext ctx) {
        ctx.currentActionPoints = ctx.player.getCurrentActionPoints();
        ctx.addLog(LogType.ROUND_INFO, "玩家回合，行动点: %d", ctx.currentActionPoints);

        if (ctx.currentActionPoints > 0 && !ctx.isBattleEnded) {
            Monster target = ctx.getPrimaryMonsterTarget();
            if (target != null) {
                submitBattleAction(ctx, BattleAction.normalAttack(ctx.player, target));
            }
            ctx.currentActionPoints = 0;
            ctx.player.setCurrentActionPoints(0);
        }
    }

    // ====================== 9. 回合结束阶段 ======================
    private void onRoundEnd(BattleContext ctx) {
        for (BattleEntity e : ctx.playerParty) {
            if (e == null || e.isDead()) continue;
            BuffManager.getInstance(context).onRoundEnd(e, ctx);
            BuffManager.getInstance(context).tickBuffs(e);
            if (e.getActiveSkillList() != null) {
                for (ActiveSkill skill : e.getActiveSkillList()) {
                    skill.decreaseCooldown();
                }
            }
        }
        for (Monster m : ctx.getAliveMonsters()) {
            if (m == null) continue;
            BuffManager.getInstance(context).onRoundEnd(m, ctx);
            m.tickSkillCooldowns();
        }
        TriggerDispatcher.dispatch(ctx, TriggerType.ON_ROUND_END, context);
        BuffManager.getInstance(context).tickBuffsForAllMonsters(ctx);

        checkDeath(ctx);
    }

    // ====================== 10. 看破概率计算 ======================
    public double calculateSeeThroughChance(Player player, Monster monster) {
        AttributeSet playerAttr = player.getFinalAttributes();
        AttributeSet monsterAttr = monster.getFinalAttributes();

        int playerSpirit = Math.max(1, playerAttr.spirit);
        int monsterSpirit = Math.max(1, monsterAttr.spirit);

        double chance = 0.5 * ((double) playerSpirit / monsterSpirit);
        return Math.max(0.1, Math.min(0.9, chance));
    }

    // ====================== 11. 玩家逃跑 ======================
    public boolean executePlayerEscape(BattleContext ctx) {
        return executePlayerEscape(ctx, true);
    }

    public boolean executePlayerEscape(BattleContext ctx, boolean doChaseOnFail) {
        if (BuffManager.isFrozen(ctx.player)) return false;
        ctx.addLog(LogType.ACTION, "玩家尝试逃跑...");

        if (!ctx.player.consumeActionPoints(1)) {
            ctx.addLog(LogType.SYSTEM, "行动点不足，逃跑失败。");
            return false;
        }
        ctx.currentActionPoints = Math.max(0, ctx.currentActionPoints - 1);

        AttributeSet playerAttr = ctx.player.getFinalAttributes();
        Monster fastestMonster = pickFastestAliveMonster(ctx);
        if (fastestMonster == null) {
            finishBattle(ctx, BattleContext.BattleResult.VICTORY);
            return true;
        }
        AttributeSet monsterAttr = fastestMonster.getFinalAttributes();

        double escapeChance = EscapeCalculator.calculateEscapeChance(playerAttr.speed, monsterAttr.speed);

        ctx.addLog(LogType.DODGE_CRIT, "【逃跑判定】玩家速度(%.0f) vs 怪物速度(%.0f) => 成功率: %.1f%%",
                playerAttr.speed, monsterAttr.speed, escapeChance * 100);

        if (RandomUtils.checkProbability((float) escapeChance)) {
            finishBattle(ctx, BattleContext.BattleResult.ESCAPED);
            ctx.addLog(LogType.ACTION, "逃跑成功。");
            return true;
        } else {
            ctx.addLog(LogType.ACTION, "逃跑失败，遭到怪物追击。");
            if (doChaseOnFail) {
                for (Monster chaser : getAliveMonstersBySpeed(ctx)) {
                    if (ctx.isBattleEnded) break;
                    if (!chaser.isDead()) executeNormalAttack(ctx, chaser, ctx.player);
                }
            }
            return false;
        }
    }

    public List<Monster> getAliveMonstersBySpeed(BattleContext ctx) {
        List<Monster> alive = new ArrayList<>(ctx.getAliveMonsters());
        alive.sort((a, b) -> Integer.compare(
                b.getFinalAttributes().speed, a.getFinalAttributes().speed));
        return alive;
    }

    // ====================== 12. 普通攻击 ======================
    public void executeNormalAttack(BattleContext ctx, BattleEntity attacker, BattleEntity target) {
        AttributeSet attackerAttr = attacker.getFinalAttributes();
        executeNormalAttack(ctx, attacker, target, attackerAttr.physicalAtk);
    }

    public void executeNormalAttack(BattleContext ctx, BattleEntity attacker, BattleEntity target, int baseDamage) {
        setActionActors(ctx, attacker, target);
        String actorName = attacker.getName();
        String targetName = target.getName();
        ctx.addLog(LogType.ACTION, "[%s] 发动普通攻击。", actorName);

        TriggerDispatcher.dispatch(attacker, ctx, TriggerType.ON_ATTACK, context);

        AttributeSet targetAttr = target.getFinalAttributes();
        ctx.addLog(LogType.DAMAGE, "  基础物理伤害：%d", baseDamage);

        DamageManager.getInstance(this.context).dealDamage(
                DamageConfig.normalAttack(), attacker, target, baseDamage, ctx);

        if (!ctx.isHit) {
            ctx.addLog(LogType.DODGE_CRIT, "  攻击未命中");
        } else {
            ctx.addLog(LogType.DAMAGE, "  %s受到 %d 点伤害。剩余HP：(%d/%d)",
                    targetName, ctx.finalDamage, target.getCurrentHp(), targetAttr.maxHp);
        }

        checkDeath(ctx);
    }

    // ====================== 13. 意图→动作转换 ======================
    private BattleAction toBattleAction(BattleContext ctx, Monster actor, ActionIntent intent) {
        switch (intent.getType()) {
            case ATTACK:
                return new BattleAction(BattleAction.ActionType.ATTACK, actor, ctx.player,
                        intent.getApCost(), intent.getMpCost(), 0,
                        intent.getPowerMultiplier(), null, intent.getName());
            case SKILL:
                return BattleAction.useSkill(actor, ctx.player,
                        intent.getActionRefId(), intent.getApCost(), intent.getMpCost(),
                        intent.getPowerMultiplier(), intent.getName());
            case ESCAPE:
                return new BattleAction(BattleAction.ActionType.ESCAPE, actor, ctx.player,
                        intent.getApCost(), intent.getMpCost(), 0,
                        1.0, null, intent.getName());
            default:
                return null;
        }
    }

    // ====================== 14. 执行战斗动作 ======================
    public boolean submitBattleAction(BattleContext ctx, BattleAction action) {
        if (ctx == null || ctx.isBattleEnded || action == null || action.getActor() == null) return false;

        BattleEntity actor = action.getActor();
        BattleEntity target = action.getTarget();
        if (actor.isDead() || BuffManager.isFrozen(actor)) return false;
        if (actor.getCurrentActionPoints() < action.getApCost()) {
            ctx.addLog(LogType.SYSTEM, "[%s] 行动点不足，无法执行 [%s]。", actor.getName(), action.getDisplayName());
            return false;
        }
        if (actor.getCurrentMp() < action.getMpCost()) {
            ctx.addLog(LogType.SYSTEM, "[%s] 魔力不足，无法执行 [%s]。", actor.getName(), action.getDisplayName());
            return false;
        }

        switch (action.getType()) {
            case ATTACK:
                if (target == null || target.isDead()) return false;
                actor.consumeActionPoints(action.getApCost());
                actor.setCurrentMp(actor.getCurrentMp() - action.getMpCost());
                int baseDamage = (int) Math.round(actor.getFinalAttributes().physicalAtk * action.getPowerMultiplier());
                executeNormalAttack(ctx, actor, target, baseDamage);
                return true;
            case ESCAPE:
                if (actor == ctx.player) {
                    executePlayerEscape(ctx);
                    return true;
                }
                if (!(actor instanceof Monster)) return false;
                setActionActors(ctx, actor, target);
                actor.consumeActionPoints(action.getApCost());
                actor.setCurrentMp(actor.getCurrentMp() - action.getMpCost());
                executeMonsterEscape(ctx);
                return true;
            case SKILL:
                if (!(actor instanceof Monster)) return false;
                ActiveSkill skill = ((Monster) actor).getMonsterSkill(action.getActionRefId());
                return castSkill(ctx, actor, skill, target);
            case ITEM:
                if (actor != ctx.player || ctx.player.owner == null) return false;
                List<Item> bag = ctx.player.owner.getBagItems();
                for (ConsumableItem item : InventoryManager.getBattleUsableConsumables(bag)) {
                    if (item.getId().equals(action.getActionRefId())) {
                        return executeUseItem(ctx, item, target, action.getApCost(), action.getMpCost());
                    }
                }
                return false;
            default:
                return false;
        }
    }

    public boolean submitPlayerAttack(BattleContext ctx, Monster target) {
        return ctx.isPlayerTurn && isValidEnemy(ctx, target)
                && submitBattleAction(ctx, BattleAction.normalAttack(ctx.player, target));
    }

    public boolean submitPlayerSkill(BattleContext ctx, ActiveSkill skill, @Nullable Monster target) {
        return ctx.isPlayerTurn && !ctx.isBattleEnded && !BuffManager.isFrozen(ctx.player)
                && (target == null || isValidEnemy(ctx, target))
                && castSkill(ctx, ctx.player, skill, target);
    }

    private boolean castSkill(BattleContext ctx, BattleEntity actor, @Nullable ActiveSkill skill,
                              @Nullable BattleEntity target) {
        if (skill == null || !skill.canCast(actor) || skill.getSkillRangeType() == null) return false;
        setActionActors(ctx, actor, target);
        List<BattleEntity> targets = SkillTargetResolver.resolve(skill.getSkillRangeType(), actor, ctx);
        if (targets.isEmpty() && skill.getSkillRangeType() != SkillRangeType.NONE) return false;

        boolean cast = executeSkill(actor, skill, targets, ctx);
        checkDeath(ctx);
        return cast;
    }

    public boolean submitPlayerItem(BattleContext ctx, ConsumableItem item, @Nullable Monster target) {
        return ctx.isPlayerTurn && !ctx.isBattleEnded && !BuffManager.isFrozen(ctx.player)
                && executeUseItem(ctx, item, target, 1, 0);
    }

    private boolean executeUseItem(BattleContext ctx, ConsumableItem item, @Nullable BattleEntity target,
                                   int apCost, int mpCost) {
        Player player = ctx.player;
        if (item == null || player.owner == null || player.getCurrentActionPoints() < apCost
                || player.getCurrentMp() < mpCost || !item.isUsableInBattle() || item.getCount() <= 0) return false;
        List<Item> bag = player.owner.getBagItems();
        int slot = bag.indexOf(item);
        if (slot < 0) return false;
        if (ConsumableManager.needsMonsterTarget(item) && !isValidEnemy(ctx, target)) return false;

        setActionActors(ctx, player, target);
        if (item.getEffects() == null || item.getEffects().isEmpty()) {
            applyLegacyConsumable(player, item);
        } else if (!ConsumableManager.execute(player, ctx, item, context)) {
            return false;
        }

        // 确认效果成功后提交消耗，避免失败或取消动画时丢失道具。
        player.consumeActionPoints(apCost);
        player.setCurrentMp(Math.max(0, player.getCurrentMp() - mpCost));
        InventoryManager.removeQuantity(bag, slot, item, 1);
        ctx.addLog(LogType.ACTION, "[%s] 使用了 [%s]", player.getName(), item.getName());
        checkDeath(ctx);
        return true;
    }

    /** 早期存档的道具可能只有名称，保留原界面的恢复规则。 */
    private static void applyLegacyConsumable(Player player, ConsumableItem item) {
        String name = item.getName() == null ? "" : item.getName();
        int maxHp = Math.max(1, player.getFinalAttributes().maxHp);
        int maxMp = Math.max(1, player.getFinalAttributes().maxMp);
        if (name.contains("治疗") || name.contains("生命") || name.contains("血")) {
            player.healHp(Math.max(1, maxHp / 4));
        } else if (name.contains("法") || name.contains("魔") || name.contains("蓝")) {
            player.healMp(Math.max(1, maxMp / 4));
        } else {
            player.healHp(Math.max(1, (int) (maxHp * 0.15f)));
        }
    }

    private static boolean isValidEnemy(BattleContext ctx, @Nullable BattleEntity target) {
        return target instanceof Monster && !target.isDead()
                && !((Monster) target).isEscaped() && ctx.monsters.contains(target);
    }

    private static void setActionActors(BattleContext ctx, BattleEntity actor, @Nullable BattleEntity target) {
        ctx.resetDamageData();
        ctx.currentActor = actor;
        ctx.currentTarget = target;
    }

    // ====================== 15. 怪物逃跑 ======================
    public boolean executeMonsterEscape(BattleContext ctx) {
        if (!(ctx.currentActor instanceof Monster)) return false;
        Monster actingMonster = (Monster) ctx.currentActor;
        ctx.addLog(LogType.ACTION, "怪物[%s]尝试逃跑...", actingMonster.getName());

        AttributeSet monsterAttr = actingMonster.getFinalAttributes();
        AttributeSet playerAttr = ctx.player.getFinalAttributes();

        double escapeChance = EscapeCalculator.calculateEscapeChance(monsterAttr.speed, playerAttr.speed);

        ctx.addLog(LogType.DODGE_CRIT,
                "【怪物逃跑判定】怪物速度(%.0f) vs 玩家速度(%.0f) => 成功率: %.1f%%",
                monsterAttr.speed, playerAttr.speed, escapeChance * 100);

        if (RandomUtils.checkProbability((float) escapeChance)) {
            actingMonster.setDead(true);
            actingMonster.setEscaped(true);
            ctx.addLog(LogType.ACTION, "怪物[%s]逃跑成功。", actingMonster.getName());
            if (monsterActListener != null) {
                monsterActListener.onMonsterEscaped(actingMonster);
            }
            if (ctx.getAliveMonsters().isEmpty()) {
                finishBattle(ctx, BattleContext.BattleResult.MONSTER_ESCAPED);
            }
            return true;
        }
        ctx.addLog(LogType.ACTION, "怪物[%s]逃跑失败。", actingMonster.getName());
        if (monsterActListener != null) {
            monsterActListener.onMonsterEscapeFailed(actingMonster);
        }
        executeNormalAttack(ctx, ctx.player, actingMonster);
        return false;
    }

    // ====================== 16. 死亡检查 ======================
    public void finishBattle(BattleContext ctx, BattleContext.BattleResult result) {
        ctx.finish(result);
    }

    public void checkDeath(BattleContext ctx) {
        if (ctx.isBattleEnded) return;
        boolean playerPartyAllDead = ctx.getAlivePlayerParty().isEmpty();
        if (playerPartyAllDead) {
            finishBattle(ctx, BattleContext.BattleResult.DEFEAT);
            ctx.addLog(LogType.DEATH, "玩家方全灭。");
        } else if (ctx.getAliveMonsters().isEmpty()) {
            finishBattle(ctx, BattleContext.BattleResult.VICTORY);
            ctx.addLog(LogType.DEATH, "全部怪物已失去战斗能力，战斗胜利。");
        }
    }

    // ====================== 17. 战斗结算 ======================
    public boolean settleBattleResult(BattleContext ctx) {
        if (!ctx.markSettled()) return false;
        ctx.addLog(LogType.ROUND_INFO, "======== 战斗结算 ========");

        TriggerDispatcher.dispatch(ctx, TriggerType.ON_BATTLE_END, context);

        if (ctx.battleResult == BattleContext.BattleResult.VICTORY) {
            int finalExp = RewardCalculator.calculateExp(ctx.player, ctx.monsters);
            int finalGold = RewardCalculator.calculateGold(ctx.player, ctx.monsters);
            ctx.rewardGold = finalGold;
            ctx.rewardExp = finalExp;
            if (ctx.player.owner != null) {
                ctx.player.owner.gainExp(finalExp);
                ctx.player.owner.addGold(finalGold);
            }
            ctx.addLog(LogType.RESULT, "获得战利品：\n  - 金币：+%d\n  - 经验：+%d", finalGold, finalExp);

            // 掉落物生成 → 存入待领取列表（玩家可选择拿取/全部拿取）
            List<Item> drops =
                DropManager.getInstance(context).generateDrops(ctx);
            ctx.pendingLoot = drops;
            ctx.addLog(LogType.RESULT, "战斗掉落：共 %d 件物品待领取", drops.size());
        } else if (ctx.battleResult == BattleContext.BattleResult.DEFEAT) {
            ctx.player.setCurrentHp(1);
            ctx.player.setDead(false);
            int goldLoss = 0;
            if (ctx.player.owner != null) {
                int currentGold = ctx.player.owner.getGold();
                goldLoss = Math.max(1, currentGold / 2);
                ctx.player.owner.spendGold(goldLoss);
            }
            ctx.rewardGold = -goldLoss;
            ctx.addLog(LogType.RESULT, "战斗失败，损失 %d 金币，保留1点生命值。", goldLoss);
        } else if (ctx.battleResult == BattleContext.BattleResult.ESCAPED) {
            ctx.addLog(LogType.RESULT, "战斗结束：玩家成功逃跑。\n");
        } else if (ctx.battleResult == BattleContext.BattleResult.MONSTER_ESCAPED) {
            ctx.addLog(LogType.RESULT, "战斗结束：怪物逃跑。\n");
        }
        return true;
    }

    // ====================== 18. 工具方法 ======================

    private Monster pickFastestAliveMonster(BattleContext ctx) {
        Monster fastest = null;
        for (Monster m : ctx.getAliveMonsters()) {
            if (fastest == null || m.getFinalAttributes().speed > fastest.getFinalAttributes().speed) {
                fastest = m;
            }
        }
        return fastest;
    }

    public Monster pickActingMonster(BattleContext ctx) {
        return pickFastestAliveMonster(ctx);
    }
}
