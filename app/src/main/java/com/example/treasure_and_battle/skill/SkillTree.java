package com.example.treasure_and_battle.skill;

import android.util.Log;

import com.example.treasure_and_battle.manager.skill.SkillManager;
import com.example.treasure_and_battle.model.skill.SkillTemplate;
import com.example.treasure_and_battle.model.skill.SkillTreeTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** A profession's learned ranks and the thresholds for their zero-based tiers. */
public class SkillTree {
    private final SkillTreeTemplate template;
    private final SkillManager skillManager;
    private final List<Skill> learnedSkills = new ArrayList<>();

    public SkillTree(SkillTreeTemplate template, SkillManager skillManager) {
        this.template = template;
        this.skillManager = skillManager;
    }

    public List<String> getAllSkillIds() { return template.getAllSkillIds(); }
    public boolean hasSkill(String skillId) { return template.hasSkill(skillId); }
    public List<Skill> getAllLearnedSkills() { return Collections.unmodifiableList(learnedSkills); }

    public Skill getLearnedSkill(String skillId) {
        return learnedSkills.stream().filter(skill -> skill.getSkillId().equals(skillId)).findFirst().orElse(null);
    }

    public boolean isLearned(String skillId) {
        return getLearnedSkill(skillId) != null;
    }

    public boolean isUnlocked(int layerIndex) {
        return layerIndex >= 0 && layerIndex < template.getMaxLayer()
                && getUsedPoints() >= template.getLayerUnlockNeededPoints(layerIndex);
    }

    private boolean meetsRequirements(String skillId) {
        SkillTreeTemplate.SkillNode node = template.getSkillNode(skillId);
        return node != null && isUnlocked(node.layer)
                && node.prerequisiteSkillIds.stream().allMatch(this::isLearned);
    }

    public boolean isLearnable(String skillId) {
        return !isLearned(skillId) && meetsRequirements(skillId);
    }

    /** Ranks restored from an older tree remain usable. Further upgrades follow current gates. */
    public boolean canLevelUp(String skillId) {
        if (!meetsRequirements(skillId)) return false;
        Skill skill = getLearnedSkill(skillId);
        return skill == null || skill.getLevel() < skill.getMaxLevel();
    }

    public boolean levelUpSkill(String skillId) {
        if (!canLevelUp(skillId)) return false;
        Skill current = getLearnedSkill(skillId);
        if (current == null) {
            Skill learned = skillManager.createSkillBySkillId(skillId, 1);
            if (learned == null) return false;
            learnedSkills.add(learned);
            return true;
        }

        try {
            current.levelUp();
            return true;
        } catch (RuntimeException invalidRank) {
            Log.w("SkillTree", "Cannot upgrade skill " + skillId, invalidRank);
            return false;
        }
    }

    public int resetAllSkills() {
        int refund = getUsedPoints();
        learnedSkills.clear();
        return refund;
    }

    public int getUsedPoints() {
        return learnedSkills.stream().mapToInt(Skill::getLevel).sum();
    }

    public int getUnlockedLayer() {
        int unlocked = -1;
        while (isUnlocked(unlocked + 1)) unlocked++;
        return unlocked;
    }

    /**
     * Retains known ranks regardless of earlier tier gates. Drops ranks for skills no longer
     * in this tree and caps ranks whose maximum was reduced. Refunds only recorded ranks
     * that fit within the saved spend after retained ranks are accounted for.
     */
    public int restoreRanks(Map<String, Integer> savedRanks, int savedUsedPoints) {
        if (savedRanks == null) return 0;
        List<Skill> restored = new ArrayList<>();
        long removedRanks = 0;
        int retainedRanks = 0;
        for (Map.Entry<String, Integer> entry : savedRanks.entrySet()) {
            String id = entry.getKey();
            Integer savedRank = entry.getValue();
            if (id == null || id.trim().isEmpty() || savedRank == null || savedRank < 0) {
                throw new IllegalArgumentException("Invalid saved skill rank: " + id);
            }
            if (savedRank == 0) continue;

            SkillTemplate definition = skillManager.getSkillTemplateBySkillId(id);
            if (!hasSkill(id) || definition == null) {
                removedRanks += savedRank;
                continue;
            }

            int rank = Math.min(savedRank, definition.getMaxLevel());
            Skill skill = skillManager.createSkillBySkillId(id, rank);
            if (skill == null) throw new IllegalArgumentException("Cannot restore skill: " + id);
            restored.add(skill);
            retainedRanks = Math.addExact(retainedRanks, rank);
            removedRanks += savedRank - rank;
        }
        learnedSkills.clear();
        learnedSkills.addAll(restored);
        long remainingSpend = Math.max(0L, (long) savedUsedPoints - retainedRanks);
        return (int) Math.min(removedRanks, remainingSpend);
    }
}
