package com.example.treasure_and_battle.manager.affix;

import android.content.Context;
import android.util.Log;

import com.example.treasure_and_battle.manager.game.AssetConfigLoader;
import com.example.treasure_and_battle.affix.BaseEquipAffix;
import com.example.treasure_and_battle.affix.EquipAffixFactory;
import com.example.treasure_and_battle.utils.RngEngine;

import com.example.treasure_and_battle.model.affix.EquipAffixTemplate;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.equip.EquipCategory;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.utils.RandomUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class EquipAffixManager {
    private static EquipAffixManager instance;
    private final Random rng = new Random();

    private final Map<Integer, EquipAffixTemplate> templateMap;

    private EquipAffixManager(Context context) {
        templateMap = loadTemplates(context);
    }

    public static synchronized EquipAffixManager getInstance(Context context) {
        if (instance == null) {
            instance = new EquipAffixManager(context);
        }
        return instance;
    }

    private static Map<Integer, EquipAffixTemplate> loadTemplates(Context context) {
        try {
            return AssetConfigLoader.readIndex(context, "configs/equip_affix_config.json", ConfigWrapper.class,
                    wrapper -> wrapper.affix_templates, template -> {
                        if (template.getTemplateId() <= 0 || template.getAffixClass() == null
                                || template.getAffixClass().isEmpty()) {
                            throw new IllegalArgumentException("Invalid equipment affix template");
                        }
                        return template.getTemplateId();
                    });
        } catch (AssetConfigLoader.ConfigException e) {
            Log.e("EquipAffixManager", e.getMessage(), e);
            return Collections.emptyMap();
        }
    }

    public List<BaseEquipAffix> generateAffixForEquipment(EquipItem equipment) {
        List<BaseEquipAffix> affixList = new ArrayList<>();
        Rarity equipmentRarity = equipment.getRarity();
        int affixCount = equipmentRarity.getAffixCount();
        EquipCategory category = equipment.getSlot().getCategory();
        int affixRarityBonus = equipmentRarity.getAffixRarityBonus();

        addPityAffix(affixList, category, equipmentRarity);
        if (affixList.isEmpty()) return affixList;

        for (int i = 1; i < affixCount; i++) {
            Rarity targetRarity = rollNonPityRarity(affixRarityBonus);
            addOneAffix(affixList, category, targetRarity, false);
        }

        return affixList;
    }

    private void addPityAffix(List<BaseEquipAffix> list, EquipCategory category, Rarity pityRarity) {
        EquipAffixTemplate template = getRandomEquipTemplate(category, pityRarity);
        if (template == null) {
            template = getRandomEquipTemplate(category, null);
            if (template == null) return;
        }

        EquipAffixTemplate.RarityParam param = resolveRarityParamExactOrMax(template, pityRarity);
        if (param == null) return;

        float randomValue = RandomUtils.getRandomFloat(param.getMinValue(), param.getMaxValue());
        EquipCategory[] categories = getCategoriesFromTemplate(template);

        BaseEquipAffix affix = EquipAffixFactory.create(
                template, Rarity.fromId(param.getRarityId()), template.getTriggerType(),
                categories, randomValue, param);
        if (affix != null) list.add(affix);
    }

    private void addOneAffix(List<BaseEquipAffix> list, EquipCategory category,
                              Rarity targetRarity, boolean isPity) {
        EquipAffixTemplate template = getRandomEquipTemplate(category, targetRarity);
        if (template == null) {
            template = getRandomEquipTemplate(category, null);
            if (template == null) return;
        }

        EquipAffixTemplate.RarityParam param = isPity
                ? resolveRarityParamExactOrMax(template, targetRarity)
                : resolveRarityParam(template, targetRarity);
        if (param == null) return;

        float randomValue = RandomUtils.getRandomFloat(param.getMinValue(), param.getMaxValue());
        EquipCategory[] categories = getCategoriesFromTemplate(template);

        BaseEquipAffix affix = EquipAffixFactory.create(
                template, Rarity.fromId(param.getRarityId()), template.getTriggerType(),
                categories, randomValue, param);
        if (affix != null) list.add(affix);
    }

    private Rarity rollNonPityRarity(int affixRarityBonus) {
        Rarity[] all = Rarity.values();
        float totalWeight = 0f;
        for (Rarity r : all) {
            totalWeight += r.getGlobalProbability();
        }
        float roll = rng.nextFloat() * totalWeight;
        float cumulative = 0f;
        Rarity base = Rarity.COMMON;
        for (Rarity r : all) {
            cumulative += r.getGlobalProbability();
            if (roll < cumulative) {
                base = r;
                break;
            }
        }
        return RngEngine.upgradeRarity(base, affixRarityBonus);
    }

    private EquipAffixTemplate.RarityParam resolveRarityParamExactOrMax(
            EquipAffixTemplate template, Rarity targetRarity) {
        if (template.getRarityParams() == null || template.getRarityParams().isEmpty()) {
            return null;
        }
        int ordinal = targetRarity.ordinal();
        for (EquipAffixTemplate.RarityParam p : template.getRarityParams()) {
            if (p.getRarityId() == ordinal) return p;
        }
        EquipAffixTemplate.RarityParam best = null;
        for (EquipAffixTemplate.RarityParam p : template.getRarityParams()) {
            if (p.getRarityId() <= ordinal) {
                if (best == null || p.getRarityId() > best.getRarityId()) {
                    best = p;
                }
            }
        }
        return best;
    }

    private EquipAffixTemplate.RarityParam resolveRarityParam(EquipAffixTemplate template, Rarity targetRarity) {
        if (targetRarity == null) {
            if (template.getRarityParams() != null && !template.getRarityParams().isEmpty()) {
                return template.getRarityParams().get(0);
            }
            return null;
        }
        List<EquipAffixTemplate.RarityParam> eligible = new ArrayList<>();
        int maxOrdinal = targetRarity.ordinal();
        for (EquipAffixTemplate.RarityParam p : template.getRarityParams()) {
            if (p.getRarityId() <= maxOrdinal) {
                eligible.add(p);
            }
        }
        if (eligible.isEmpty()) return null;
        return eligible.get(RandomUtils.getRandomInt(0, eligible.size() - 1));
    }

    public BaseEquipAffix generateSingleAffixForEquipment(EquipItem equipment) {
        Rarity equipmentRarity = equipment.getRarity();
        List<Rarity> generatedRarities = RngEngine.generateRaritiesWithPity(
                1, Rarity.COMMON, 0f, true, equipmentRarity);

        EquipCategory category = equipment.getSlot().getCategory();

        for (Rarity targetRarity : generatedRarities) {
            EquipAffixTemplate template = getRandomEquipTemplate(category, targetRarity);
            if (template == null) {
                template = getRandomEquipTemplate(category, null);
                if (template == null) return null;
            }

            EquipAffixTemplate.RarityParam param = resolveRarityParamExactOrMax(template, targetRarity);
            if (param == null) return null;

            float randomValue = RandomUtils.getRandomFloat(param.getMinValue(), param.getMaxValue());
            EquipCategory[] categories = getCategoriesFromTemplate(template);

            BaseEquipAffix affix = EquipAffixFactory.create(
                    template, Rarity.fromId(param.getRarityId()), template.getTriggerType(),
                    categories, randomValue, param);
            if (affix != null) {
                return affix;
            }
        }
        return null;
    }

    private EquipAffixTemplate getRandomEquipTemplate(EquipCategory category, Rarity targetRarity) {
        List<EquipAffixTemplate> validTemplates = new ArrayList<>();
        for (EquipAffixTemplate template : templateMap.values()) {
            boolean matchCategory = false;
            String[] cats = template.getAllowCategories();
            if (cats == null || cats.length == 0) {
                matchCategory = true;
            } else {
                for (String sc : cats) {
                    if (sc.equals(category.name())) {
                        matchCategory = true;
                        break;
                    }
                }
            }

            boolean matchRarity = true;
            if (targetRarity != null) {
                matchRarity = template.hasRarityParamUpTo(targetRarity.ordinal());
            }

            if (matchCategory && matchRarity) {
                validTemplates.add(template);
            }
        }
        if (validTemplates.isEmpty()) return null;
        return validTemplates.get(RandomUtils.getRandomInt(0, validTemplates.size() - 1));
    }

    private EquipCategory[] getCategoriesFromTemplate(EquipAffixTemplate template) {
        String[] cats = template.getAllowCategories();
        if (cats == null) return new EquipCategory[0];
        EquipCategory[] res = new EquipCategory[cats.length];
        for (int i = 0; i < cats.length; i++) {
            res[i] = EquipCategory.valueOf(cats[i]);
        }
        return res;
    }

    private static class ConfigWrapper {
        List<EquipAffixTemplate> affix_templates;
    }
}
