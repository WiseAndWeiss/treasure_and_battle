package com.example.treasure_and_battle.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;

import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.TreasureApp;
import com.example.treasure_and_battle.character.Character;
import com.example.treasure_and_battle.manager.game.GameManager;

public class SettingsFragment extends Fragment {

    private SharedPreferences sharedPrefs;
    private RadioGroup rgRate;
    private RadioButton rbFast, rbNormal, rbSlow;
    private int savedRate;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_settings, container, false);

        sharedPrefs = requireContext().getSharedPreferences("GameSettings", Context.MODE_PRIVATE);

        SwitchCompat switchMapPoi = view.findViewById(R.id.switch_show_map_poi);
        boolean isShowPoi = sharedPrefs.getBoolean("showMapPoi", false);
        switchMapPoi.setChecked(isShowPoi);
        switchMapPoi.setOnCheckedChangeListener((buttonView, isChecked) -> {
            sharedPrefs.edit().putBoolean("showMapPoi", isChecked).apply();
        });

        SwitchCompat switchToast = view.findViewById(R.id.switch_event_toast);
        boolean showToast = sharedPrefs.getBoolean("showEventToast", true);
        switchToast.setChecked(showToast);
        switchToast.setOnCheckedChangeListener((buttonView, isChecked) -> {
            sharedPrefs.edit().putBoolean("showEventToast", isChecked).apply();
        });

        rbFast = view.findViewById(R.id.rb_rate_fast);
        rbNormal = view.findViewById(R.id.rb_rate_normal);
        rbSlow = view.findViewById(R.id.rb_rate_slow);
        rgRate = view.findViewById(R.id.rg_event_rate);

        savedRate = sharedPrefs.getInt("eventRate", 0);
        selectRadioSilently(savedRate);

        View btnProfession = view.findViewById(R.id.btn_profession_select);
        btnProfession.setOnClickListener(v -> {
            startActivity(new Intent(requireActivity(), ProfessionSelectActivity.class));
        });

        View btnBackToMain = view.findViewById(R.id.btn_back_to_main);
        btnBackToMain.setOnClickListener(v -> {
            Character ch = PlayerCharacterHolder.getOrCreate(requireContext());
            GameManager.getInstance(requireContext()).triggerAutoSave();
            PlayerCharacterHolder.clear();
            startActivity(new Intent(requireActivity(), EntryActivity.class));
            requireActivity().finish();
        });

        View btnSaveGame = view.findViewById(R.id.btn_save_game);
        if (btnSaveGame != null) {
            btnSaveGame.setOnClickListener(v -> {
                SaveSelectDialog.show(requireContext(), SaveSelectDialog.MODE_SAVE,
                        new SaveSelectDialog.OnSaveActionListener() {
                            @Override
                            public void onLoadSave(Character character) {}

                            @Override
                            public void onSaveComplete() {
                                FloatMsgOverlay.showFloatMsg(requireContext(), "存档成功");
                            }
                        });
            });
        }

        View btnLoadGame = view.findViewById(R.id.btn_load_game);
        if (btnLoadGame != null) {
            btnLoadGame.setOnClickListener(v -> {
                SaveSelectDialog.show(requireContext(), SaveSelectDialog.MODE_LOAD,
                        new SaveSelectDialog.OnSaveActionListener() {
                            @Override
                            public void onLoadSave(Character character) {
                                PlayerCharacterHolder.restoreFrom(character);
                                GameManager.getInstance(requireContext()).startGame(character);
                                FloatMsgOverlay.showFloatMsg(requireContext(), "读档成功");
                            }

                            @Override
                            public void onSaveComplete() {}
                        });
            });
        }

        DeveloperOptions.bind(this, view, sharedPrefs);

        view.findViewById(R.id.btn_set_amap_key).setOnClickListener(v -> showApiKeyDialog());

        return view;
    }

    private int checkedId2Rate(int checkedId) {
        if (checkedId == R.id.rb_rate_fast) return 0;
        if (checkedId == R.id.rb_rate_normal) return 1;
        return 2;
    }

    private void selectRadioSilently(int rate) {
        rgRate.setOnCheckedChangeListener(null);
        if (rate == 1) rbNormal.setChecked(true);
        else if (rate == 2) rbSlow.setChecked(true);
        else rbFast.setChecked(true);
        rgRate.setOnCheckedChangeListener((group, checkedId) -> {
            int newRate = checkedId2Rate(checkedId);
            if (newRate == savedRate) return;
            String msg;
            if (newRate == 0) msg = "确认为快速（10秒/批）？\n将清空当前地图事件并重新生成。";
            else if (newRate == 1) msg = "确认为普通（1分钟/批）？\n将清空当前地图事件并重新生成。";
            else msg = "确认为慢速（30分钟/批）？\n将清空当前地图事件并重新生成。";
            new AlertDialog.Builder(requireContext())
                    .setTitle("是否确认更换速率")
                    .setMessage(msg)
                    .setPositiveButton("确认", (d, which) -> {
                        savedRate = newRate;
                        sharedPrefs.edit().putInt("eventRate", savedRate).apply();
                        getParentFragmentManager().setFragmentResult(MapFragment.EVENT_RATE_CHANGED, Bundle.EMPTY);
                    })
                    .setNegativeButton("取消", (d, which) -> selectRadioSilently(savedRate))
                    .setOnCancelListener(d -> selectRadioSilently(savedRate))
                    .show();
        });
    }

    private void showApiKeyDialog() {
        String currentKey = TreasureApp.getSavedApiKey(requireContext());
        String hintText = currentKey.isEmpty() ? "请输入API Key" : maskKey(currentKey);

        EditText input = new EditText(requireContext());
        input.setHint(hintText);
        input.setTextColor(getResources().getColor(R.color.tb_text_main));
        input.setHintTextColor(getResources().getColor(R.color.tb_text_sub));
        input.setSingleLine();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, (int)(16 * getResources().getDisplayMetrics().density), 0, 0);
        input.setLayoutParams(lp);

        new AlertDialog.Builder(requireContext())
                .setTitle("设置高德API Key")
                .setMessage("可在高德开放平台 console.amap.com 获取Key")
                .setView(input)
                .setPositiveButton("确认", (d, which) -> {
                    String newKey = input.getText().toString().trim();
                    TreasureApp.saveApiKey(requireContext(), newKey);
                    FloatMsgOverlay.showFloatMsg(requireContext(), "API Key 已保存，请重启应用生效");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private static String maskKey(String key) {
        if (key.length() <= 8) return "****";
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }
}
