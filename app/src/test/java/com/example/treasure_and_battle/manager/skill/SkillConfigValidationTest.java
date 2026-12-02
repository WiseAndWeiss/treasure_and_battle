package com.example.treasure_and_battle.manager.skill;

import android.content.Context;

import com.example.treasure_and_battle.manager.character.ProfessionManager;
import com.example.treasure_and_battle.model.profession.Profession;
import com.example.treasure_and_battle.model.profession.ProfessionType;
import com.example.treasure_and_battle.model.skill.SkillTemplate;
import com.example.treasure_and_battle.model.skill.SkillTreeTemplate;
import com.example.treasure_and_battle.model.skill.SkillType;
import com.google.gson.Gson;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class SkillConfigValidationTest {
    @Test
    public void loadsShippedPlayerAndMonsterSkillsAndProfessionTrees() {
        Context context = RuntimeEnvironment.getApplication();
        SkillManager skills = SkillManager.getInstance(context);
        assertNotNull(skills.createSkillBySkillId("slash", 1));
        assertEquals(49, SkillDataLoader.loadTemplates(context, "configs/skill_config.json").size());
        assertEquals(22, SkillDataLoader.loadTemplates(context, "configs/monster_skill_config.json").size());
        ProfessionManager professions = ProfessionManager.getInstance(context);
        for (ProfessionType type : List.of(ProfessionType.WARRIOR, ProfessionType.MAGE, ProfessionType.RANGER)) {
            Profession profession = professions.createProfession(type);
            assertNotNull(profession);
            assertNotNull(profession.getActiveSkillTree());
            assertNotNull(profession.getPassiveSkillTree());
            assertNotNull(profession.getEventSkillTree());
        }
    }

    @Test
    public void rejectsMissingFieldsDuplicateIdsAndMissingImplementation() {
        SkillTemplate slash = SkillManager.getInstance(RuntimeEnvironment.getApplication())
                .getSkillTemplateBySkillId("slash");
        SkillTemplate unknown = new Gson().fromJson(
                "{\"templateId\":123,\"skillId\":\"test_missing\",\"maxLevel\":1,"
                        + "\"skillType\":\"ACTIVE\",\"skillClassName\":\"example.MissingSkill\"}",
                SkillTemplate.class);

        assertThrows(IllegalArgumentException.class, () -> SkillDataLoader.validateTemplates(null));
        assertThrows(IllegalArgumentException.class,
                () -> SkillDataLoader.validateTemplates(List.of(new SkillTemplate())));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> SkillDataLoader.validateTemplates(List.of(slash, slash)))
                .getMessage().contains("Duplicate skill ID"));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> SkillDataLoader.validateTemplates(List.of(unknown)))
                .getMessage().contains("Invalid implementation for skill test_missing"));
    }

    @Test
    public void failedReloadLeavesExistingIndexesIntact() {
        Context context = RuntimeEnvironment.getApplication();
        SkillTemplate slash = SkillManager.getInstance(context).getSkillTemplateBySkillId("slash");
        Map<Integer, SkillTemplate> templates = new HashMap<>(Map.of(slash.getTemplateId(), slash));
        Map<String, Integer> ids = new HashMap<>(Map.of(slash.getSkillId(), slash.getTemplateId()));

        SkillDataLoader.loadInto(context, "configs/does-not-exist.json", templates, ids);

        assertEquals(1, templates.size());
        assertEquals(1, ids.size());
        assertSame(slash, templates.get(slash.getTemplateId()));
        assertEquals(Integer.valueOf(slash.getTemplateId()), ids.get("slash"));
    }

    @Test
    public void rejectsMissingSkillAndPrerequisiteReferences() {
        SkillManager skills = SkillManager.getInstance(RuntimeEnvironment.getApplication());
        List<SkillTreeTemplate.SkillNode> nodes = new ArrayList<>();
        SkillTreeTemplate tree = new SkillTreeTemplate(1, "example", SkillType.ACTIVE,
                nodes, List.of(0), 1);
        SkillTreeTemplate.SkillNode node = tree.new SkillNode();
        node.skillId = "missing_skill";
        node.layer = 0;
        node.prerequisiteSkillIds = Collections.emptyList();
        nodes.add(node);

        assertTrue(assertThrows(IllegalArgumentException.class, () -> skills.validateSkillNodes(tree))
                .getMessage().contains("Unknown or incompatible skill missing_skill"));
        node.skillId = "slash";
        node.prerequisiteSkillIds = List.of("missing_prerequisite");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> skills.validateSkillNodes(tree))
                .getMessage().contains("Invalid prerequisite missing_prerequisite"));
    }
}
