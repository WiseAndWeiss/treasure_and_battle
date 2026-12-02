package com.example.treasure_and_battle.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;

import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.battle.MonsterManager;
import com.example.treasure_and_battle.model.common.Rarity;

import java.util.List;

/** Debug-only entry points. Demo battles and shops share an in-memory character separate from saves. */
final class DeveloperOptions {
    private static final String DEMO = "developer_demo";
    private final SettingsFragment fragment;

    private DeveloperOptions(SettingsFragment fragment) {
        this.fragment = fragment;
    }

    static boolean hasTools() { return true; }

    static boolean mapToolsEnabled(SharedPreferences preferences) {
        return preferences.getBoolean("debugMode", false);
    }

    @Nullable
    static Character characterForDemo(Context context, @Nullable Bundle arguments) {
        return arguments != null && arguments.getBoolean(DEMO) ? DebugCharacterGrants.character(context) : null;
    }

    static void bind(SettingsFragment fragment, View view, SharedPreferences preferences) {
        DeveloperOptions options = new DeveloperOptions(fragment);
        SwitchCompat toggle = view.findViewById(R.id.switch_debug);
        toggle.setChecked(mapToolsEnabled(preferences));
        toggle.setOnCheckedChangeListener((button, checked) ->
                preferences.edit().putBoolean("debugMode", checked).apply());

        view.findViewById(R.id.btn_open_trade).setOnClickListener(v -> options.openDemoTrade());
        view.findViewById(R.id.btn_open_battle).setOnClickListener(v -> options.showDebugBattleDialog());
        view.findViewById(R.id.btn_debug_gain_exp).setOnClickListener(v ->
                DebugCharacterGrants.grantExp(fragment.requireContext(), 500_000));
        view.findViewById(R.id.btn_debug_gain_talent).setOnClickListener(v ->
                DebugCharacterGrants.grantTalentPoints(fragment.requireContext(), 20));
        view.findViewById(R.id.btn_debug_gain_skill).setOnClickListener(v ->
                DebugCharacterGrants.grantSkillPoints(fragment.requireContext(), 20));
        view.findViewById(R.id.btn_dev_seed_items).setOnClickListener(v -> {
            DebugCharacterGrants.seedDemoItems(fragment.requireContext());
            FloatMsgOverlay.showFloatMsg(fragment.requireContext(), "已填充测试角色背包");
        });
        view.findViewById(R.id.btn_debug_setup_test_character).setOnClickListener(v ->
                DebugCharacterGrants.setupTestCharacter(fragment.requireContext()));
    }

    private void openDemoTrade() {
        Bundle args = new Bundle();
        args.putBoolean(DEMO, true);
        TradeFragment trade = new TradeFragment();
        trade.setArguments(args);
        fragment.getParentFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .add(R.id.fragment_container, trade, TradeFragment.TAG)
                .hide(fragment)
                .addToBackStack("trade")
                .commit();
    }

    private void showDebugBattleDialog() {
        MonsterManager mm = MonsterManager.getInstance(fragment.requireContext());
        List<String> races = mm.getAvailableRacesForBattle();
        String[] raceNames = races.toArray(new String[0]);
        new AlertDialog.Builder(fragment.requireContext())
                .setTitle("选择怪物种族")
                .setItems(raceNames, (d, which) -> showRarityDialog(raceNames[which]))
                .setNegativeButton("取消", null)
                .show();
    }

    private void showRarityDialog(String raceId) {
        MonsterManager mm = MonsterManager.getInstance(fragment.requireContext());
        int maxR = mm.getMaxRarityForRace(raceId);
        String[] rarityNames = new String[maxR + 1];
        for (int i = 0; i <= maxR; i++) {
            Rarity r = Rarity.fromId(i);
            rarityNames[i] = r != null ? r.getDisplayName() : "Lv." + i;
        }
        new AlertDialog.Builder(fragment.requireContext())
                .setTitle("选择最高稀有度（" + raceId + "）")
                .setItems(rarityNames, (d, which) -> showCountDialog(raceId, which))
                .setNegativeButton("返回", null)
                .show();
    }

    private void showCountDialog(String raceId, int maxRarity) {
        String[] countNames = {"1 只", "2 只", "3 只", "4 只", "5 只"};
        new AlertDialog.Builder(fragment.requireContext())
                .setTitle("选择怪物数量")
                .setItems(countNames, (d, which) -> openBattleWithDebug(raceId, maxRarity, which + 1))
                .setNegativeButton("返回", null)
                .show();
    }

    private void openBattleWithDebug(String raceId, int maxRarity, int count) {
        Intent intent = new Intent(fragment.requireContext(), BattleActivity.class);
        intent.putExtra(DEMO, true);
        intent.putExtra("debugRaceId", raceId);
        intent.putExtra("debugMaxRarity", maxRarity);
        intent.putExtra("debugCount", count);
        fragment.startActivity(intent);
    }
}
