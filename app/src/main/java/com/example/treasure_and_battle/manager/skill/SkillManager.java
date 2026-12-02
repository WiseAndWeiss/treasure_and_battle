package com.example.treasure_and_battle.manager.skill;

import android.content.Context;
import android.util.Log;

import com.example.treasure_and_battle.manager.game.AssetConfigLoader;
import com.example.treasure_and_battle.model.skill.SkillTemplate;
import com.example.treasure_and_battle.model.skill.SkillTreeTemplate;
import com.example.treasure_and_battle.skill.Skill;
import com.example.treasure_and_battle.skill.SkillTree;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Skill统一管理类
 * 单例模式，负责Skill和SkillTree的加载、生成和管理
 */
public class SkillManager {
    private static final String TAG = "SkillManager";
    private static SkillManager instance;
    private Context context;

    // 技能模板库
    private Map<Integer, SkillTemplate> templateMap = new HashMap<>();
    // 技能ID到模板ID的映射（用于通过skillId查找）
    private Map<String, Integer> skillIdToTemplateIdMap = new HashMap<>();

    // 技能树模板库
    private Map<Integer, SkillTreeTemplate> skillTreeTemplateMap = new HashMap<>();
    // 技能树ID到模板ID的映射
    private Map<String, Integer> skillTreeIdToTemplateIdMap = new HashMap<>();

    private SkillManager(Context context) {
        // 直接使用传入的Context，避免在测试环境中getApplicationContext()的问题
        if (context == null) {
            throw new IllegalArgumentException("Context cannot be null");
        }
        this.context = context;
        loadSkillTemplates();
        loadSkillTreeTemplates();
    }

    public static synchronized SkillManager getInstance(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context cannot be null");
        }
        if (instance == null) {
            instance = new SkillManager(context);
        }
        return instance;
    }

    // ====================== 1. 加载技能模板 ======================
    private void loadSkillTemplates() {
        SkillDataLoader.loadInto(context, "configs/skill_config.json",
                templateMap, skillIdToTemplateIdMap);
    }

    // ====================== 2. 通过模板ID创建技能实例 ======================
    /**
     * 通过模板ID创建技能实例（默认等级为0，未学习状态）
     * @param templateId 技能模板ID
     * @return 技能实例，如果模板不存在则返回null
     */
    public Skill createSkillByTemplateId(int templateId) {
        return createSkillByTemplateId(templateId, 0);
    }

    /**
     * 通过模板ID创建技能实例并指定等级
     * @param templateId 技能模板ID
     * @param level 技能等级（0表示未学习，1-maxLevel表示已学习）
     * @return 技能实例，如果模板不存在或等级无效则返回null
     */
    public Skill createSkillByTemplateId(int templateId, int level) {
        SkillTemplate template = templateMap.get(templateId);
        if (template == null) {
            return null;
        }

        // 验证等级有效性
        if (level < 0 || level > template.getMaxLevel()) {
            throw new IllegalArgumentException(
                String.format("Invalid skill level: %d, valid range is [0, %d]", level, template.getMaxLevel())
            );
        }

        // 通过反射创建技能实例
        try {
            String skillClassName = template.getSkillClassName();
            Class<?> skillClass = Class.forName(skillClassName);

            // 检查是否是Skill的子类
            if (!Skill.class.isAssignableFrom(skillClass)) {
                throw new IllegalArgumentException(
                    "Skill class must extend Skill: " + skillClassName
                );
            }

            // 获取构造函数（只接受SkillTemplate参数）
            java.lang.reflect.Constructor<?> constructor = skillClass.getConstructor(SkillTemplate.class);
            Skill skill = (Skill) constructor.newInstance(template);

            // 设置技能等级（通过反射调用protected的setLevel方法）
            if (level > 0) {
                skill.setLevel(level);
            }

            return skill;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    // ====================== 3. 通过技能ID创建技能实例 ======================
    /**
     * 通过技能ID创建技能实例（默认等级为0，未学习状态）
     * @param skillId 技能ID（如"slash", "spell"等）
     * @return 技能实例，如果技能不存在则返回null
     */
    public Skill createSkillBySkillId(String skillId) {
        return createSkillBySkillId(skillId, 0);
    }

    /**
     * 通过技能ID创建技能实例并指定等级
     * @param skillId 技能ID（如"slash", "spell"等）
     * @param level 技能等级（0表示未学习，1-maxLevel表示已学习）
     * @return 技能实例，如果技能不存在或等级无效则返回null
     */
    public Skill createSkillBySkillId(String skillId, int level) {
        Integer templateId = skillIdToTemplateIdMap.get(skillId);
        if (templateId == null) {
            return null;
        }
        return createSkillByTemplateId(templateId, level);
    }

    // ====================== 5. 辅助方法 ======================
    /**
     * 获取技能模板
     * @param templateId 模板ID
     * @return 技能模板，如果不存在则返回null
     */
    public SkillTemplate getSkillTemplate(int templateId) {
        return templateMap.get(templateId);
    }

    /**
     * 通过技能ID获取技能模板
     * @param skillId 技能ID
     * @return 技能模板，如果不存在则返回null
     */
    public SkillTemplate getSkillTemplateBySkillId(String skillId) {
        Integer templateId = skillIdToTemplateIdMap.get(skillId);
        return templateId != null ? templateMap.get(templateId) : null;
    }

    /**
     * 检查技能是否存在
     * @param skillId 技能ID
     * @return 如果技能存在返回true，否则返回false
     */
    public boolean hasSkill(String skillId) {
        return skillIdToTemplateIdMap.containsKey(skillId);
    }

    // ====================== 6. 技能树模板加载 ======================
    /**
     * 加载技能树模板
     */
    private void loadSkillTreeTemplates() {
        try {
            SkillTreeConfigWrapper config = AssetConfigLoader.read(context, "configs/skilltree_config.json",
                    SkillTreeConfigWrapper.class, this::validateSkillTrees);
            for (SkillTreeTemplate template : config.skill_tree_templates) {
                skillTreeTemplateMap.put(template.getTemplateId(), template);
                skillTreeIdToTemplateIdMap.put(template.getSkillTreeId(), template.getTemplateId());
            }
        } catch (AssetConfigLoader.ConfigException e) {
            Log.e(TAG, e.getMessage(), e);
        }
    }

    /** 树节点必须对应当前技能模板，前置技能也必须位于同一棵树。 */
    private void validateSkillTrees(SkillTreeConfigWrapper config) {
        if (config.skill_tree_templates == null || config.skill_tree_templates.isEmpty()) {
            throw new IllegalArgumentException("Missing or empty skill_tree_templates");
        }
        Set<String> treeIds = new HashSet<>();
        Set<Integer> templateIds = new HashSet<>();
        for (SkillTreeTemplate template : config.skill_tree_templates) {
            if (template == null || template.getTemplateId() <= 0
                    || template.getSkillTreeId() == null || template.getSkillTreeId().trim().isEmpty()
                    || template.getSkillTreeType() == null || template.getSkillNodes() == null
                    || template.getMaxLayer() <= 0 || template.getUnlockLayerNeededPoints() == null
                    || template.getUnlockLayerNeededPoints().size() != template.getMaxLayer()
                    || template.getUnlockLayerNeededPoints().stream().anyMatch(points -> points == null || points < 0)) {
                throw new IllegalArgumentException("A skill tree has missing or invalid required fields");
            }
            String treeId = template.getSkillTreeId();
            if (!treeIds.add(treeId) || !templateIds.add(template.getTemplateId())) {
                throw new IllegalArgumentException("Duplicate skill tree ID: " + treeId);
            }
            validateUnlockThresholds(template);
            validateSkillNodes(template);
        }
    }

    private static void validateUnlockThresholds(SkillTreeTemplate template) {
        List<Integer> thresholds = template.getUnlockLayerNeededPoints();
        if (thresholds.get(0) != 0) {
            throw new IllegalArgumentException("Starting skill tier must be unlocked: " + template.getSkillTreeId());
        }
        for (int i = 1; i < thresholds.size(); i++) {
            if (thresholds.get(i) < thresholds.get(i - 1)) {
                throw new IllegalArgumentException("Unsorted skill tier thresholds: " + template.getSkillTreeId());
            }
        }
    }

    void validateSkillNodes(SkillTreeTemplate template) {
        String treeId = template.getSkillTreeId();
        Set<String> nodes = new HashSet<>();
        for (SkillTreeTemplate.SkillNode node : template.getSkillNodes()) {
            if (node == null || node.layer < 0 || node.layer >= template.getMaxLayer()
                    || node.prerequisiteSkillIds == null || !nodes.add(node.skillId)) {
                throw new IllegalArgumentException("Invalid or duplicate skill node in tree " + treeId);
            }
            SkillTemplate skill = getSkillTemplateBySkillId(node.skillId);
            if (skill == null || skill.getSkillType() != template.getSkillTreeType()) {
                throw new IllegalArgumentException("Unknown or incompatible skill " + node.skillId
                        + " in tree " + treeId);
            }
        }
        for (SkillTreeTemplate.SkillNode node : template.getSkillNodes()) {
            for (String prerequisite : node.prerequisiteSkillIds) {
                if (!nodes.contains(prerequisite) || node.skillId.equals(prerequisite)) {
                    throw new IllegalArgumentException("Invalid prerequisite " + prerequisite
                            + " for skill " + node.skillId + " in tree " + treeId);
                }
            }
        }
    }

    /**
     * 获取技能树模板
     * @param templateId 模板ID
     * @return 技能树模板，如果不存在则返回null
     */
    public SkillTreeTemplate getSkillTreeTemplate(int templateId) {
        return skillTreeTemplateMap.get(templateId);
    }

    /**
     * 通过技能树ID获取技能树模板
     * @param skillTreeId 技能树ID
     * @return 技能树模板，如果不存在则返回null
     */
    public SkillTreeTemplate getSkillTreeTemplateBySkillTreeId(String skillTreeId) {
        Integer templateId = skillTreeIdToTemplateIdMap.get(skillTreeId);
        return templateId != null ? skillTreeTemplateMap.get(templateId) : null;
    }

    /**
     * 检查技能树是否存在
     * @param skillTreeId 技能树ID
     * @return 如果技能树存在返回true，否则返回false
     */
    public boolean hasSkillTree(String skillTreeId) {
        return skillTreeIdToTemplateIdMap.containsKey(skillTreeId);
    }

    /**
     * 通过技能树模板ID创建技能树实例
     * @param templateId 技能树模板ID
     * @return 技能树实例，如果模板不存在则返回null
     */
    public SkillTree createSkillTreeByTemplateId(int templateId) {
        SkillTreeTemplate template = skillTreeTemplateMap.get(templateId);
        if (template == null) {
            return null;
        }
        return new SkillTree(template, this);
    }

    /**
     * 通过技能树ID创建技能树实例
     * @param skillTreeId 技能树ID
     * @return 技能树实例，如果技能树不存在则返回null
     */
    public SkillTree createSkillTreeBySkillTreeId(String skillTreeId) {
        Integer templateId = skillTreeIdToTemplateIdMap.get(skillTreeId);
        if (templateId == null) {
            return null;
        }
        return createSkillTreeByTemplateId(templateId);
    }

    // ====================== 配置文件包装类 ======================
    private static class SkillTreeConfigWrapper {
        List<SkillTreeTemplate> skill_tree_templates;
    }
}
