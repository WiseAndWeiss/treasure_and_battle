package com.example.treasure_and_battle.event;

import android.content.Context;

import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.EncounterRequest;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.event.EventManager;
import com.example.treasure_and_battle.manager.battle.MonsterManager;
import com.example.treasure_and_battle.manager.item.EquipmentManager;
import com.example.treasure_and_battle.manager.item.InventoryManager;
import com.example.treasure_and_battle.manager.item.ItemManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.Item;
import com.example.treasure_and_battle.model.item.ItemType;
import com.example.treasure_and_battle.model.item.consumable.ConsumableItem;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.gem.GemItem;
import com.example.treasure_and_battle.utils.AttributeUtils;
import com.example.treasure_and_battle.utils.RandomUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Resolves event plans and applies their confirmed changes to the current character. */
public class NeutralEventResolver {

    /** Fibonacci-like wishing costs per round */
    public static final int[] WISHING_AMOUNTS = {1, 2, 3, 5, 8, 13, 21, 34, 55, 89, 144, 233};

    // ====================== Result data classes ======================

    public static class ScholarResetResult {
        public boolean success;
        public String errorMessage;
        public int goldSpent = 500;
        public int talentRefunded;
        public int skillRefunded;
        public int currentGold;
    }

    public static class CampRestResult {
        public int maxHp;
        public int currentHp;
        public int healAmount;
        public int newHp;
        public boolean alreadyFull;
    }

    public enum CaveSettlement { APPLIED, LOW_HP, BAG_FULL, GOLD_OVERFLOW, ALREADY_APPLIED }

    /** One rolled outcome per cave step. Rendering this plan never changes the character. */
    public static final class CavePlan {
        public final int hpLoss;
        public final Item reward;
        public final int gold;
        public final EncounterRequest encounter;
        private boolean applied;

        private CavePlan(int hpLoss, Item reward, int gold, EncounterRequest encounter) {
            this.hpLoss = hpLoss;
            this.reward = reward;
            this.gold = gold;
            this.encounter = encounter;
        }
    }

    public static class ChestRollResult {
        public String chestName;
        public String keyId;
        /** Rarity options for equipment, ordered by weight */
        public Rarity[] equipRarities;
        /** Cumulative weight for each equip rarity (last must be 1.0) */
        public double[] equipWeights;
        /** Rarity options for gems */
        public Rarity[] gemRarities;
        /** Cumulative weight for each gem rarity */
        public double[] gemWeights;
        public int goldMin;
        public int goldMax;
        /** Gold chest special rule: one legendary, one epic */
        public boolean isGoldChest;
        /** Whether this chest requires a key to open */
        public boolean requiresKey = true;
    }

    public static class ChestOpenResult {
        public boolean hasKey;
        public String keyName;
        public boolean keyConsumed;
        public int goldGained;
        public int currentGold;
        public String equipName;
        public String equipRarityDisplay;
        public boolean equipAdded;
        public String gemName;
        public String gemRarityDisplay;
        public boolean gemAdded;
        public boolean bagFull;
    }

    public static class TravelerRequestResult {
        public boolean hasEligibleItems;
        public Item matchedItem;
        private int bagSlot;
        private boolean fulfilled;
        public int requiredRarityId;
        public ItemType requiredType;
        public String requestDesc;
    }

    public static class TravelerRewardResult {
        public boolean success;
        public String errorMessage;
        public int goldReward;
        public String itemName;
        public int currentGold;
    }

    public static class CasinoResult {
        /** true=win, false=lose, null=tie */
        public Boolean won;
        public int goldChange;
        public int currentGold;
    }

    public static class MysteryBoxResult {
        public boolean success;
        public Item item;
        public boolean added;
        public boolean bagFull;
        public int currentGold;
        public Rarity rarity;
    }

    public static class WishingResult {
        /** null means nothing happened */
        public Rarity rarity;
        public Item reward;
        public String rewardName;
        public boolean added;
        public String rarityDisplay;
        public int currentGold;
    }

    public static class AlterSacrificeResult {
        public boolean success;
        public String errorMessage;
        public Item reward;
        public String rewardName;
        public String rewardRarityDisplay;
        public boolean rewardAdded;
        public int totalSacrificed;
        /** Rollback info: index -> {count, originalCount} */
        public int[][] rollback;
    }

    public static class GemUpgradeResult {
        public boolean success;
        public String errorMessage;
        public GemItem upgradedGem;
        public String nextRarityDisplay;
    }

    // ====================== Event Methods ======================

    /**
     * Scholar reset: spend 500 gold to reset all talent and skill points.
     */
    public static ScholarResetResult resolveScholarReset(Character ch) {
        ScholarResetResult result = new ScholarResetResult();
        if (!ch.spendGold(500)) {
            result.success = false;
            result.errorMessage = "你的金币不足500，无法支付洗点费用。";
            return result;
        }
        int oldTalent = ch.getTalentPoints();
        int oldSkill = ch.getSkillPoints();
        ch.resetAllTalentPoints();
        int skillRefund = 0;
        if (ch.getProfession() != null) {
            skillRefund += ch.getProfession().getActiveSkillTree().resetAllSkills();
            skillRefund += ch.getProfession().getPassiveSkillTree().resetAllSkills();
            skillRefund += ch.getProfession().getEventSkillTree().resetAllSkills();
        }
        ch.addSkillPoints(skillRefund);
        result.success = true;
        result.talentRefunded = ch.getTalentPoints() - oldTalent;
        result.skillRefunded = ch.getSkillPoints() - oldSkill;
        result.currentGold = ch.getGold();
        return result;
    }

    /**
     * Camp rest: heal 30% of max HP using AttributeUtils for accurate maxHp.
     */
    public static CampRestResult resolveCampRest(Character ch) {
        CampRestResult result = new CampRestResult();
        result.maxHp = AttributeUtils.calculateCharacterAttributes(ch).maxHp;
        result.currentHp = ch.getCurrentHp();
        if (result.currentHp >= result.maxHp) {
            result.alreadyFull = true;
            return result;
        }
        result.healAmount = (int) (result.maxHp * 0.3);
        result.newHp = Math.min(result.currentHp + result.healAmount, result.maxHp);
        ch.setCurrentHp(result.newHp);
        result.healAmount = result.newHp - result.currentHp; // actual heal after clamping
        return result;
    }

    /** Prepares a stable roll for the current cave step without applying the outcome. */
    public static CavePlan planCaveStep(int step, Character character, Context context) {
        if (step < 0 || step > 3) throw new IllegalArgumentException("Invalid cave step");
        if (step == 2) {
            int hpLoss = (AttributeUtils.calculateCharacterAttributes(character).maxHp + 5) / 6;
            return new CavePlan(hpLoss, null, 0, null);
        }

        int level = Math.max(1, character.getLevel() + RandomUtils.getRandomInt(-3, 3));
        if (step < 2) {
            boolean entrance = step == 0;
            int hpLoss = entrance ? (character.getCurrentHp() + 9) / 10
                    : (AttributeUtils.calculateCharacterAttributes(character).maxHp + 7) / 8;
            Rarity rarity = entrance
                    ? (Math.random() < 0.5 ? Rarity.COMMON : Rarity.UNCOMMON)
                    : (Math.random() < 0.6 ? Rarity.UNCOMMON : Rarity.RARE);
            return new CavePlan(hpLoss, caveReward(context, level, rarity, false), 0, null);
        }

        Random random = new Random();
        if (random.nextBoolean()) {
            MonsterManager monsters = MonsterManager.getInstance(context);
            int templateId = monsters.pickRandomMonsterTemplateId(
                    new int[]{Rarity.RARE.getId(), Rarity.EPIC.getId()},
                    new String[]{"BANDIT", "CULTIST"}, random);
            if (templateId == 0) templateId = monsters.pickRandomMonsterTemplateId(random);
            if (templateId > 0) {
                EncounterRequest encounter = EncounterRequest.single(templateId, BattleContext.SurpriseDirection.NONE);
                return new CavePlan(0, null, 0, encounter);
            }
        }
        int gold = 500 + random.nextInt(1001);
        Rarity rarity = random.nextBoolean() ? Rarity.RARE : Rarity.EPIC;
        return new CavePlan(0, caveReward(context, level, rarity, true), gold, null);
    }

    private static Item caveReward(Context context, int level, Rarity rarity, boolean treasureRoom) {
        if (Math.random() < 0.4) {
            EquipmentManager equipment = EquipmentManager.getInstance(context);
            return equipment.generateEquip(equipment.getRandomTemplateId(), level, rarity);
        }
        ItemManager items = ItemManager.getInstance(context);
        Item first = treasureRoom ? items.getRandomGemByRarity(rarity) : items.getRandomConsumableByRarity(rarity);
        if (first != null) return first;
        return treasureRoom ? items.getRandomConsumableByRarity(rarity) : items.getRandomGemByRarity(rarity);
    }

    /** The game thread applies the reward and HP/gold outcome once, after all checks pass. */
    public static CaveSettlement settleCaveStep(Character character, CavePlan plan) {
        if (plan.applied) return CaveSettlement.ALREADY_APPLIED;
        if (plan.hpLoss > 0 && character.getCurrentHp() <= plan.hpLoss) return CaveSettlement.LOW_HP;
        if ((long) character.getGold() + plan.gold > Integer.MAX_VALUE) return CaveSettlement.GOLD_OVERFLOW;
        if (plan.reward != null && !InventoryManager.addItem(character.getBagItems(), plan.reward)) {
            return CaveSettlement.BAG_FULL;
        }
        if (plan.hpLoss > 0) character.setCurrentHp(character.getCurrentHp() - plan.hpLoss);
        if (plan.gold > 0) character.addGold(plan.gold);
        plan.applied = true;
        return CaveSettlement.APPLIED;
    }

    /**
     * Roll a chest type with probability distribution:
     * Wood 40%, Copper 30%, Silver 20%, Gold 10%.
     */
    public static ChestRollResult rollChestType() {
        ChestRollResult result = new ChestRollResult();
        double roll = Math.random();
        if (roll < 0.10) {
            // 金制宝箱 10%
            result.chestName = "金宝箱";
            result.keyId = "key_gold";
            result.goldMin = 501;
            result.goldMax = 999;
            result.isGoldChest = true;
        } else if (roll < 0.30) {
            // 银质宝箱 20%
            result.chestName = "银宝箱";
            result.keyId = "key_silver";
            result.goldMin = 301;
            result.goldMax = 399;
            result.equipRarities = new Rarity[]{Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC};
            result.equipWeights = new double[]{0.1, 0.5, 1.0};
            result.gemRarities = new Rarity[]{Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC};
            result.gemWeights = new double[]{0.1, 0.5, 1.0};
        } else if (roll < 0.60) {
            // 铜质宝箱 30%
            result.chestName = "铜宝箱";
            result.keyId = "key_copper";
            result.goldMin = 101;
            result.goldMax = 199;
            result.equipRarities = new Rarity[]{Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE};
            result.equipWeights = new double[]{0.3, 0.6, 1.0};
            result.gemRarities = new Rarity[]{Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE};
            result.gemWeights = new double[]{0.3, 0.6, 1.0};
        } else {
            // 木质宝箱 40%
            result.chestName = "木宝箱";
            result.keyId = "key_wood";
            result.goldMin = 1;
            result.goldMax = 99;
            result.requiresKey = false;
            result.equipRarities = new Rarity[]{Rarity.COMMON, Rarity.UNCOMMON};
            result.equipWeights = new double[]{0.7, 1.0};
            result.gemRarities = new Rarity[]{Rarity.COMMON, Rarity.UNCOMMON};
            result.gemWeights = new double[]{0.7, 1.0};
        }
        return result;
    }

    /**
     * Open a chest: consume key, generate gold and items.
     * Reward rarities follow chest type probability distribution.
     * Gold chest: one Legendary + one Epic guaranteed.
     */
    public static ChestOpenResult openChest(Character ch, Context ctx, ChestRollResult chestInfo) {
        ChestOpenResult result = new ChestOpenResult();
        result.keyName = getKeyName(chestInfo.keyId);
        List<Item> bag = ch.getBagItems();

        if (chestInfo.requiresKey) {
            ConsumableItem keyItem = findConsumableById(bag, chestInfo.keyId);
            if (keyItem == null) {
                result.hasKey = false;
                return result;
            }
            result.hasKey = true;

            keyItem.setCount(keyItem.getCount() - 1);
            if (keyItem.getCount() <= 0) {
                InventoryManager.removeItem(bag, keyItem);
            }
            result.keyConsumed = true;
        } else {
            result.hasKey = true;
        }

        EquipmentManager em = EquipmentManager.getInstance(ctx);
        ItemManager im = ItemManager.getInstance(ctx);
        result.goldGained = chestInfo.goldMin + (int) (Math.random() * (chestInfo.goldMax - chestInfo.goldMin + 1));
        ch.addGold(result.goldGained);
        result.currentGold = ch.getGold();

        int equipLevel = ch.getLevel() + RandomUtils.getRandomInt(-3, 3);
        equipLevel = Math.max(1, equipLevel);

        if (chestInfo.isGoldChest) {
            // Gold chest: one Legendary + one Epic
            boolean equipLegendary = Math.random() < 0.5;
            Rarity equipRarity = equipLegendary ? Rarity.LEGENDARY : Rarity.EPIC;
            Rarity gemRarity = equipLegendary ? Rarity.EPIC : Rarity.LEGENDARY;

            EquipItem equip = em.generateEquip(em.getRandomTemplateId(), equipLevel, equipRarity);
            if (equip != null) {
                result.equipName = equip.getName();
                result.equipRarityDisplay = equip.getRarity().getDisplayName();
                result.equipAdded = InventoryManager.addItem(bag, equip);
                if (!result.equipAdded) result.bagFull = true;
            }

            GemItem gem = im.getRandomGemByRarity(gemRarity);
            if (gem != null) {
                result.gemName = gem.getName();
                result.gemRarityDisplay = gem.getRarity().getDisplayName();
                result.gemAdded = InventoryManager.addItem(bag, gem);
                if (!result.gemAdded) result.bagFull = true;
            }
        } else {
            // Weighted random for equip rarity
            Rarity equipRarity = pickWeightedRarity(chestInfo.equipRarities, chestInfo.equipWeights);
            EquipItem equip = em.generateEquip(em.getRandomTemplateId(), equipLevel, equipRarity);
            if (equip != null) {
                result.equipName = equip.getName();
                result.equipRarityDisplay = equip.getRarity().getDisplayName();
                result.equipAdded = InventoryManager.addItem(bag, equip);
                if (!result.equipAdded) result.bagFull = true;
            }

            // Weighted random for gem rarity
            Rarity gemRarity = pickWeightedRarity(chestInfo.gemRarities, chestInfo.gemWeights);
            GemItem gem = im.getRandomGemByRarity(gemRarity);
            if (gem != null) {
                result.gemName = gem.getName();
                result.gemRarityDisplay = gem.getRarity().getDisplayName();
                result.gemAdded = InventoryManager.addItem(bag, gem);
                if (!result.gemAdded) result.bagFull = true;
            }
        }

        return result;
    }

    private static Rarity pickWeightedRarity(Rarity[] rarities, double[] weights) {
        double roll = Math.random();
        for (int i = 0; i < weights.length; i++) {
            if (roll < weights[i]) return rarities[i];
        }
        return rarities[rarities.length - 1];
    }

    /**
     * Build a traveler request: pick a random eligible item from the bag to ask for.
     */
    public static TravelerRequestResult buildTravelerRequest(Character ch) {
        TravelerRequestResult result = new TravelerRequestResult();
        List<Item> bag = ch.getBagItems();

        List<Integer> eligibleSlots = new ArrayList<>();
        for (int slot = 0; slot < bag.size(); slot++) {
            Item item = bag.get(slot);
            if (item != null && item.getType() != ItemType.MATERIAL && item.getCount() > 0) {
                eligibleSlots.add(slot);
            }
        }
        if (eligibleSlots.isEmpty()) return result;

        result.hasEligibleItems = true;
        result.bagSlot = eligibleSlots.get((int) (Math.random() * eligibleSlots.size()));
        Item match = bag.get(result.bagSlot);
        result.matchedItem = match;
        result.requiredRarityId = match.getRarity().getId();
        result.requiredType = match.getType();

        String typeName;
        switch (result.requiredType) {
            case EQUIPMENT: typeName = "装备"; break;
            case CONSUMABLE: typeName = "药水"; break;
            case GEM: typeName = "宝石"; break;
            default: typeName = "物品"; break;
        }
        result.requestDesc = "一件" + match.getRarity().getDisplayName() + "品质的" + typeName;
        return result;
    }

    /** Gives a reward only after debiting one item from the exact selected stack. */
    public static TravelerRewardResult resolveTravelerReward(Character character, TravelerRequestResult request) {
        TravelerRewardResult result = new TravelerRewardResult();
        if (request == null || request.matchedItem == null || request.fulfilled) {
            result.errorMessage = "无法交付旅人请求的物品。";
            return result;
        }
        int rarityMultiplier = request.requiredRarityId + 1;
        int reward = 50 + rarityMultiplier * 50 + (int) (Math.random() * (rarityMultiplier * 100 + 1));
        if ((long) character.getGold() + reward > Integer.MAX_VALUE) {
            result.errorMessage = "金币已达上限，无法领取旅人的报酬。";
            return result;
        }
        if (!InventoryManager.removeQuantity(character.getBagItems(), request.bagSlot, request.matchedItem, 1)) {
            result.errorMessage = "背包中的物品已变化，未完成交付。";
            return result;
        }
        request.fulfilled = true;
        character.addGold(reward);
        result.success = true;
        result.itemName = request.matchedItem.getName();
        result.goldReward = reward;
        result.currentGold = character.getGold();
        return result;
    }

    /**
     * Casino wagon: bet 100 gold, 40% win / 30% tie / 30% lose.
     * Character must already have gold spent (the Activity checks and spends).
     */
    public static CasinoResult resolveCasinoWager(Character ch) {
        CasinoResult result = new CasinoResult();
        int roll = (int) (Math.random() * 100);
        if (roll < 40) {
            ch.addGold(200);
            result.won = true;
            result.goldChange = 200;
        } else if (roll < 70) {
            ch.addGold(100);
            result.won = null; // tie
            result.goldChange = 100;
        } else {
            result.won = false;
            result.goldChange = 0;
        }
        result.currentGold = ch.getGold();
        return result;
    }

    /**
     * Mystery box: generate a random item (equip/consumable/gem) of random rarity.
     * Character must already have 200 gold spent (the Activity checks and spends).
     */
    public static MysteryBoxResult resolveMysteryBox(Character ch, Context ctx) {
        MysteryBoxResult result = new MysteryBoxResult();
        result.success = true;
        ItemManager im = ItemManager.getInstance(ctx);
        EquipmentManager em = EquipmentManager.getInstance(ctx);
        Rarity[] rarities = {Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC};
        result.rarity = rarities[(int) (Math.random() * rarities.length)];

        int roll = (int) (Math.random() * 3);
        int equipLevel = ch.getLevel() + RandomUtils.getRandomInt(-3, 3);
        equipLevel = Math.max(1, equipLevel);
        if (roll == 0) {
            result.item = em.generateEquip(em.getRandomTemplateId(), equipLevel, result.rarity);
        } else if (roll == 1) {
            result.item = im.getRandomConsumableByRarity(result.rarity);
        } else {
            result.item = im.getRandomGemByRarity(result.rarity);
        }

        if (result.item != null) {
            result.added = InventoryManager.addItem(ch.getBagItems(), result.item);
            if (!result.added) result.bagFull = true;
        }
        result.currentGold = ch.getGold();
        return result;
    }

    /**
     * Wishing well: spend coins and roll for a reward.
     * Character must already have coins spent (the Activity checks and spends).
     */
    public static WishingResult resolveWishingWellWish(Character ch, Context ctx, int wishingRound, int coins) {
        WishingResult result = new WishingResult();
        double cp = Math.min(coins * 0.005, 0.70);
        double up = Math.min(coins * 0.0001, 0.04);
        double rp = Math.min(coins * 0.0001, 0.04);
        double ep = Math.min(coins * 0.000005, 0.002);
        double lp = Math.min(coins * 0.000005, 0.002);

        double roll = Math.random();
        Rarity rr = null;
        double cum = cp; if (roll < cum) rr = Rarity.COMMON;
        cum += up; if (rr == null && roll < cum) rr = Rarity.UNCOMMON;
        cum += rp; if (rr == null && roll < cum) rr = Rarity.RARE;
        cum += ep; if (rr == null && roll < cum) rr = Rarity.EPIC;
        cum += lp; if (rr == null && roll < cum) rr = Rarity.LEGENDARY;

        result.rarity = rr;
        result.currentGold = ch.getGold();

        if (rr == null) return result;

        EquipmentManager em = EquipmentManager.getInstance(ctx);
        ItemManager im = ItemManager.getInstance(ctx);

        int equipLevel = ch.getLevel() + RandomUtils.getRandomInt(-3, 3);
        equipLevel = Math.max(1, equipLevel);
        int tr = (int) (Math.random() * 3);
        if (tr == 0) result.reward = em.generateEquip(em.getRandomTemplateId(), equipLevel, rr);
        else if (tr == 1) result.reward = im.getRandomConsumableByRarity(rr);
        else result.reward = im.getRandomGemByRarity(rr);
        if (result.reward == null) result.reward = em.generateEquip(em.getRandomTemplateId(), equipLevel, rr);

        result.rarityDisplay = rr.getDisplayName();
        if (result.reward != null) {
            result.rewardName = result.reward.getName();
            result.added = InventoryManager.addItem(ch.getBagItems(), result.reward);
        }
        return result;
    }

    /**
     * Get the cost for a given wishing round.
     */
    public static int getWishingCost(int round) {
        return WISHING_AMOUNTS[Math.min(round, WISHING_AMOUNTS.length - 1)];
    }

    /**
     * Mysterious altar sacrifice: validate selection, consume items, generate upgraded reward.
     * On failure (e.g., bag full), rolls back consumption.
     */
    public static AlterSacrificeResult resolveAlterSacrifice(List<Item> bag, List<Item> eligible,
                                                               int[] sacrificeCounts, Context ctx, Character ch) {
        AlterSacrificeResult result = new AlterSacrificeResult();
        int total = 0;
        for (int c : sacrificeCounts) total += c;
        if (total != 3) {
            result.success = false;
            result.errorMessage = "需要恰好3件物品。";
            return result;
        }

        if (!isSacCountsValid(eligible, sacrificeCounts)) {
            result.success = false;
            result.errorMessage = "选中的物品品质不一致！";
            return result;
        }

        Item first = null;
        for (int i = 0; i < sacrificeCounts.length; i++)
            if (sacrificeCounts[i] > 0) { first = eligible.get(i); break; }
        if (first == null) {
            result.success = false;
            result.errorMessage = "未选中物品。";
            return result;
        }

        Rarity fromR = first.getRarity();
        Rarity toR = Rarity.fromId(fromR.getId() + 1);
        if (toR == null) {
            result.success = false;
            result.errorMessage = "已达到最高品质，无法升阶！";
            return result;
        }

        // Consume items (with rollback info)
        result.rollback = new int[sacrificeCounts.length][2];
        for (int i = 0; i < sacrificeCounts.length; i++) {
            int n = sacrificeCounts[i];
            result.rollback[i][0] = n;
            if (n <= 0) continue;
            Item item = eligible.get(i);
            result.rollback[i][1] = item.getCount();
            item.setCount(item.getCount() - n);
            if (item.getCount() <= 0) InventoryManager.removeItem(bag, item);
        }

        ItemType rewardType = pickRewardTypeByWeight(eligible, sacrificeCounts);
        Item reward = generateReward(rewardType, toR, ctx, ch);
        result.reward = reward;
        result.totalSacrificed = total;

        if (reward == null) {
            result.success = true;
            result.rewardAdded = false;
            return result;
        }

        result.rewardName = reward.getName();
        result.rewardRarityDisplay = reward.getRarity().getDisplayName();

        if (!InventoryManager.addItem(bag, reward)) {
            // Rollback consumption
            for (int i = 0; i < result.rollback.length; i++) {
                int n = result.rollback[i][0];
                if (n <= 0) continue;
                Item item = eligible.get(i);
                item.setCount(result.rollback[i][1]);
                if (n == result.rollback[i][1]) InventoryManager.addItem(bag, item);
            }
            result.success = false;
            result.errorMessage = "背包已满，无法获得献祭奖励！物品已归还。";
            return result;
        }

        result.success = true;
        result.rewardAdded = true;
        return result;
    }

    /**
     * Upgrade a gem to the next rarity tier.
     * Returns the upgraded gem or null if upgrade fails.
     */
    public static GemUpgradeResult resolveGemUpgrade(GemItem gem, Character ch, Context ctx) {
        GemUpgradeResult result = new GemUpgradeResult();
        int currentRarityId = gem.getRarity().getId();
        Rarity nextRarity = Rarity.fromId(currentRarityId + 1);
        result.nextRarityDisplay = nextRarity != null ? nextRarity.getDisplayName() : "???";

        GemItem upgraded = ItemManager.getInstance(ctx).createGem(
                gem.getGemType().toLowerCase() + "_" + nextRarity.name().toLowerCase());
        if (upgraded == null) {
            result.success = false;
            result.errorMessage = "宝石升级失败：无法找到对应模板。";
            return result;
        }

        List<Item> bag = ch.getBagItems();
        gem.setCount(gem.getCount() - 1);
        if (gem.getCount() <= 0) InventoryManager.removeItem(bag, gem);

        if (!InventoryManager.addItem(bag, upgraded)) {
            // Rollback
            gem.setCount(gem.getCount() + 1);
            if (gem.getCount() == 1) InventoryManager.addItem(bag, gem);
            result.success = false;
            result.errorMessage = "宝石升级失败：背包已满！";
            return result;
        }

        result.success = true;
        result.upgradedGem = upgraded;
        return result;
    }

    /** Pays only after locating an unexpired marker that can actually be revealed. */
    public static String resolveDivination(Character ch, Context ctx) {
        return EventManager.getInstance(ctx.getApplicationContext()).revealUnknownEvent(() -> ch.spendGold(300));
    }

    // ====================== Helper Methods ======================

    public static int countItemsByRarity(List<Item> bag, Rarity rarity) {
        int count = 0;
        for (Item item : bag)
            if (item != null && item.getType() != ItemType.MATERIAL && item.getRarity() == rarity)
                count += item.getCount();
        return count;
    }

    public static boolean isSacCountsValid(List<Item> items, int[] counts) {
        Item first = null;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] <= 0) continue;
            if (first == null) { first = items.get(i); continue; }
            Item t = items.get(i);
            if (t.getRarity() != first.getRarity()) return false;
        }
        return first != null;
    }

    public static ItemType pickRewardTypeByWeight(List<Item> items, int[] counts) {
        int equipCount = 0, consumableCount = 0, gemCount = 0;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] <= 0) continue;
            Item item = items.get(i);
            if (item.getType() == ItemType.EQUIPMENT) equipCount += counts[i];
            else if (item.getType() == ItemType.CONSUMABLE) consumableCount += counts[i];
            else if (item.getType() == ItemType.GEM) gemCount += counts[i];
        }
        int totalWeight = equipCount + consumableCount + gemCount;
        if (totalWeight == 0) return ItemType.EQUIPMENT;
        int roll = new Random().nextInt(totalWeight);
        if (roll < equipCount) return ItemType.EQUIPMENT;
        if (roll < equipCount + consumableCount) return ItemType.CONSUMABLE;
        return ItemType.GEM;
    }

    public static Item generateReward(ItemType type, Rarity rarity, Context ctx, Character ch) {
        if (type == ItemType.EQUIPMENT) {
            EquipmentManager em = EquipmentManager.getInstance(ctx);
            int equipLevel = ch.getLevel() + RandomUtils.getRandomInt(-3, 3);
            equipLevel = Math.max(1, equipLevel);
            return em.generateEquip(em.getRandomTemplateId(), equipLevel, rarity);
        }
        if (type == ItemType.CONSUMABLE)
            return ItemManager.getInstance(ctx).getRandomConsumableByRarity(rarity);
        return ItemManager.getInstance(ctx).getRandomGemByRarity(rarity);
    }

    public static ConsumableItem findConsumableById(List<Item> bag, String id) {
        for (Item item : bag) {
            if (item instanceof ConsumableItem && id.equals(item.getId())) {
                return (ConsumableItem) item;
            }
        }
        return null;
    }

    public static String getKeyName(String keyId) {
        if ("key_gold".equals(keyId)) return "金钥匙";
        if ("key_silver".equals(keyId)) return "银钥匙";
        if ("key_copper".equals(keyId)) return "铜钥匙";
        return "木钥匙";
    }
}
