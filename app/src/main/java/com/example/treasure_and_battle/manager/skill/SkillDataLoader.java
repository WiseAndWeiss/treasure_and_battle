package com.example.treasure_and_battle.manager.skill;

import android.content.Context;
import android.util.Log;

import com.example.treasure_and_battle.manager.game.AssetConfigLoader;
import com.example.treasure_and_battle.model.skill.SkillTemplate;
import com.example.treasure_and_battle.skill.Skill;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 读取玩家和怪物的技能模板，在更新索引前校验标识、类型和技能实现。 */
public final class SkillDataLoader {
    private static final String TAG = "SkillDataLoader";

    private SkillDataLoader() {}

    public static Map<Integer, SkillTemplate> loadTemplates(Context context, String assetFileName) {
        Map<Integer, SkillTemplate> templates = new HashMap<>();
        loadInto(context, assetFileName, templates, new HashMap<>());
        return templates;
    }

    /** 加载失败时保留两个索引原有的内容和对应关系。 */
    public static void loadInto(Context context, String assetFileName,
                                Map<Integer, SkillTemplate> templateMap,
                                Map<String, Integer> skillIdToTemplateIdMap) {
        try {
            SkillConfigWrapper config = AssetConfigLoader.read(context, assetFileName,
                    SkillConfigWrapper.class, value -> validateTemplates(value.skill_templates));
            for (SkillTemplate template : config.skill_templates) {
                templateMap.put(template.getTemplateId(), template);
                skillIdToTemplateIdMap.put(template.getSkillId(), template.getTemplateId());
            }
        } catch (AssetConfigLoader.ConfigException e) {
            Log.e(TAG, e.getMessage(), e);
        }
    }

    static void validateTemplates(List<SkillTemplate> templates) {
        if (templates == null || templates.isEmpty()) {
            throw new IllegalArgumentException("Missing or empty skill_templates");
        }
        Set<Integer> templateIds = new HashSet<>();
        Set<String> skillIds = new HashSet<>();
        for (SkillTemplate template : templates) {
            if (template == null || template.getTemplateId() <= 0
                    || template.getSkillId() == null || template.getSkillId().trim().isEmpty()
                    || template.getMaxLevel() <= 0 || template.getSkillType() == null
                    || template.getSkillClassName() == null) {
                throw new IllegalArgumentException("A skill template is missing a required field");
            }
            if (!templateIds.add(template.getTemplateId()) || !skillIds.add(template.getSkillId())) {
                throw new IllegalArgumentException("Duplicate skill ID: " + template.getSkillId()
                        + " (" + template.getTemplateId() + ")");
            }
            validateImplementation(template);
        }
    }

    private static void validateImplementation(SkillTemplate template) {
        String className = template.getSkillClassName();
        try {
            Class.forName(className, false, Skill.class.getClassLoader())
                    .asSubclass(Skill.class).getConstructor(SkillTemplate.class);
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalArgumentException("Invalid implementation for skill "
                    + template.getSkillId() + ": " + className, e);
        }
    }

    private static class SkillConfigWrapper {
        List<SkillTemplate> skill_templates;
    }
}
