package com.example.treasure_and_battle.ui;

import android.content.Context;

import androidx.annotation.NonNull;

import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.item.EquipmentManager;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.manager.item.ItemManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.profession.Profession;

import java.util.List;

/**
 * 设置页等处的角色调试加资源（经验 / 天赋点 / 技能点）。
 */
public final class DebugCharacterGrants {

    private DebugCharacterGrants() {}

    /** 向当前角色背包写入测试物品集 */
    public static void seedDemoItems(@NonNull Context context) {
        List<Item> bag = PlayerCharacterHolder.getOrCreate(context).getBagItems();
        InventoryManager.clearAll(bag);

        EquipmentManager em = EquipmentManager.getInstance(context);
        addEquipment(bag, em.generateEquip(1001, 5, Rarity.LEGENDARY));
        addEquipment(bag, em.generateEquip(2001, 5, Rarity.LEGENDARY));
        addEquipment(bag, em.generateEquip(4001, 5, Rarity.LEGENDARY));
        addEquipment(bag, em.generateEquip(5001, 5, Rarity.LEGENDARY));
        addEquipment(bag, em.generateEquip(6001, 5, Rarity.LEGENDARY));
        addEquipment(bag, em.generateEquip(7001, 5, Rarity.LEGENDARY));
        addEquipment(bag, em.generateEquip(8001, 5, Rarity.RARE));
        addEquipment(bag, em.generateEquip(10001, 5, Rarity.UNCOMMON));
        EquipItem ring = em.generateEquip(9001, 8, Rarity.EPIC);
        if (ring != null) InventoryManager.addItem(bag, ring);
        EquipItem ring2 = em.generateEquip(9002, 8, Rarity.LEGENDARY);
        if (ring2 != null) InventoryManager.addItem(bag, ring2);

        ItemManager im = ItemManager.getInstance(context);
        addWithCount(bag, im.createMaterial("slime_gel_common"), 50);
        addWithCount(bag, im.createMaterial("wolf_fang"), 40);
        addWithCount(bag, im.createMaterial("slime_crystal"), 30);
        addWithCount(bag, im.createMaterial("wolf_alpha_fang"), 1);

        addWithCount(bag, im.createGem("ruby_common"), 3);
        addWithCount(bag, im.createGem("emerald_common"), 1);

        addWithCount(bag, im.createConsumable("potion_hp_small"), 30);
        addWithCount(bag, im.createConsumable("potion_hp_small"), 20);
        addWithCount(bag, im.createConsumable("potion_mp_small"), 25);
        addWithCount(bag, im.createConsumable("potion_mp_small"), 20);
        addWithCount(bag, im.createConsumable("potion_hp_medium"), 15);
        addWithCount(bag, im.createConsumable("potion_hp_large"), 10);
        addWithCount(bag, im.createConsumable("potion_hp_super"), 5);
        addWithCount(bag, im.createConsumable("potion_hp_divine"), 2);
        addWithCount(bag, im.createConsumable("potion_mp_medium"), 10);
        addWithCount(bag, im.createConsumable("potion_mp_large"), 8);
        addWithCount(bag, im.createConsumable("potion_mp_super"), 4);
        addWithCount(bag, im.createConsumable("crystal_mana"), 1);
        addWithCount(bag, im.createConsumable("potion_atk"), 5);
        addWithCount(bag, im.createConsumable("potion_def"), 5);
        addWithCount(bag, im.createConsumable("potion_swift"), 3);
        addWithCount(bag, im.createConsumable("potion_crit"), 3);
        addWithCount(bag, im.createConsumable("antidote"), 8);
        addWithCount(bag, im.createConsumable("potion_purify"), 3);
        addWithCount(bag, im.createConsumable("smoke_bomb"), 3);
        addWithCount(bag, im.createConsumable("bomb_fire"), 5);
        addWithCount(bag, im.createConsumable("acid_flask"), 3);
        addWithCount(bag, im.createConsumable("key_copper"), 3);
        addWithCount(bag, im.createConsumable("key_silver"), 2);
        addWithCount(bag, im.createConsumable("key_gold"), 1);
        addWithCount(bag, im.createConsumable("diamond_drill"), 2);
        addWithCount(bag, im.createConsumable("polish_stone"), 3);
        addWithCount(bag, im.createConsumable("scroll_reset"), 1);
        addWithCount(bag, im.createConsumable("beacon_refresh"), 2);
        addWithCount(bag, im.createConsumable("incense_monster"), 3);
        addWithCount(bag, im.createConsumable("compass_treasure"), 2);
        addWithCount(bag, im.createConsumable("potion_bloodrage"), 3);
    }

    private static void addEquipment(List<Item> bag, EquipItem item) {
        if (item != null) {
            InventoryManager.addItem(bag, item);
        }
    }

    private static void addWithCount(List<Item> bag, Item item, int count) {
        if (item == null) return;
        item.setCount(Math.min(count, item.getMaxStack()));
        InventoryManager.addItem(bag, item);
    }

    public static void grantExp(@NonNull Context context, int exp) {
        if (exp <= 0) {
            return;
        }
        Character character = PlayerCharacterHolder.getOrCreate(context);
        character.gainExp(exp);
        FloatMsgOverlay.showFloatMsg(context, "已获得 " + exp + " 经验");
    }

    public static void grantTalentPoints(@NonNull Context context, int amount) {
        if (amount <= 0) {
            return;
        }
        Character character = PlayerCharacterHolder.getOrCreate(context);
        character.addTalentPoints(amount);
        FloatMsgOverlay.showFloatMsg(context, "已获得 " + amount + " 天赋点");
    }

    public static void grantSkillPoints(@NonNull Context context, int amount) {
        if (amount <= 0) {
            return;
        }
        Character character = PlayerCharacterHolder.getOrCreate(context);
        character.addSkillPoints(amount);
        FloatMsgOverlay.showFloatMsg(context, "已获得 " + amount + " 技能点");
    }

    /**
     * 设置测试角色属性
     * 血量1000/1000，物理防御50，魔法防御50，所有技能升级到1级
     */
    public static void setupTestCharacter(@NonNull Context context) {
        Character character = PlayerCharacterHolder.getOrCreate(context);

        // 设置血量为1000
        character.setCurrentHp(1000);
        character.setBaseMaxHp(1000);

        // 设置防御力为50
        character.setBasePhysicalDef(50);
        character.setBaseMagicalDef(50);

        // 将所有技能升级到1级
        Profession profession = character.getProfession();
        upgradeAllSkillsToLevel1(profession);

        FloatMsgOverlay.showFloatMsg(context, "✅ 测试角色已设置\nHP:1000/1000 防御:50/50 技能:1级");
    }

    /**
     * 将所有技能升级到1级
     */
    private static void upgradeAllSkillsToLevel1(Profession profession) {
        // 升级主动技能到1级
        for (String skillId : profession.getProfessionAllActiveSkillIds()) {
            if (!profession.getActiveSkillTree().isLearned(skillId)) {
                // 如果未学习，调用levelUpSkill会自动学习并升级到1级
                profession.getActiveSkillTree().levelUpSkill(skillId);
            }
        }

        // 升级被动技能到1级
        for (String skillId : profession.getProfessionAllPassiveSkillIds()) {
            if (!profession.getPassiveSkillTree().isLearned(skillId)) {
                profession.getPassiveSkillTree().levelUpSkill(skillId);
            }
        }

        // 升级事件技能到1级
        for (String skillId : profession.getProfessionAllEventSkillIds()) {
            if (!profession.getEventSkillTree().isLearned(skillId)) {
                profession.getEventSkillTree().levelUpSkill(skillId);
            }
        }
    }
}
