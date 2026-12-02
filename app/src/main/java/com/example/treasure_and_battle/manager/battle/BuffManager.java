package com.example.treasure_and_battle.manager.battle;

import android.content.Context;
import com.example.treasure_and_battle.buff.BaseBuff;
import com.example.treasure_and_battle.buff.impl.control.FrozenDebuff;
import com.example.treasure_and_battle.buff.BuffFactory;
import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.model.entity.BattleEntity;
import com.example.treasure_and_battle.model.entity.Monster;
import com.example.treasure_and_battle.model.attribute.AttributeSet;
import com.example.treasure_and_battle.model.buff.BuffTemplate;
import com.example.treasure_and_battle.model.common.TriggerType;
import com.example.treasure_and_battle.model.buff.BuffType;
import com.example.treasure_and_battle.utils.RandomUtils;
import com.example.treasure_and_battle.buff.impl.skill.ImpenetrableBuff;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

/**
 * Buff统一管理类，和AffixManager设计完全对齐
 * 单例模式，负责Buff的加载、生成、生命周期管理和触发调度
 */
public class BuffManager {
    private static BuffManager instance;
    private Context context;
    private Gson gson;
    private OnBuffTriggerListener buffTriggerListener;
    private OnBuffApplyListener buffApplyListener;

    public interface OnBuffTriggerListener {
        void onBuffTriggered(BattleEntity entity, String buffName);
    }

    public interface OnBuffApplyListener {
        void onBuffApplied(BattleEntity entity, String buffName);
        void onBuffAddFailed(BattleEntity entity, String buffName, boolean resisted);
    }

    // Buff模板库，对应AffixManager的templateMap
    private Map<Integer, BuffTemplate> templateMap = new HashMap<>();

    private BuffManager(Context context) {
        this.context = context.getApplicationContext();
        this.gson = new Gson();
        loadBuffTemplates();
    }

    public static synchronized BuffManager getInstance(Context context) {
        if (instance == null) {
            instance = new BuffManager(context);
        }
        return instance;
    }

    public static synchronized void releaseInstance() {
        instance = null;
    }

    public void setOnBuffTriggerListener(OnBuffTriggerListener listener) {
        this.buffTriggerListener = listener;
    }

    public void setOnBuffApplyListener(OnBuffApplyListener listener) {
        this.buffApplyListener = listener;
    }

    // ====================== 1. 加载Buff模板（对应AffixManager的加载逻辑） ======================
    private void loadBuffTemplates() {
        try {
            InputStream is = context.getAssets().open("configs/buff_config.json");
            int size = is.available();
            byte[] buffer = new byte[size];
            is.read(buffer);
            is.close();
            String json = new String(buffer, "UTF-8");

            Type type = new TypeToken<BuffConfigWrapper>() {}.getType();
            BuffConfigWrapper wrapper = gson.fromJson(json, type);
            for (BuffTemplate template : wrapper.buff_templates) {
                templateMap.put(template.getTemplateId(), template);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ====================== 2. 生成Buff实例（对应AffixManager的生成逻辑） ======================
    public BaseBuff createBuffByTemplateId(int templateId) {
        BuffTemplate template = templateMap.get(templateId);
        if (template == null) return null;

        float randomValue = RandomUtils.getRandomFloat(template.getMinValue(), template.getMaxValue());

        return BuffFactory.create(template, randomValue);
    }

    /**
     * 通过稳定的buffId字符串查找并创建Buff实例
     * 避免硬编码templateId，解耦代码与JSON配置中的数字ID
     */
    public BaseBuff createBuffByBuffId(String buffId) {
        for (BuffTemplate template : templateMap.values()) {
            if (template.getBuffId().equals(buffId)) {
                float randomValue = RandomUtils.getRandomFloat(template.getMinValue(), template.getMaxValue());
                return BuffFactory.create(template, randomValue);
            }
        }
        return null;
    }

    // ====================== 3. Buff添加/移除/堆叠管理 ======================
    public void addBuff(BattleEntity entity, BaseBuff buff) {
        if (entity == null || buff == null) return;

        if (buff.getBuffType() == BuffType.DEBUFF) {
            float resist = entity.getFinalAttributes().debuffResist;
            if (resist > 0 && com.example.treasure_and_battle.utils.RandomUtils.checkProbability(resist)) {
                if (buffApplyListener != null) {
                    buffApplyListener.onBuffAddFailed(entity, buff.getBuffName(), true);
                }
                return;
            }
        }

        List<BaseBuff> buffList = entity.getActiveBuffList();

        if (buff instanceof com.example.treasure_and_battle.buff.impl.periodic.BleedingDebuff) {
            for (BaseBuff existingBuff : buffList) {
                if (existingBuff instanceof com.example.treasure_and_battle.buff.impl.periodic.BleedingDebuff) {
                    ((com.example.treasure_and_battle.buff.impl.periodic.BleedingDebuff) existingBuff)
                        .stackBleeding(buff.getStackCount());
                    entity.markAttributeCacheDirty();
                    notifyBuffApplied(entity, buff);
                    return;
                }
            }
            buffList.add(buff);
            entity.markAttributeCacheDirty();
            notifyBuffApplied(entity, buff);
            return;
        }

        if (buff instanceof com.example.treasure_and_battle.buff.impl.periodic.BurningDebuff) {
            for (BaseBuff existingBuff : buffList) {
                if (existingBuff instanceof com.example.treasure_and_battle.buff.impl.periodic.BurningDebuff) {
                    ((com.example.treasure_and_battle.buff.impl.periodic.BurningDebuff) existingBuff)
                        .stackBurning(buff.getStackCount());
                    entity.markAttributeCacheDirty();
                    notifyBuffApplied(entity, buff);
                    return;
                }
            }
            buffList.add(buff);
            entity.markAttributeCacheDirty();
            notifyBuffApplied(entity, buff);
            return;
        }

        for (BaseBuff existingBuff : buffList) {
            if (existingBuff.getBuffId().equals(buff.getBuffId())) {
                existingBuff.tryStack(buff, buff.getStackCount());
                entity.markAttributeCacheDirty();
                notifyBuffApplied(entity, buff);
                return;
            }
        }

        buffList.add(buff);
        entity.markAttributeCacheDirty();
        notifyBuffApplied(entity, buff);
    }

    private void notifyBuffApplied(BattleEntity entity, BaseBuff buff) {
        if (buffApplyListener != null) {
            buffApplyListener.onBuffApplied(entity, buff.getBuffName());
        }
    }

    public void removeBuff(BattleEntity entity, String buffId) {
        List<BaseBuff> buffList = entity.getActiveBuffList();
        buffList.removeIf(buff -> buff.getBuffId().equals(buffId));
        entity.markAttributeCacheDirty();
    }

    public void dispelBuffs(BattleEntity entity, boolean dispelBuffs, boolean dispelDebuffs) {
        List<BaseBuff> buffList = entity.getActiveBuffList();
        Iterator<BaseBuff> iterator = buffList.iterator();

        while (iterator.hasNext()) {
            BaseBuff buff = iterator.next();
            if (!buff.isDispellable()) continue;

            if ((dispelBuffs && buff.getBuffType() == BuffType.BUFF) ||
                    (dispelDebuffs && buff.getBuffType() == BuffType.DEBUFF)) {
                iterator.remove();
            }
        }
        entity.markAttributeCacheDirty();
    }

    // ====================== 4. 生命周期管理 ======================
    public static boolean isFrozen(BattleEntity entity) {
        for (BaseBuff buff : entity.getActiveBuffList()) {
            if (buff instanceof FrozenDebuff && !buff.isExpired()) return true;
        }
        return false;
    }

    public boolean skipFrozenTurn(BattleEntity entity, BattleContext context) {
        boolean skipped = false;
        Iterator<BaseBuff> buffs = entity.getActiveBuffList().iterator();
        while (buffs.hasNext()) {
            BaseBuff buff = buffs.next();
            if (!(buff instanceof FrozenDebuff) || buff.isExpired()) continue;
            skipped = true;
            if (((FrozenDebuff) buff).skipTurn()) buffs.remove();
        }
        if (skipped) {
            entity.markAttributeCacheDirty();
            context.addLog(com.example.treasure_and_battle.battle.log.LogType.BUFF,
                    "【冻结】[%s] 跳过本次行动。", entity.getName());
        }
        return skipped;
    }

    public void tickBuffs(BattleEntity entity) {
        List<BaseBuff> buffList = entity.getActiveBuffList();
        boolean needInvalidate = false;

        Iterator<BaseBuff> iterator = buffList.iterator();
        while (iterator.hasNext()) {
            BaseBuff buff = iterator.next();
            if (buff.tick()) {
                iterator.remove();
                needInvalidate = true;
            }
        }

        if (needInvalidate) {
            entity.markAttributeCacheDirty();
        }
    }

    /**
     * 回合结束时的buff处理（在tickBuffs之后调用）
     * 用于处理特殊buff的回合结束逻辑
     */
    public void onRoundEnd(BattleEntity entity, BattleContext context) {
        // 收集需要转化的ImpenetrableBuff
        List<ImpenetrableBuff> imprenetrableBuffs = new ArrayList<>();
        List<BaseBuff> buffList = entity.getActiveBuffList();

        for (BaseBuff buff : buffList) {
            if (buff instanceof ImpenetrableBuff) {
                imprenetrableBuffs.add((ImpenetrableBuff) buff);
            }
        }

        // 在遍历完成后进行护盾转化，避免ConcurrentModificationException
        for (ImpenetrableBuff imprenetrableBuff : imprenetrableBuffs) {
            imprenetrableBuff.convertToShieldOnRoundEnd(entity, context);
        }
    }

    // ====================== 5. 属性加成与触发调度 ======================
    public void applyAllBuffAttributeBonus(AttributeSet attributeSet, BattleEntity entity) {
        List<BaseBuff> buffList = entity.getActiveBuffList();
        for (BaseBuff buff : buffList) {
            buff.applyAttributeBonus(attributeSet);
        }
    }

    public void triggerBuffs(BattleEntity entity, BattleContext context, TriggerType triggerType) {
        List<BaseBuff> buffList = entity.getActiveBuffList();
        for (BaseBuff buff : buffList) {
            if (buff.getTriggerType() == triggerType) {
                buff.onTrigger(entity, context, triggerType);
                if (buffTriggerListener != null) {
                    buffTriggerListener.onBuffTriggered(entity, buff.getBuffName());
                }
                context.addLogWithMeta(com.example.treasure_and_battle.battle.log.LogType.BUFF, buff, 
                    "【状态生效】[%s] 身上的 [%s] 状态被触发。", entity.getClass().getSimpleName(), buff.getBuffName());
                
            }
        }
    }

    // ====================== 事件触发方法 ======================

    /**
     * 触发"被攻击"事件的buff回调
     */
    public void triggerAttackedEvent(BattleEntity owner, BattleEntity attacker, BattleContext context) {
        List<BaseBuff> buffList = owner.getActiveBuffList();
        for (BaseBuff buff : buffList) {
            try {
                buff.onAttacked(owner, attacker, context);
            } catch (Exception e) {
                context.addLog(com.example.treasure_and_battle.battle.log.LogType.SYSTEM,
                    "Buff [%s] onAttacked 触发失败: %s", buff.getBuffName(), e.getMessage());
            }
        }
    }

    /**
     * 触发"受到伤害前"事件的buff回调（可能修改伤害值）
     */
    public int triggerBeforeDamageReceivedEvent(BattleEntity owner, BattleEntity attacker, int damage, BattleContext context) {
        List<BaseBuff> buffList = owner.getActiveBuffList();
        int modifiedDamage = damage;

        for (BaseBuff buff : buffList) {
            try {
                modifiedDamage = buff.onBeforeDamageReceived(owner, attacker, modifiedDamage, context);
            } catch (Exception e) {
                context.addLog(com.example.treasure_and_battle.battle.log.LogType.SYSTEM,
                    "Buff [%s] onBeforeDamageReceived 触发失败: %s", buff.getBuffName(), e.getMessage());
            }
        }

        return modifiedDamage;
    }

    /**
     * 触发"受到伤害后"事件的buff回调（HP扣除之后）
     */
    public void triggerAfterDamageReceivedEvent(BattleEntity owner, BattleEntity attacker, int actualHpDamage, BattleContext context) {
        List<BaseBuff> buffList = owner.getActiveBuffList();
        for (BaseBuff buff : buffList) {
            try {
                buff.onAfterDamageReceived(owner, attacker, actualHpDamage, context);
            } catch (Exception e) {
                context.addLog(com.example.treasure_and_battle.battle.log.LogType.SYSTEM,
                    "Buff [%s] onAfterDamageReceived 触发失败: %s", buff.getBuffName(), e.getMessage());
            }
        }
    }

    /**
     * 触发"造成伤害后"事件的buff回调
     */
    public void triggerAfterDamageDealtEvent(BattleEntity owner, BattleEntity target, int damage, BattleContext context) {
        List<BaseBuff> buffList = owner.getActiveBuffList();
        for (BaseBuff buff : buffList) {
            try {
                buff.onAfterDamageDealt(owner, target, damage, context);
            } catch (Exception e) {
                context.addLog(com.example.treasure_and_battle.battle.log.LogType.SYSTEM,
                    "Buff [%s] onAfterDamageDealt 触发失败: %s", buff.getBuffName(), e.getMessage());
            }
        }
    }

    public void tickBuffsForAllMonsters(BattleContext context) {
        if (context == null || context.monsters == null) return;
        for (Monster m : context.monsters) {
            if (m == null) continue;
            tickBuffs(m);
        }
    }

    // ====================== 配置文件包装类 ======================
    private static class BuffConfigWrapper {
        List<BuffTemplate> buff_templates;
    }
}
