package com.example.treasure_and_battle.ui;

import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.TreasureApp;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.game.GameManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {
    private static final String ACTIVE_TAB = "active_tab";

    private MapFragment mapFragment;
    private BagFragment bagFragment;
    private SkillFragment skillFragment;
    private SettingsFragment settingsFragment;
    private Fragment activeFragment;
    private boolean hasShownKeyWarning = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Restored fragments may request the player during super.onCreate.
        PlayerCharacterHolder.restoreAutoSaveIfAbsent(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        View spacer = findViewById(R.id.v_status_bar_spacer);
        ViewCompat.setOnApplyWindowInsetsListener(spacer, (v, insets) -> {
            int topInset = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            v.getLayoutParams().height = topInset;
            v.requestLayout();
            return WindowInsetsCompat.CONSUMED;
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottom_nav);

        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState == null) {
            mapFragment = new MapFragment();
            bagFragment = new BagFragment();
            skillFragment = new SkillFragment();
            settingsFragment = new SettingsFragment();
            fm.beginTransaction()
                    .add(R.id.fragment_container, settingsFragment, "4").hide(settingsFragment)
                    .add(R.id.fragment_container, skillFragment, "3").hide(skillFragment)
                    .add(R.id.fragment_container, bagFragment, "2").hide(bagFragment)
                    .add(R.id.fragment_container, mapFragment, "1")
                    .commit();
            activeFragment = mapFragment;
        } else {
            mapFragment = (MapFragment) fm.findFragmentByTag("1");
            bagFragment = (BagFragment) fm.findFragmentByTag("2");
            skillFragment = (SkillFragment) fm.findFragmentByTag("3");
            settingsFragment = (SettingsFragment) fm.findFragmentByTag("4");
            String savedTab = savedInstanceState.getString(ACTIVE_TAB);
            activeFragment = savedTab == null ? null : fm.findFragmentByTag(savedTab);
            if (activeFragment == null) {
                activeFragment = mapFragment;
                if (!bagFragment.isHidden()) activeFragment = bagFragment;
                if (!skillFragment.isHidden()) activeFragment = skillFragment;
                if (!settingsFragment.isHidden()) activeFragment = settingsFragment;
            }
        }

        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_map) {
                switchFragment(mapFragment);
                return true;
            } else if (itemId == R.id.nav_bag) {
                switchFragment(bagFragment);
                return true;
            } else if (itemId == R.id.nav_skill) {
                switchFragment(skillFragment);
                return true;
            } else if (itemId == R.id.nav_settings) {
                switchFragment(settingsFragment);
                return true;
            }
            return false;
        });

        checkApiKey();
    }

    private void switchFragment(Fragment targetFragment) {
        FragmentManager fm = getSupportFragmentManager();
        while (fm.getBackStackEntryCount() > 0) {
            fm.popBackStackImmediate();
        }
        if (activeFragment != targetFragment) {
            fm.beginTransaction()
                    .hide(activeFragment)
                    .show(targetFragment)
                    .commit();
            activeFragment = targetFragment;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (activeFragment != null) outState.putString(ACTIVE_TAB, activeFragment.getTag());
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Character holderChar = PlayerCharacterHolder.getOrCreate(this);
        if (GameManager.getInstance(this).getCurrentCharacter() != holderChar) {
            GameManager.getInstance(this).startGame(holderChar);
        } else {
            GameManager.getInstance(this).onGameResume();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (GameManager.getInstance(this).getCurrentCharacter() != null) {
            GameManager.getInstance(this).onGamePause();
        }
    }

    private void checkApiKey() {
        if (hasShownKeyWarning) return;
        if (TreasureApp.isKeyConfigured(this)) return;

        hasShownKeyWarning = true;
        new AlertDialog.Builder(this)
                .setTitle("提示")
                .setMessage("您尚未配置高德地图API Key，地图功能可能无法正常使用。是否前往设置页面配置？")
                .setPositiveButton("前往设置", (d, which) -> {
                    BottomNavigationView bn = findViewById(R.id.bottom_nav);
                    bn.setSelectedItemId(R.id.nav_settings);
                    switchFragment(settingsFragment);
                })
                .setNegativeButton("稍后再说", null)
                .show();
    }
}
