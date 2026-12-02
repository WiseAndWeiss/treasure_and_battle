package com.example.treasure_and_battle.manager.character;

import android.content.Context;
import android.util.Log;

import com.example.treasure_and_battle.manager.game.AssetConfigLoader;
import com.example.treasure_and_battle.manager.skill.SkillManager;
import com.example.treasure_and_battle.model.profession.Profession;
import com.example.treasure_and_battle.model.profession.ProfessionTemplate;
import com.example.treasure_and_battle.model.profession.ProfessionType;
import com.example.treasure_and_battle.model.skill.SkillTreeTemplate;
import com.example.treasure_and_battle.model.skill.SkillType;
import com.example.treasure_and_battle.skill.SkillTree;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;

/**
 * 职业管理器
 * 单例模式，负责职业模板的加载和Profession实例的创建
 */
public class ProfessionManager {
    private static final String TAG = "ProfessionManager";
    private static ProfessionManager instance;

    private Context context;
    private SkillManager skillManager;

    // 职业模板库
    private Map<Integer, ProfessionTemplate> professionTemplateMap = new HashMap<>();
    // 职业类型到模板ID的映射
    private Map<ProfessionType, Integer> professionTypeToTemplateIdMap = new HashMap<>();

    private ProfessionManager(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context cannot be null");
        }
        this.context = context;
        this.skillManager = SkillManager.getInstance(context);
        loadProfessionTemplates();
    }

    /**
     * 获取ProfessionManager单例实例
     * @param context Android上下文
     * @return ProfessionManager实例
     */
    public static synchronized ProfessionManager getInstance(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context cannot be null");
        }
        if (instance == null) {
            instance = new ProfessionManager(context);
        }
        return instance;
    }

    /**
     * 从配置文件加载职业模板
     */
    private void loadProfessionTemplates() {
        try {
            ProfessionConfigWrapper config = AssetConfigLoader.read(context, "configs/profession_config.json",
                    ProfessionConfigWrapper.class, this::validateProfessionTemplates);
            for (ProfessionTemplate template : config.profession_templates) {
                professionTemplateMap.put(template.getTemplateId(), template);
                professionTypeToTemplateIdMap.put(template.getProfessionType(), template.getTemplateId());
            }
        } catch (AssetConfigLoader.ConfigException e) {
            Log.e(TAG, e.getMessage(), e);
        }
    }

    /** 先解析旧版省略的模板 ID，再校验职业及其三类技能树的引用。 */
    private void validateProfessionTemplates(ProfessionConfigWrapper config) {
        if (config.profession_templates == null || config.profession_templates.isEmpty()) {
            throw new IllegalArgumentException("Missing or empty profession_templates");
        }
        int nextId = 1001;
        Set<Integer> templateIds = new HashSet<>();
        Set<ProfessionType> professions = new HashSet<>();
        for (ProfessionTemplate template : config.profession_templates) {
            if (template == null || template.getTemplateId() < 0 || template.getProfessionType() == null
                    || template.getProfessionName() == null || template.getProfessionName().trim().isEmpty()) {
                throw new IllegalArgumentException("A profession template is missing a required field");
            }
            if (template.getTemplateId() == 0) {
                template.setTemplateId(nextId++);
            }
            if (!templateIds.add(template.getTemplateId()) || !professions.add(template.getProfessionType())) {
                throw new IllegalArgumentException("Duplicate profession: " + template.getProfessionType());
            }
            validateSkillTree(template, template.getActiveSkillTreeTemplates(), SkillType.ACTIVE);
            validateSkillTree(template, template.getPassiveSkillTreeTemplates(), SkillType.PASSIVE);
            validateSkillTree(template, template.getEventSkillTreeTemplates(), SkillType.EVENT);
        }
    }

    private void validateSkillTree(ProfessionTemplate profession, String treeId, SkillType type) {
        SkillTreeTemplate tree = skillManager.getSkillTreeTemplateBySkillTreeId(treeId);
        if (tree == null || tree.getSkillTreeType() != type) {
            throw new IllegalArgumentException("Invalid " + type + " skill tree " + treeId
                    + " for profession " + profession.getProfessionType());
        }
    }

    /**
     * 通过职业类型获取职业模板
     * @param professionType 职业类型
     * @return 职业模板，如果不存在则返回null
     */
    public ProfessionTemplate getProfessionTemplate(ProfessionType professionType) {
        Integer templateId = professionTypeToTemplateIdMap.get(professionType);
        return templateId != null ? professionTemplateMap.get(templateId) : null;
    }

    /**
     * 通过模板ID获取职业模板
     * @param templateId 模板ID
     * @return 职业模板，如果不存在则返回null
     */
    public ProfessionTemplate getProfessionTemplateByTemplateId(int templateId) {
        return professionTemplateMap.get(templateId);
    }

    /**
     * 检查职业是否存在
     * @param professionType 职业类型
     * @return 如果职业存在返回true，否则返回false
     */
    public boolean hasProfession(ProfessionType professionType) {
        return professionTypeToTemplateIdMap.containsKey(professionType);
    }

    /**
     * 通过职业类型创建Profession实例
     * @param professionType 职业类型
     * @return Profession实例，如果职业不存在则返回null
     */
    public Profession createProfession(ProfessionType professionType) {
        ProfessionTemplate template = getProfessionTemplate(professionType);
        if (template == null) {
            Log.e(TAG, "Profession template not found for type: " + professionType);
            return null;
        }

        return createProfessionFromTemplate(template);
    }

    /**
     * 通过模板ID创建Profession实例
     * @param templateId 模板ID
     * @return Profession实例，如果模板不存在则返回null
     */
    public Profession createProfessionByTemplateId(int templateId) {
        ProfessionTemplate template = professionTemplateMap.get(templateId);
        if (template == null) {
            Log.e(TAG, "Profession template not found for templateId: " + templateId);
            return null;
        }

        return createProfessionFromTemplate(template);
    }

    /**
     * 从模板创建Profession实例
     * @param template 职业模板
     * @return Profession实例
     */
    private Profession createProfessionFromTemplate(ProfessionTemplate template) {
        // 获取三个技能树
        SkillTree activeSkillTree = skillManager.createSkillTreeBySkillTreeId(
            template.getActiveSkillTreeTemplates());
        SkillTree passiveSkillTree = skillManager.createSkillTreeBySkillTreeId(
            template.getPassiveSkillTreeTemplates());
        SkillTree eventSkillTree = skillManager.createSkillTreeBySkillTreeId(
            template.getEventSkillTreeTemplates());

        if (activeSkillTree == null) {
            Log.e(TAG, "Failed to create active skill tree: " + template.getActiveSkillTreeTemplates());
            return null;
        }

        if (passiveSkillTree == null) {
            Log.e(TAG, "Failed to create passive skill tree: " + template.getPassiveSkillTreeTemplates());
            return null;
        }

        if (eventSkillTree == null) {
            Log.e(TAG, "Failed to create event skill tree: " + template.getEventSkillTreeTemplates());
            return null;
        }

        return new Profession(
            template.getProfessionName(),
            template.getProfessionType(),
            activeSkillTree,
            passiveSkillTree,
            eventSkillTree
        );
    }

    /**
     * 获取所有可用的职业类型
     * @return 所有职业类型列表
     */
    public List<ProfessionType> getAllProfessionTypes() {
        return new ArrayList<>(professionTypeToTemplateIdMap.keySet());
    }

    /**
     * 获取所有职业模板
     * @return 所有职业模板列表
     */
    public List<ProfessionTemplate> getAllProfessionTemplates() {
        return new ArrayList<>(professionTemplateMap.values());
    }

    // ====================== 配置文件包装类 ======================
    private static class ProfessionConfigWrapper {
        List<ProfessionTemplate> profession_templates;
    }
}
