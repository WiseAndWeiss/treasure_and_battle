package com.example.treasure_and_battle.manager.affix;

import com.example.treasure_and_battle.affix.BaseAffix;
import com.example.treasure_and_battle.affix.BaseEquipAffix;
import com.example.treasure_and_battle.affix.BaseMonsterAffix;
import com.example.treasure_and_battle.affix.impl.equip.attribute.EquipAttributeAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerBattleStartAoeDamageAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerBuffAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerBuffAffixPercentHp;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerCritReduceApAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerOnKillRecoverAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerPurifyAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerRecoverAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerRoundStartRecoverAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerSkillCastRecoverMpAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerSkillCastReduceCdAffix;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerThornsAffix;
import com.example.treasure_and_battle.affix.impl.monster.attribute.MonsterAttributeAffix;
import com.example.treasure_and_battle.affix.impl.monster.defensive.MonsterDamageCapAffix;
import com.example.treasure_and_battle.affix.impl.monster.trigger.MonsterTriggerAoeBuffAffix;
import com.example.treasure_and_battle.affix.impl.monster.trigger.MonsterTriggerBuffAffix;
import com.example.treasure_and_battle.affix.impl.monster.trigger.MonsterTriggerManaBurnAffix;
import com.example.treasure_and_battle.affix.impl.monster.trigger.MonsterTriggerOnDeathExplodeAffix;
import com.example.treasure_and_battle.affix.impl.monster.trigger.MonsterTriggerRecoverAffix;
import com.example.treasure_and_battle.affix.impl.monster.trigger.MonsterTriggerRoundStartRecoverAffix;
import com.example.treasure_and_battle.manager.game.SaveTypeRegistry;
import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;

/** Persists affix subtypes with stable IDs and reads the class-name aliases from older saves. */
public class AffixTypeAdapterFactory implements TypeAdapterFactory {
    private static final SaveTypeRegistry<BaseAffix> TYPES = new SaveTypeRegistry<>();

    static {
        TYPES.register("equip_attribute", "EquipAttributeAffix", EquipAttributeAffix.class);
        TYPES.register("equip_battle_start_aoe", "EquipTriggerBattleStartAoeDamageAffix", EquipTriggerBattleStartAoeDamageAffix.class);
        TYPES.register("equip_apply_buff", "EquipTriggerBuffAffix", EquipTriggerBuffAffix.class);
        TYPES.register("equip_apply_buff_percent_hp", "EquipTriggerBuffAffixPercentHp", EquipTriggerBuffAffixPercentHp.class);
        TYPES.register("equip_crit_reduce_ap", "EquipTriggerCritReduceApAffix", EquipTriggerCritReduceApAffix.class);
        TYPES.register("equip_kill_recover", "EquipTriggerOnKillRecoverAffix", EquipTriggerOnKillRecoverAffix.class);
        TYPES.register("equip_purify", "EquipTriggerPurifyAffix", EquipTriggerPurifyAffix.class);
        TYPES.register("equip_recover", "EquipTriggerRecoverAffix", EquipTriggerRecoverAffix.class);
        TYPES.register("equip_round_start_recover", "EquipTriggerRoundStartRecoverAffix", EquipTriggerRoundStartRecoverAffix.class);
        TYPES.register("equip_skill_recover_mp", "EquipTriggerSkillCastRecoverMpAffix", EquipTriggerSkillCastRecoverMpAffix.class);
        TYPES.register("equip_skill_reduce_cd", "EquipTriggerSkillCastReduceCdAffix", EquipTriggerSkillCastReduceCdAffix.class);
        TYPES.register("equip_thorns", "EquipTriggerThornsAffix", EquipTriggerThornsAffix.class);
        TYPES.register("monster_attribute", "MonsterAttributeAffix", MonsterAttributeAffix.class);
        TYPES.register("monster_damage_cap", "MonsterDamageCapAffix", MonsterDamageCapAffix.class);
        TYPES.register("monster_apply_aoe_buff", "MonsterTriggerAoeBuffAffix", MonsterTriggerAoeBuffAffix.class);
        TYPES.register("monster_apply_buff", "MonsterTriggerBuffAffix", MonsterTriggerBuffAffix.class);
        TYPES.register("monster_mana_burn", "MonsterTriggerManaBurnAffix", MonsterTriggerManaBurnAffix.class);
        TYPES.register("monster_death_explode", "MonsterTriggerOnDeathExplodeAffix", MonsterTriggerOnDeathExplodeAffix.class);
        TYPES.register("monster_recover", "MonsterTriggerRecoverAffix", MonsterTriggerRecoverAffix.class);
        TYPES.register("monster_round_start_recover", "MonsterTriggerRoundStartRecoverAffix", MonsterTriggerRoundStartRecoverAffix.class);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
        Class<?> rawType = type.getRawType();
        if (rawType != BaseAffix.class && rawType != BaseEquipAffix.class && rawType != BaseMonsterAffix.class) {
            return null;
        }
        return (TypeAdapter<T>) TYPES.adapter(gson, rawType);
    }
}
