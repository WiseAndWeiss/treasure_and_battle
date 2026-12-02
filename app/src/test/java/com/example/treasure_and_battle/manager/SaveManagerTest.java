package com.example.treasure_and_battle.manager;

import android.content.Context;
import android.os.Looper;

import com.example.treasure_and_battle.affix.BaseAffix;
import com.example.treasure_and_battle.affix.EquipAffixFactory;
import com.example.treasure_and_battle.affix.impl.equip.trigger.EquipTriggerBuffAffixPercentHp;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.game.AssetConfigLoader;
import com.example.treasure_and_battle.manager.game.SaveManager;
import com.example.treasure_and_battle.model.affix.EquipAffixTemplate;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.item.equip.EquipCategory;
import com.example.treasure_and_battle.model.item.equip.EquipItem;
import com.example.treasure_and_battle.model.item.equip.EquipSlot;
import com.example.treasure_and_battle.model.item.material.MaterialItem;
import com.example.treasure_and_battle.model.profession.ProfessionType;
import com.example.treasure_and_battle.skill.SkillTree;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class SaveManagerTest {

    private Context context;
    private SaveManager saveManager;

    @Before
    public void setUp() throws Exception {
        cleanSavesDir();
        resetSaveManagerSingleton();
        context = RuntimeEnvironment.application;
        saveManager = SaveManager.getInstance(context);
    }

    @After
    public void tearDown() throws Exception {
        saveManager.stopAutoSaveTimer();
        saveManager.stopPlayTimeTracking();
        saveManager.getSlotMeta(0);
        ShadowLooper.idleMainLooper();
        cleanSavesDir();
        resetSaveManagerSingleton();
    }

    private void cleanSavesDir() {
        if (context == null) return;
        File savesDir = new File(context.getFilesDir(), "saves");
        if (savesDir.exists()) {
            deleteRecursively(savesDir);
        }
    }

    private void deleteRecursively(File dir) {
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) deleteRecursively(f);
                f.delete();
            }
        }
        dir.delete();
    }

    private static void resetSaveManagerSingleton() throws Exception {
        Field f = SaveManager.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, null);
    }

    private Character createTestCharacter(String name, ProfessionType pt, int level) {
        Character ch = new Character(1, name, pt, context);
        if (level > 1) {
            for (int lv = 1; lv < level; lv++) {
                ch.gainExp(ch.getExpToNextLevel());
            }
        }
        return ch;
    }

    @Test
    public void testGetAllSlotMetas_CorrectCount() {
        List<SaveManager.SlotMeta> metas = saveManager.getAllSlotMetas();
        assertEquals(20, metas.size());
    }

    @Test
    public void testGetAllSlotMetas_AllInitiallyEmpty() {
        List<SaveManager.SlotMeta> metas = saveManager.getAllSlotMetas();
        for (SaveManager.SlotMeta meta : metas) {
            assertTrue(meta.isEmpty);
        }
    }

    @Test
    public void testGetAllSlotMetas_FirstIsAuto() {
        List<SaveManager.SlotMeta> metas = saveManager.getAllSlotMetas();
        assertTrue(metas.get(0).isAuto);
        assertEquals("自动存档", metas.get(0).displayName);
    }

    @Test
    public void testGetAllSlotMetas_ManualSlotsNamedCorrectly() {
        List<SaveManager.SlotMeta> metas = saveManager.getAllSlotMetas();
        for (int i = 1; i <= 19; i++) {
            assertFalse(metas.get(i).isAuto);
            assertEquals("存档" + i, metas.get(i).displayName);
        }
    }

    @Test
    public void testGetSlotMeta_Index0_IsAuto() {
        SaveManager.SlotMeta meta = saveManager.getSlotMeta(0);
        assertNotNull(meta);
        assertTrue(meta.isAuto);
    }

    @Test
    public void testGetSlotMeta_Index1_IsManual() {
        SaveManager.SlotMeta meta = saveManager.getSlotMeta(1);
        assertNotNull(meta);
        assertFalse(meta.isAuto);
        assertEquals("存档1", meta.displayName);
    }

    @Test
    public void testGetSlotMeta_Index20_ReturnsNull() {
        assertNull(saveManager.getSlotMeta(20));
    }

    @Test
    public void testGetSlotMeta_NegativeIndex_ReturnsNull() {
        assertNull(saveManager.getSlotMeta(-1));
    }

    @Test
    public void testIsAutoSlot() {
        assertTrue(saveManager.isAutoSlot("auto"));
        assertFalse(saveManager.isAutoSlot("slot_0"));
    }

    @Test
    public void testIsSlotEmpty_EmptySlot() {
        assertTrue(saveManager.isSlotEmpty("auto"));
        assertTrue(saveManager.isSlotEmpty("slot_18"));
    }

    @Test
    public void testSaveAndLoadRoundTrip_BasicCharacter() {
        Character original = createTestCharacter("测试角色", ProfessionType.WARRIOR, 1);
        assertTrue(saveManager.saveGame(original, "auto"));
        Character loaded = saveManager.loadGame("auto");
        assertNotNull(loaded);
        assertEquals("测试角色", loaded.getName());
        assertEquals(ProfessionType.WARRIOR, loaded.getProfessionType());
        assertEquals(1, loaded.getLevel());
    }

    @Test
    public void testSaveAndLoadRoundTrip_LeveledCharacter() {
        Character original = createTestCharacter("练级王", ProfessionType.MAGE, 5);
        while (original.getGold() < 1500) original.addGold(100);
        assertTrue(saveManager.saveGame(original, "slot_0"));
        Character loaded = saveManager.loadGame("slot_0");
        assertNotNull(loaded);
        assertEquals("练级王", loaded.getName());
        assertEquals(5, loaded.getLevel());
    }

    @Test
    public void testSaveAndLoadRoundTrip_WithExpAndGold() {
        Character original = createTestCharacter("财主", ProfessionType.RANGER, 1);
        original.gainExp(50);
        original.addGold(9999);
        assertTrue(saveManager.saveGame(original, "auto"));
        Character loaded = saveManager.loadGame("auto");
        assertNotNull(loaded);
        assertEquals(50, loaded.getCurrentExp());
        assertEquals(9999, loaded.getGold());
    }

    @Test
    public void testSaveAndLoadRoundTrip_WithHpMpDamage() {
        Character original = createTestCharacter("伤兵", ProfessionType.WARRIOR, 1);
        original.setCurrentHp(5);
        original.setCurrentMp(3);
        assertTrue(saveManager.saveGame(original, "auto"));
        Character loaded = saveManager.loadGame("auto");
        assertNotNull(loaded);
        assertEquals(5, loaded.getCurrentHp());
        assertEquals(3, loaded.getCurrentMp());
    }

    @Test
    public void testSaveAndLoadRoundTrip_AllStatsAllocated() {
        Character original = createTestCharacter("天赋怪", ProfessionType.WARRIOR, 3);
        assertTrue(original.allocateTalentPoint("STRENGTH"));
        assertTrue(original.allocateTalentPoint("AGILITY"));
        assertTrue(original.allocateTalentPoint("INTELLIGENCE"));
        assertTrue(original.allocateTalentPoint("SPIRIT"));
        assertTrue(original.allocateTalentPoint("PHYSIQUE"));
        assertTrue(original.allocateTalentPoint("LUCK"));
        assertTrue(saveManager.saveGame(original, "auto"));
        Character loaded = saveManager.loadGame("auto");
        assertNotNull(loaded);
        assertEquals(3, loaded.getAllocatedStrength());
        assertEquals(3, loaded.getAllocatedAgility());
        assertEquals(3, loaded.getAllocatedIntelligence());
        assertEquals(3, loaded.getAllocatedSpirit());
        assertEquals(3, loaded.getAllocatedPhysique());
        assertEquals(3, loaded.getAllocatedLuck());
    }

    @Test
    public void testSaveToSlot_ValidIndex_1() {
        Character ch = createTestCharacter("槽1角色", ProfessionType.WARRIOR, 1);
        assertTrue(saveManager.saveToSlot(ch, 1));
        assertNotNull(saveManager.loadFromSlot(1));
    }

    @Test
    public void testSaveToSlot_ValidIndex_19() {
        Character ch = createTestCharacter("槽19角色", ProfessionType.RANGER, 1);
        assertTrue(saveManager.saveToSlot(ch, 19));
        assertNotNull(saveManager.loadFromSlot(19));
    }

    @Test
    public void testSaveToSlot_InvalidIndex_0() {
        assertFalse(saveManager.saveToSlot(createTestCharacter("x", ProfessionType.WARRIOR, 1), 0));
    }

    @Test
    public void testSaveToSlot_InvalidIndex_Negative() {
        assertFalse(saveManager.saveToSlot(createTestCharacter("x", ProfessionType.WARRIOR, 1), -1));
    }

    @Test
    public void testSaveToSlot_InvalidIndex_TooLarge() {
        assertFalse(saveManager.saveToSlot(createTestCharacter("x", ProfessionType.WARRIOR, 1), 20));
    }

    @Test
    public void testLoadFromSlot_Index0_AutoSlot() {
        assertTrue(saveManager.saveGame(createTestCharacter("自动党", ProfessionType.MAGE, 1), "auto"));
        assertNotNull(saveManager.loadFromSlot(0));
    }

    @Test
    public void testLoadFromSlot_InvalidIndex_ReturnsNull() {
        assertNull(saveManager.loadFromSlot(20));
        assertNull(saveManager.loadFromSlot(-1));
    }

    @Test
    public void testLoadFromSlot_EmptySlot_ReturnsNull() {
        assertNull(saveManager.loadFromSlot(5));
    }

    @Test
    public void testSaveGame_NullCharacter_ReturnsFalse() {
        assertFalse(saveManager.saveGame(null, "auto"));
    }

    @Test
    public void testLoadGame_NonexistentSlot_ReturnsNull() {
        assertNull(saveManager.loadGame("nonexistent"));
    }

    @Test
    public void testOverwriteSlot_LatestWins() {
        Character first = createTestCharacter("初代", ProfessionType.WARRIOR, 1);
        first.addGold(100);
        saveManager.saveGame(first, "slot_0");

        Character second = createTestCharacter("二代", ProfessionType.MAGE, 3);
        second.addGold(9999);
        saveManager.saveGame(second, "slot_0");

        Character loaded = saveManager.loadGame("slot_0");
        assertNotNull(loaded);
        assertEquals("二代", loaded.getName());
        assertEquals(ProfessionType.MAGE, loaded.getProfessionType());
    }

    @Test
    public void testSlotMeta_AfterSave_HasCorrectInfo() {
        Character ch = createTestCharacter("元数据测试", ProfessionType.RANGER, 2);
        saveManager.saveGame(ch, "slot_5");
        SaveManager.SlotMeta meta = saveManager.getSlotMeta(6);
        assertNotNull(meta);
        assertFalse(meta.isEmpty);
        assertEquals("元数据测试", meta.characterName);
        assertEquals(2, meta.level);
    }

    @Test
    public void testSlotMeta_AfterSave_ShowsInList() {
        saveManager.saveGame(createTestCharacter("列表可见", ProfessionType.WARRIOR, 1), "auto");
        assertFalse(saveManager.getAllSlotMetas().get(0).isEmpty);
    }

    @Test
    public void testMultipleSlots_Independent() {
        saveManager.saveGame(createTestCharacter("战士", ProfessionType.WARRIOR, 1), "slot_0");
        saveManager.saveGame(createTestCharacter("法师", ProfessionType.MAGE, 2), "slot_1");
        saveManager.saveGame(createTestCharacter("游侠", ProfessionType.RANGER, 3), "slot_2");
        assertEquals("战士", saveManager.loadGame("slot_0").getName());
        assertEquals("法师", saveManager.loadGame("slot_1").getName());
        assertEquals("游侠", saveManager.loadGame("slot_2").getName());
    }

    @Test
    public void testAutoSlotIndependentFromManual() {
        saveManager.saveGame(createTestCharacter("自动角色", ProfessionType.WARRIOR, 1), "auto");
        saveManager.saveGame(createTestCharacter("手动角色", ProfessionType.MAGE, 2), "slot_0");
        assertEquals("自动角色", saveManager.loadGame("auto").getName());
        assertEquals("手动角色", saveManager.loadGame("slot_0").getName());
    }

    @Test
    public void testIsSlotEmpty_AfterSave_ReturnsFalse() {
        saveManager.saveGame(createTestCharacter("非空", ProfessionType.WARRIOR, 1), "slot_3");
        assertFalse(saveManager.isSlotEmpty("slot_3"));
    }

    @Test
    public void testSaveAndLoad_EmptyBag_125Slots() {
        saveManager.saveGame(createTestCharacter("空包", ProfessionType.WARRIOR, 1), "auto");
        Character loaded = saveManager.loadGame("auto");
        assertNotNull(loaded);
        assertEquals(125, loaded.getBagItems().size());
    }

    @Test
    public void testPlayTime_InitiallyZero() {
        assertEquals(0, saveManager.getPlayTimeSeconds());
    }

    @Test
    public void testSaveAll19ManualSlots() {
        for (int i = 1; i <= 19; i++) {
            saveManager.saveToSlot(createTestCharacter("角色" + i, ProfessionType.WARRIOR, 1), i);
        }
        for (int i = 1; i <= 19; i++) {
            assertNotNull(saveManager.loadFromSlot(i));
        }
    }

    @Test
    public void legacySaveWithMissingAffixRegistrationMigratesWithoutLosingData() throws Exception {
        Path saveFile = slotPath("slot_0", "save.json");
        byte[] legacy;
        try (InputStream fixture = getClass().getResourceAsStream("/saves/version-1.json")) {
            assertNotNull(fixture);
            legacy = fixture.readAllBytes();
        }
        Files.createDirectories(saveFile.getParent());
        Files.write(saveFile, legacy);
        Files.writeString(slotPath("slot_0", "meta.json"), "{corrupt legacy metadata");

        SaveManager.SlotMeta meta = saveManager.getSlotMeta(1);
        assertFalse(meta.isEmpty);
        assertEquals("旧版勇者", meta.characterName);
        assertEquals(37, meta.currentExp);

        Character loaded = saveManager.loadFromSlot(1);
        assertRichLegacyCharacter(loaded);
        assertEquals(10, saveManager.getPlayTimeSeconds());
        assertArrayEquals(legacy, Files.readAllBytes(saveFile));

        assertTrue(saveManager.saveToSlot(loaded, 1));
        JsonObject saved = JsonParser.parseString(Files.readString(saveFile)).getAsJsonObject();
        assertEquals(2, saved.get("version").getAsInt());
        JsonObject character = saved.getAsJsonObject("character");
        assertEquals("material", character.getAsJsonArray("bagItems").get(1)
                .getAsJsonObject().get("_type").getAsString());
        assertEquals("equip_apply_buff_percent_hp", character.getAsJsonObject("equippedItems")
                .getAsJsonObject("CHEST").getAsJsonArray("affixes").get(0)
                .getAsJsonObject().get("_type").getAsString());
        assertArrayEquals(legacy, Files.readAllBytes(slotPath("slot_0", "save.json.bak")));
        assertRichLegacyCharacter(saveManager.loadFromSlot(1));
    }

    private static void assertRichLegacyCharacter(Character character) {
        assertNotNull(character);
        assertEquals("旧版勇者", character.getName());
        assertEquals(42, character.getGold());
        assertEquals(125, character.getBagItems().size());
        assertNull(character.getBagItems().get(0));
        assertEquals(12, character.getBagItems().get(1).getCount());
        assertTrue(character.getBagItems().get(1) instanceof MaterialItem);
        assertNull(character.getBagItems().get(2));
        EquipItem armor = character.getEquippedItem(EquipSlot.CHEST);
        assertNotNull(armor);
        assertEquals("gem_example", armor.getSocketedGems().get(0).getId());
        assertTrue(armor.getAffixes().get(0) instanceof EquipTriggerBuffAffixPercentHp);
        assertEquals("有备而来", armor.getAffixes().get(0).getAffixName());
        assertEquals(1, character.getProfession().getActiveSkillTree().getLearnedSkill("slash").getLevel());
    }

    @Test
    public void migratesLegacyRanksWithoutReplayingOldUnlocks() throws Exception {
        JsonObject legacy = readLegacyCharacterFixture();
        JsonObject data = legacy.getAsJsonObject("character");
        data.addProperty("skillPoints", 2);
        JsonObject active = data.getAsJsonObject("activeSkillTree");
        active.addProperty("usedPoints", 13);
        active.addProperty("unlockedLayer", 3);
        JsonObject ranks = active.getAsJsonObject("learnedSkillLevels");
        ranks.addProperty("slash", 8);
        ranks.addProperty("shield_strike", 2);
        ranks.addProperty("retired_skill", 3);
        Path path = slotPath("slot_0", "save.json");
        Files.createDirectories(path.getParent());
        Files.writeString(path, legacy.toString());

        Character loaded = saveManager.loadFromSlot(1);
        assertNotNull(loaded);
        SkillTree tree = loaded.getProfession().getActiveSkillTree();
        assertEquals(5, tree.getLearnedSkill("slash").getLevel());
        assertEquals(2, tree.getLearnedSkill("shield_strike").getLevel());
        assertFalse(tree.isLearned("retired_skill"));
        assertFalse(loaded.canUpgradeSkill("shield_strike"));
        assertEquals(7, tree.getUsedPoints());
        assertEquals(1, tree.getUnlockedLayer());
        assertEquals(8, loaded.getSkillPoints());
        assertEquals(legacy.toString(), Files.readString(path));

        assertTrue(saveManager.saveToSlot(loaded, 1));
        Character migrated = saveManager.loadFromSlot(1);
        assertEquals(8, migrated.getSkillPoints()); // A second load grants no additional refund.
        assertEquals(7, migrated.getProfession().getActiveSkillTree().getUsedPoints());
        assertEquals(legacy.toString(), Files.readString(slotPath("slot_0", "save.json.bak")));
    }

    @Test
    public void legacyRefundCannotMintPointsFromUnprovenSpend() throws Exception {
        JsonObject legacy = readLegacyCharacterFixture();
        JsonObject data = legacy.getAsJsonObject("character");
        JsonObject active = data.getAsJsonObject("activeSkillTree");
        JsonObject ranks = active.getAsJsonObject("learnedSkillLevels");
        active.addProperty("usedPoints", 6);
        ranks.addProperty("slash", 7);
        ranks.addProperty("retired_skill", 20);
        Path first = slotPath("slot_0", "save.json");
        Files.createDirectories(first.getParent());
        Files.writeString(first, legacy.toString());

        Character partiallyProven = saveManager.loadFromSlot(1);
        assertEquals(1, partiallyProven.getSkillPoints());
        assertEquals(5, partiallyProven.getProfession().getActiveSkillTree().getUsedPoints());

        active.addProperty("usedPoints", 999);
        ranks.addProperty("slash", 1);
        ranks.remove("retired_skill");
        Path second = slotPath("slot_1", "save.json");
        Files.createDirectories(second.getParent());
        Files.writeString(second, legacy.toString());

        Character phantomSpend = saveManager.loadFromSlot(2);
        assertEquals(0, phantomSpend.getSkillPoints());
        assertEquals(1, phantomSpend.getProfession().getActiveSkillTree().getUsedPoints());
        assertEquals(0, phantomSpend.getProfession().getActiveSkillTree().getUnlockedLayer());
    }

    @Test
    public void validJsonWithUnrestorableCharacterUsesThePlayableBackup() throws Exception {
        Character first = createTestCharacter("有效备份", ProfessionType.WARRIOR, 2);
        assertTrue(saveManager.saveToSlot(first, 1));
        Character second = createTestCharacter("失效主档", ProfessionType.WARRIOR, 2);
        assertTrue(saveManager.saveToSlot(second, 1));

        Path primary = slotPath("slot_0", "save.json");
        Path backup = slotPath("slot_0", "save.json.bak");
        byte[] backupBefore = Files.readAllBytes(backup);
        JsonObject invalid = JsonParser.parseString(Files.readString(primary)).getAsJsonObject();
        invalid.getAsJsonObject("character").getAsJsonObject("activeSkillTree")
                .getAsJsonObject("learnedSkillLevels").add("slash", JsonNull.INSTANCE);
        Files.writeString(primary, invalid.toString());

        assertEquals("有效备份", saveManager.getSlotMeta(1).characterName);
        assertEquals("有效备份", saveManager.loadFromSlot(1).getName());
        assertEquals(invalid.toString(), Files.readString(primary));
        assertArrayEquals(backupBefore, Files.readAllBytes(backup));

        // Recovery followed by a save must not rotate the unusable primary over the working backup.
        assertTrue(saveManager.saveToSlot(second, 1));
        assertEquals("失效主档", saveManager.loadFromSlot(1).getName());
        assertArrayEquals(backupBefore, Files.readAllBytes(backup));
    }

    @Test
    public void preservesFutureVersionBackupDuringOrdinaryRotation() throws Exception {
        Character first = createTestCharacter("当前主档", ProfessionType.WARRIOR, 2);
        assertTrue(saveManager.saveToSlot(first, 1));
        Path primary = slotPath("slot_0", "save.json");
        Path backup = slotPath("slot_0", "save.json.bak");
        byte[] primaryBefore = Files.readAllBytes(primary);
        JsonObject future = JsonParser.parseString(Files.readString(primary)).getAsJsonObject();
        future.addProperty("version", 99);
        Files.writeString(backup, future.toString());

        assertEquals("当前主档", saveManager.loadFromSlot(1).getName());
        assertFalse(saveManager.saveToSlot(createTestCharacter("后续版本", ProfessionType.MAGE, 1), 1));
        assertArrayEquals(primaryBefore, Files.readAllBytes(primary));
        assertEquals(future.toString(), Files.readString(backup));
    }

    private JsonObject readLegacyCharacterFixture() throws Exception {
        try (InputStream fixture = getClass().getResourceAsStream("/saves/version-1.json")) {
            assertNotNull(fixture);
            return JsonParser.parseString(new String(fixture.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    @Test
    public void roundTripsEveryConfiguredEquipmentAffixType() throws Exception {
        AffixConfig config = AssetConfigLoader.read(context, "configs/equip_affix_config.json",
                AffixConfig.class, value -> assertFalse(value.affix_templates.isEmpty()));
        List<BaseAffix> expected = new ArrayList<>();
        for (EquipAffixTemplate template : config.affix_templates) {
            EquipCategory[] categories = Arrays.stream(template.getAllowCategories())
                    .map(EquipCategory::valueOf).toArray(EquipCategory[]::new);
            EquipAffixTemplate.RarityParam param = template.getRarityParams().get(0);
            BaseAffix affix = EquipAffixFactory.create(template, Rarity.fromId(param.getRarityId()),
                    template.getTriggerType(), categories, param.getMinValue(), param);
            assertNotNull(template.getAffixClass(), affix);
            expected.add(affix);
        }

        Character character = createTestCharacter("配置词缀", ProfessionType.WARRIOR, 1);
        EquipItem equipment = new EquipItem("round_trip", "词缀测试装备", Rarity.COMMON, 5, 1, EquipSlot.CHEST);
        equipment.setAffixes(expected);
        character.getBagItems().set(0, equipment);
        assertTrue(saveManager.saveGame(character, "auto"));

        Character restored = saveManager.loadFromSlot(0);
        assertNotNull(restored);
        List<BaseAffix> actual = ((EquipItem) restored.getBagItems().get(0)).getAffixes();
        assertEquals(expected.size(), actual.size());
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i).getAffixId(), actual.get(i).getAffixId());
            assertEquals(expected.get(i).getClass(), actual.get(i).getClass());
        }
    }

    @Test
    public void restoresPreviousSnapshotWhenLatestIsCorrupt() throws Exception {
        Character first = createTestCharacter("可恢复", ProfessionType.WARRIOR, 2);
        Character second = createTestCharacter("后续版本", ProfessionType.MAGE, 1);
        assertTrue(saveManager.saveGame(first, "auto"));
        assertTrue(saveManager.saveGame(second, "auto"));
        Files.writeString(slotPath("auto", "save.json"), "{partial");
        Files.writeString(slotPath("auto", "save-abandoned.tmp"), "{uncommitted");

        assertEquals("可恢复", saveManager.getSlotMeta(0).characterName);
        assertEquals("可恢复", saveManager.loadFromSlot(0).getName());
        assertTrue(saveManager.saveGame(second, "auto"));
        assertEquals("后续版本", saveManager.loadFromSlot(0).getName());

        Files.delete(slotPath("auto", "save.json"));
        assertEquals("可恢复", saveManager.loadFromSlot(0).getName());
    }

    @Test
    public void failedBackupRotationPreservesCurrentSnapshot() throws Exception {
        assertTrue(saveManager.saveGame(createTestCharacter("应保留", ProfessionType.WARRIOR, 1), "auto"));
        Path originalFile = slotPath("auto", "save.json");
        byte[] original = Files.readAllBytes(originalFile);
        Path backup = Files.createDirectory(slotPath("auto", "save.json.bak"));
        Files.writeString(backup.resolve("occupied"), "block atomic replacement");

        assertFalse(saveManager.saveGame(createTestCharacter("写入失败", ProfessionType.MAGE, 1), "auto"));
        assertArrayEquals(original, Files.readAllBytes(originalFile));
        assertEquals("应保留", saveManager.loadFromSlot(0).getName());
        try (java.util.stream.Stream<Path> files = Files.list(originalFile.getParent())) {
            assertFalse(files.anyMatch(file -> file.getFileName().toString().endsWith(".tmp")));
        }
    }

    @Test
    public void failedEncodingLeavesPreviousSaveUntouched() throws Exception {
        assertTrue(saveManager.saveGame(createTestCharacter("应保留", ProfessionType.WARRIOR, 1), "auto"));
        Path originalFile = slotPath("auto", "save.json");
        byte[] original = Files.readAllBytes(originalFile);
        Character unsupported = createTestCharacter("未注册的物品", ProfessionType.MAGE, 1);
        unsupported.getBagItems().set(0, new UnsupportedMaterial());

        assertFalse(saveManager.saveGame(unsupported, "auto"));
        assertArrayEquals(original, Files.readAllBytes(originalFile));
        assertEquals("应保留", saveManager.loadFromSlot(0).getName());
    }

    @Test
    public void preservesCorruptDataWhenThereIsNoRecoverySnapshot() throws Exception {
        Path latest = slotPath("auto", "save.json");
        Files.createDirectories(latest.getParent());
        Files.writeString(latest, "{partial");

        assertNull(saveManager.loadFromSlot(0));
        assertTrue(saveManager.getSlotMeta(0).isUnreadable);
        assertFalse(saveManager.saveGame(createTestCharacter("应拒绝", ProfessionType.WARRIOR, 1), "auto"));
        assertEquals("{partial", Files.readString(latest));
    }

    @Test
    public void preservesAnUnsupportedVersionEvenIfAnOlderBackupExists() throws Exception {
        Character character = createTestCharacter("已有备份", ProfessionType.WARRIOR, 1);
        assertTrue(saveManager.saveGame(character, "auto"));
        assertTrue(saveManager.saveGame(character, "auto"));
        Path latest = slotPath("auto", "save.json");
        JsonObject future = JsonParser.parseString(Files.readString(latest)).getAsJsonObject();
        future.addProperty("version", 99);
        byte[] futureBytes = future.toString().getBytes(StandardCharsets.UTF_8);
        Files.write(latest, futureBytes);

        assertNull(saveManager.loadFromSlot(0));
        assertTrue(saveManager.getSlotMeta(0).isUnreadable);
        assertFalse(saveManager.isSlotEmpty("auto"));
        assertFalse(saveManager.saveGame(character, "auto"));
        assertArrayEquals(futureBytes, Files.readAllBytes(latest));
    }

    @Test
    public void invalidSlotIdsCannotWriteOutsideSaveRoot() {
        Character character = createTestCharacter("保留", ProfessionType.WARRIOR, 1);
        assertFalse(saveManager.saveGame(character, "../invalid"));
        assertFalse(saveManager.saveGame(character, "slot_19"));
        assertNull(saveManager.loadGame(null));
    }

    @Test
    public void restoresZeroPlayTimeAfterLoadingAnotherSlot() throws Exception {
        Character character = createTestCharacter("计时", ProfessionType.WARRIOR, 1);
        assertTrue(saveManager.saveToSlot(character, 1));
        assertTrue(saveManager.saveToSlot(character, 2));
        Path saveFile = slotPath("slot_0", "save.json");
        JsonObject save = JsonParser.parseString(Files.readString(saveFile)).getAsJsonObject();
        save.addProperty("playTimeSeconds", 17);
        Files.writeString(saveFile, save.toString());

        assertNotNull(saveManager.loadFromSlot(1));
        assertEquals(17, saveManager.getPlayTimeSeconds());
        assertNotNull(saveManager.loadFromSlot(2));
        assertEquals(0, saveManager.getPlayTimeSeconds());
    }

    @Test
    public void asynchronousSaveCapturesNowAndCommitsBeforeLaterSynchronousSave() throws Exception {
        Character player = createTestCharacter("异步快照", ProfessionType.WARRIOR, 1);
        player.addGold(10);
        MaterialItem material = new MaterialItem("metal", "metal", Rarity.COMMON, 5, 10, "test");
        player.getBagItems().set(0, material);

        CountDownLatch workerEntered = new CountDownLatch(1);
        CountDownLatch allowWrites = new CountDownLatch(1);
        Field executorField = SaveManager.class.getDeclaredField("saveIo");
        executorField.setAccessible(true);
        ExecutorService executor = (ExecutorService) executorField.get(saveManager);
        executor.execute(() -> {
            workerEntered.countDown();
            try {
                allowWrites.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        AtomicReference<Boolean> status = new AtomicReference<>();
        AtomicReference<Looper> callbackLooper = new AtomicReference<>();
        try {
            assertTrue(workerEntered.await(5, TimeUnit.SECONDS));
            saveManager.saveGameAsync(player, "auto", ok -> {
                status.set(ok);
                callbackLooper.set(Looper.myLooper());
            });
            assertFalse(Files.exists(slotPath("auto", "save.json")));
            assertNull(status.get());

            player.addGold(20);
            material.setCount(7);
        } finally {
            allowWrites.countDown();
        }

        assertTrue(saveManager.saveGame(player, "auto"));
        Character latest = saveManager.loadFromSlot(0);
        assertEquals(30, latest.getGold());
        assertEquals(7, latest.getBagItems().get(0).getCount());

        ShadowLooper.idleMainLooper();
        assertEquals(Boolean.TRUE, status.get());
        assertSame(Looper.getMainLooper(), callbackLooper.get());

        Files.delete(slotPath("auto", "save.json"));
        Character previous = saveManager.loadFromSlot(0);
        assertEquals(10, previous.getGold());
        assertEquals(1, previous.getBagItems().get(0).getCount());
    }

    @Test
    public void reportsQueuedWriteFailureOnMainThreadAfterLeavingPreviousFileIntact() throws Exception {
        Path latest = slotPath("slot_0", "save.json");
        Files.createDirectories(latest.getParent());
        Files.writeString(latest, "{partial");
        Character player = createTestCharacter("无法写入", ProfessionType.WARRIOR, 1);
        AtomicReference<Boolean> status = new AtomicReference<>();

        saveManager.saveGameAsync(player, "slot_0", status::set);
        assertTrue(saveManager.getSlotMeta(1).isUnreadable);
        ShadowLooper.idleMainLooper();

        assertEquals(Boolean.FALSE, status.get());
        assertEquals("{partial", Files.readString(latest));
    }

    @Test
    public void timerUsesTheSameSaveQueue() {
        Character player = createTestCharacter("自动存档", ProfessionType.WARRIOR, 1);
        player.addGold(17);
        saveManager.startAutoSaveTimer(player, 1000);

        ShadowLooper.idleMainLooper(1000);
        saveManager.stopAutoSaveTimer();

        assertEquals(17, saveManager.loadFromSlot(0).getGold());
    }

    private static class AffixConfig {
        List<EquipAffixTemplate> affix_templates;
    }

    private static class UnsupportedMaterial extends MaterialItem {
        UnsupportedMaterial() {
            super("unknown", "unknown", Rarity.COMMON, 5, 10, "test");
        }
    }

    private Path slotPath(String slot, String filename) {
        return context.getFilesDir().toPath().resolve("saves").resolve(slot).resolve(filename);
    }
}
