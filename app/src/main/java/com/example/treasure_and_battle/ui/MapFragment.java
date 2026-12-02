package com.example.treasure_and_battle.ui;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.amap.api.location.AMapLocationClient;
import com.amap.api.location.AMapLocationClientOption;
import com.amap.api.maps.AMap;
import com.amap.api.maps.CameraUpdateFactory;
import com.amap.api.maps.MapView;
import com.amap.api.maps.MapsInitializer;
import com.amap.api.maps.model.CameraPosition;
import com.amap.api.maps.model.Circle;
import com.amap.api.maps.model.CircleOptions;
import com.amap.api.maps.model.LatLng;
import com.amap.api.maps.model.MyLocationStyle;
import com.example.treasure_and_battle.R;
import com.example.treasure_and_battle.TreasureApp;
import com.example.treasure_and_battle.battle.BattleContext;
import com.example.treasure_and_battle.battle.EncounterRequest;
import com.example.treasure_and_battle.event.EventSchedule;
import com.example.treasure_and_battle.manager.event.EventManager;
import com.example.treasure_and_battle.manager.event.EventManager.MapEvent;
import com.example.treasure_and_battle.manager.game.GameManager;
import com.example.treasure_and_battle.manager.battle.MonsterManager;
import com.example.treasure_and_battle.model.common.Rarity;
import com.example.treasure_and_battle.model.entity.MonsterTemplate;
import com.example.treasure_and_battle.model.event.EventConfig;
import com.example.treasure_and_battle.model.event.EventType;
import com.example.treasure_and_battle.model.event.GeoPoint;

import java.util.List;
import java.util.Random;
import java.io.InputStream;

public class MapFragment extends Fragment {
    static final String EVENT_RATE_CHANGED = "event_rate_changed";

    private MapView mMapView;
    private AMap mAMap;
    private AMapLocationClient mLocationClient;
    private boolean isFirstLocate = true;
    private boolean mapActive;
    private boolean locationRequested;
    private Circle mPerceptionCircle;
    private static final int PERCEPTION_RADIUS = 20;
    private Button btnDebug;

    private static final String GENERATION_DEADLINE = "generation_deadline";
    private static final String BATTLE_PREVIEW = "battle_preview";
    private static final String EVENT_OPENED = "event_opened";
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private final EventSchedule eventSchedule = new EventSchedule(SystemClock::elapsedRealtime);
    private final Runnable eventTick = this::runEventTick;
    private Runnable mDebugCountdownRunnable;

    private final androidx.activity.result.ActivityResultLauncher<String[]> locationPermissions =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (mapActive && hasLocationPermission()) startLocation();
            });

    private static final int REQ_NEUTRAL_EVENT = 1002;

    private EventManager mEventManager;

    private View mEventPopup;
    private View mDebugPopup;
    private View mBattleEventPopup;
    private EncounterRequest pendingBattle;
    private TextView tvEventName, tvEventDesc, tvEventReward, tvEventRisk;
    private TextView btnClosePopup;
    private boolean isPopupShowing = false;
    private boolean isDebugPopupShowing = false;

    private ConstraintLayout mMapRoot;
    private SharedPreferences mPrefs;

    private MapEventOverlay eventOverlay;
    private boolean mIsProcessingNeutral;
    private TextView mEventCountdownText;

    private FrameLayout mCircleAnimOverlay;
    private boolean mIsPlayingCircleAnim = false;
    private Runnable mCircleAnimRunnable;
    private boolean mWasInEvent;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        // 在 AMap SDK 初始化之前注入用户自定义 Key
        TreasureApp.applyApiKey(requireContext());

        MapsInitializer.updatePrivacyShow(requireContext(), true, true);
        MapsInitializer.updatePrivacyAgree(requireContext(), true);
        AMapLocationClient.updatePrivacyShow(requireContext(), true, true);
        AMapLocationClient.updatePrivacyAgree(requireContext(), true);

        View view = inflater.inflate(R.layout.fragment_map, container, false);

        mMapView = view.findViewById(R.id.map_view);
        mMapView.onCreate(savedInstanceState);
        mAMap = mMapView.getMap();
        mMapRoot = view.findViewById(R.id.map_root);
        mPrefs = requireContext().getSharedPreferences("GameSettings", Context.MODE_PRIVATE);

        mEventManager = EventManager.getInstance(requireContext());
        if (savedInstanceState != null) {
            eventSchedule.restoreDeadline(savedInstanceState.getLong(GENERATION_DEADLINE, -1));
            pendingBattle = EncounterNavigation.read(savedInstanceState.getParcelable(BATTLE_PREVIEW));
            mWasInEvent = savedInstanceState.getBoolean(EVENT_OPENED);
        }
        applyRateSettings();

        if (DeveloperOptions.hasTools()) initDebugButton();

        initIconOverlay();
        initCircleAnimOverlay();
        initEventPopup(inflater);
        if (DeveloperOptions.hasTools()) initDebugPopup();
        initMapClick();
        if (pendingBattle != null) showBattleEventPopup(pendingBattle);

        initMapSetting();

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        getParentFragmentManager().setFragmentResultListener(EVENT_RATE_CHANGED, getViewLifecycleOwner(),
                (key, result) -> resetEventsAndTimers());
    }

    private void initDebugButton() {
        btnDebug = new Button(requireContext());
        btnDebug.setId(View.generateViewId());
        btnDebug.setText("调试功能");
        btnDebug.setTextSize(14);
        btnDebug.setTextColor(0xFFFFFFFF);
        btnDebug.setBackgroundColor(0xFF607D8B);
        int pad = (int) (8 * getResources().getDisplayMetrics().density);
        btnDebug.setPadding(pad, pad, pad, pad);
        btnDebug.setElevation(8 * getResources().getDisplayMetrics().density);
        btnDebug.setVisibility(View.GONE);

        ConstraintLayout.LayoutParams params = new ConstraintLayout.LayoutParams(
                ConstraintLayout.LayoutParams.WRAP_CONTENT,
                ConstraintLayout.LayoutParams.WRAP_CONTENT);
        params.topToTop = ConstraintLayout.LayoutParams.PARENT_ID;
        params.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
        int topMargin = (int) (80 * getResources().getDisplayMetrics().density);
        int endMargin = (int) (16 * getResources().getDisplayMetrics().density);
        params.setMargins(0, topMargin, endMargin, 0);

        mMapRoot.addView(btnDebug, params);

        btnDebug.setOnClickListener(v -> showDebugPopup());

        addEventCountdownOverlay();
    }

    private void initDebugPopup() {
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        int margin6 = (int) (6 * getResources().getDisplayMetrics().density);

        LinearLayout popupContent = new LinearLayout(requireContext());
        popupContent.setOrientation(LinearLayout.VERTICAL);
        popupContent.setBackgroundResource(R.drawable.bg_panel_treasure_fill_only);
        popupContent.setForeground(getResources().getDrawable(R.drawable.bg_panel_treasure_stroke_only));
        popupContent.setElevation(8 * getResources().getDisplayMetrics().density);
        popupContent.setPadding(pad, pad, pad, pad);
        popupContent.setClickable(true);
        popupContent.setFocusable(true);

        TextView title = new TextView(requireContext());
        title.setText("调试功能");
        title.setTextSize(18);
        title.setTextColor(getResources().getColor(R.color.tb_gold));
        title.setPadding(0, 0, 0, pad);
        popupContent.addView(title);

        addDebugSectionLabel(popupContent, "随机大类（3秒后生成）");
        String[] labels = {"战斗事件大类", "中性事件大类", "增益事件大类"};
        EventType[] types = {EventType.BATTLE, EventType.NEUTRAL, EventType.BENEFIT};
        int[] colors = {0xFFE53935, 0xFFFF9800, 0xFF4CAF50};

        for (int i = 0; i < labels.length; i++) {
            EventType eventType = types[i];
            Button btn = makeDebugButton(labels[i], colors[i]);
            btn.setOnClickListener(b -> {
                hideDebugPopup();
                startDebugCountdown(eventType);
            });
            popupContent.addView(btn);
        }

        Button btnClear = makeDebugButton("清除自身位置事件", 0xFF607D8B);
        btnClear.setOnClickListener(b -> {
            hideDebugPopup();
            GeoPoint pos = mEventManager.currentPosition();
            if (pos != null) {
                int removed = mEventManager.removeEventsAtPosition(pos, 100);
                refreshEventIcons();
                showFloatMsg("已清除附近事件：" + removed + " 个");
            } else {
                showFloatMsg("当前无定位，无法清除");
            }
        });
        popupContent.addView(btnClear);

        addDebugSectionLabel(popupContent, "事件控制");

        Button btnClearAll = makeDebugButton("清空地图所有事件", 0xFFFF5722);
        btnClearAll.setOnClickListener(b -> {
            hideDebugPopup();
            mEventManager.clearAllEvents();
            refreshEventIcons();
            showFloatMsg("已清空地图所有事件");
        });
        popupContent.addView(btnClearAll);

        Button btnPause = makeDebugButton(mEventManager.isPaused() ? "恢复事件生成" : "暂停事件生成",
                mEventManager.isPaused() ? 0xFF4CAF50 : 0xFFFF9800);
        btnPause.setOnClickListener(b -> {
            boolean paused = !mEventManager.isPaused();
            mEventManager.setPaused(paused);
            hideDebugPopup();
            showFloatMsg(paused ? "已暂停事件生成" : "已恢复事件生成");
        });
        popupContent.addView(btnPause);

        addDebugSectionLabel(popupContent, "具体小事件（立即进入）");

        EventConfig.EventItem[] allItems = mEventManager.getEventItems();
        for (EventConfig.EventItem item : allItems) {
            String type = item.getType();
            EventConfig.EventSubItem[] subs = item.getSubEvents();
            if (subs == null || subs.length == 0) {
                if (item.category() == EventType.UNKNOWN) {
                    Button btn = makeDebugButton("未知事件", 0xFF757575);
                    btn.setOnClickListener(b -> {
                        hideDebugPopup();
                        generateSpecificEvent(item, null);
                    });
                    popupContent.addView(btn);
                }
                continue;
            }
            int typeColor;
            switch (type) {
                case "BATTLE":  typeColor = 0xFFFF5252; break;
                case "BENEFIT": typeColor = 0xFF4CAF50; break;
                case "NEUTRAL": typeColor = 0xFFFF9800; break;
                default:        typeColor = 0xFF888888; break;
            }
            for (EventConfig.EventSubItem sub : subs) {
                Button btn = makeDebugButton(type + "：" + sub.getName(), typeColor);
                btn.setOnClickListener(b -> {
                    hideDebugPopup();
                    if (item.category() == EventType.BATTLE) {
                        startActivity(new Intent(requireContext(), BattleActivity.class));
                    } else {
                        openNeutralEventPage(sub, 0);
                    }
                });
                popupContent.addView(btn);
            }
        }

        Button btnCloseDbg = new Button(requireContext());
        btnCloseDbg.setText("关闭");
        btnCloseDbg.setTextSize(14);
        btnCloseDbg.setTextColor(0xFF2196F3);
        btnCloseDbg.setBackgroundResource(R.drawable.bg_tab_idle);
        int btnPad = (int) (10 * getResources().getDisplayMetrics().density);
        btnCloseDbg.setPadding(btnPad, btnPad, btnPad, btnPad);
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        closeParams.topMargin = (int) (10 * getResources().getDisplayMetrics().density);
        btnCloseDbg.setLayoutParams(closeParams);
        btnCloseDbg.setOnClickListener(b -> hideDebugPopup());
        popupContent.addView(btnCloseDbg);

        ScrollView scrollView = new ScrollView(requireContext());
        scrollView.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (int) (getResources().getDisplayMetrics().heightPixels * 0.75)));
        scrollView.addView(popupContent);

        FrameLayout overlay = new FrameLayout(requireContext());
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.setBackgroundColor(0x60000000);
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> hideDebugPopup());

        FrameLayout.LayoutParams popupParams = new FrameLayout.LayoutParams(
                (int) (getResources().getDisplayMetrics().widthPixels * 0.82),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        popupParams.gravity = Gravity.CENTER;
        overlay.addView(scrollView, popupParams);
        overlay.setVisibility(View.GONE);
        mDebugPopup = overlay;
        mMapView.addView(mDebugPopup);
    }

    private void addDebugSectionLabel(LinearLayout parent, String text) {
        TextView label = new TextView(requireContext());
        label.setText(text);
        label.setTextSize(12);
        label.setTextColor(0xFF999999);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        int margin = (int) (5 * getResources().getDisplayMetrics().density);
        params.setMargins(0, margin * 2, 0, margin);
        label.setLayoutParams(params);
        parent.addView(label);
    }

    private Button makeDebugButton(String text, int textColor) {
        Button btn = new Button(requireContext());
        btn.setText(text);
        btn.setTextSize(14);
        btn.setTextColor(textColor);
        btn.setBackgroundResource(R.drawable.bg_tab_idle);
        int btnPad = (int) (10 * getResources().getDisplayMetrics().density);
        btn.setPadding(btnPad, btnPad, btnPad, btnPad);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        int margin = (int) (6 * getResources().getDisplayMetrics().density);
        params.setMargins(0, margin, 0, margin);
        btn.setLayoutParams(params);
        return btn;
    }

    private void showDebugPopup() {
        mDebugPopup.setVisibility(View.VISIBLE);
        isDebugPopupShowing = true;
    }

    private void addEventCountdownOverlay() {
        mEventCountdownText = new TextView(requireContext());
        mEventCountdownText.setTextSize(12);
        mEventCountdownText.setTextColor(0xFFFFFFFF);
        mEventCountdownText.setBackgroundColor(0x80000000);
        int pad = (int) (6 * getResources().getDisplayMetrics().density);
        mEventCountdownText.setPadding(pad * 2, pad, pad * 2, pad);
        mEventCountdownText.setVisibility(View.GONE);

        ConstraintLayout.LayoutParams params = new ConstraintLayout.LayoutParams(
                ConstraintLayout.LayoutParams.WRAP_CONTENT,
                ConstraintLayout.LayoutParams.WRAP_CONTENT);
        params.topToTop = ConstraintLayout.LayoutParams.PARENT_ID;
        params.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
        int topMargin = (int) (80 * getResources().getDisplayMetrics().density);
        int startMargin = (int) (16 * getResources().getDisplayMetrics().density);
        params.setMargins(startMargin, topMargin, 0, 0);

        mMapRoot.addView(mEventCountdownText, params);
    }

    private void hideDebugPopup() {
        if (isDebugPopupShowing) {
            mDebugPopup.setVisibility(View.GONE);
            isDebugPopupShowing = false;
        }
    }

    private void startDebugCountdown(EventType eventType) {
        if (mDebugCountdownRunnable != null) mMainHandler.removeCallbacks(mDebugCountdownRunnable);
        mDebugCountdownRunnable = new Runnable() {
            int countdown = 3;
            @Override
            public void run() {
                if (countdown > 0) {
                    btnDebug.setText("生成中..." + countdown);
                    countdown--;
                    mMainHandler.postDelayed(this, 1000);
                } else {
                    btnDebug.setText("调试功能");
                    mDebugCountdownRunnable = null;
                    EventConfig.EventItem definition = mEventManager.definitionFor(eventType);
                    if (definition != null) generateSpecificEvent(definition, mEventManager.chooseAction(definition));
                }
            }
        };
        mMainHandler.post(mDebugCountdownRunnable);
    }

    private void generateSpecificEvent(EventConfig.EventItem definition, EventConfig.EventSubItem action) {
        if (mEventManager.spawnAtCurrentPosition(definition, action) == null) {
            showFloatMsg("当前无定位，无法生成");
            return;
        }
        refreshEventIcons();
        showFloatMsg("已在当前位置生成：" + (action == null ? "未知事件" : action.getName()));
    }

    private void initMapSetting() {
        mAMap.showBuildings(false);
        mAMap.getUiSettings().setTiltGesturesEnabled(false);
        mAMap.showMapText(mPrefs.getBoolean("showMapPoi", false));
        mAMap.moveCamera(CameraUpdateFactory.zoomTo(18f));
        mAMap.getUiSettings().setZoomGesturesEnabled(true);
        mAMap.getUiSettings().setScrollGesturesEnabled(true);
        mAMap.getUiSettings().setRotateGesturesEnabled(true);
        mAMap.getUiSettings().setZoomControlsEnabled(false);
        mAMap.getUiSettings().setMyLocationButtonEnabled(true);

        mAMap.setOnCameraChangeListener(new AMap.OnCameraChangeListener() {
            @Override
            public void onCameraChange(CameraPosition position) {
                if (mapActive) eventOverlay.updatePositions();
            }

            @Override
            public void onCameraChangeFinish(CameraPosition position) {
                if (mapActive) eventOverlay.updatePositions();
            }
        });
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void runEventTick() {
        mMainHandler.removeCallbacks(eventTick);
        if (!mapActive || !eventSchedule.hasCurrentFix()) return;

        int removed = mEventManager.removeExpiredEvents();
        int generated = 0;
        if (eventSchedule.takeDueBatch(mEventManager.generationInterval())) {
            generated = mEventManager.generateRandomEvents();
            if (generated > 0 && mPrefs.getBoolean("showEventToast", true)) {
                showFloatMsg("生成事件：" + generated);
            }
        }
        // Changes from other screens are reconciled on resume.
        if (removed > 0 || generated > 0) refreshEventIcons();
        updateEventCountdown();
        mMainHandler.postDelayed(eventTick, Math.max(1, Math.min(1000, eventSchedule.remainingMs())));
    }

    private void updateEventCountdown() {
        boolean visible = mPrefs.getBoolean("showEventToast", true) && !mEventManager.isPaused();
        mEventCountdownText.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) return;
        long remaining = eventSchedule.remainingMs();
        if (remaining <= 0) {
            mEventCountdownText.setText("事件即将生成...");
        } else {
            long minutes = remaining / 60000;
            long seconds = remaining % 60000 / 1000;
            mEventCountdownText.setText("距离下次事件生成：" + minutes + "分" + seconds + "秒");
        }
    }

    private void applyRateSettings() {
        int rate = mPrefs.getInt("eventRate", 0);
        long genInterval, battleExp, benefitExp, neutralExp;
        if (rate == 1) {
            genInterval = 60000; battleExp = 180000; benefitExp = 120000; neutralExp = 240000;
        } else if (rate == 2) {
            genInterval = 1800000; battleExp = 5400000; benefitExp = 4500000; neutralExp = 7200000;
        } else {
            genInterval = 10000; battleExp = 30000; benefitExp = 25000; neutralExp = 40000;
        }
        mEventManager.setRate(genInterval, battleExp, benefitExp, neutralExp);
    }

    private void openNeutralEventPage(EventConfig.EventSubItem action, int guardTemplateId) {
        if (action == null) return;
        mIsProcessingNeutral = true;
        Intent intent = new Intent(requireContext(), NeutralEventActivity.class);
        intent.putExtra("event_key", action.getKey());
        intent.putExtra("event_name", action.getName());
        intent.putExtra("event_desc", action.getDesc());
        intent.putExtra("event_reward", action.getReward());
        intent.putExtra("event_risk", action.getRisk());
        intent.putExtra(NeutralEventActivity.GUARD_TEMPLATE_ID, guardTemplateId);
        startActivityForResult(intent, REQ_NEUTRAL_EVENT);
    }

    private void startLocation() {
        try {
            if (mLocationClient == null) {
                mLocationClient = new AMapLocationClient(requireContext());
                AMapLocationClientOption options = new AMapLocationClientOption();
                options.setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy);
                options.setOnceLocation(false);
                options.setInterval(500);
                options.setNeedAddress(false);
                options.setWifiScan(true);
                options.setLocationCacheEnable(false);
                mLocationClient.setLocationOption(options);

                MyLocationStyle style = new MyLocationStyle();
                style.myLocationType(MyLocationStyle.LOCATION_TYPE_LOCATION_ROTATE_NO_CENTER);
                style.radiusFillColor(0x00000000);
                style.strokeColor(0x00000000);
                mAMap.setMyLocationStyle(style);
                mAMap.setOnMyLocationChangeListener(location -> {
                    if (mapActive && location != null) {
                        onPositionChanged(new GeoPoint(location.getLatitude(), location.getLongitude()));
                    }
                });
            }
            mAMap.setMyLocationEnabled(true);
            mLocationClient.startLocation();
        } catch (Exception error) {
            android.util.Log.e("MapFragment", "Location initialization failed", error);
        }
    }

    private void onPositionChanged(GeoPoint position) {
        mEventManager.updateCurrentPosition(position);
        LatLng latLng = MapEventOverlay.toLatLng(position);
        drawPerceptionCircle(latLng);

        if (isFirstLocate) {
            isFirstLocate = false;
            mAMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 18f));
        }
        if (eventSchedule.acceptLocationFix(1000)) runEventTick();

        if (mBattleEventPopup == null && !isPopupShowing && !isDebugPopupShowing
                && !mIsProcessingNeutral && !mIsPlayingCircleAnim) {
            MapEvent battle = mEventManager.firstBattleInRange();
            if (battle != null) processClickedEvent(battle);
        }
    }

    private void drawPerceptionCircle(LatLng center) {
        if (mPerceptionCircle == null) {
            mPerceptionCircle = mAMap.addCircle(new CircleOptions()
                    .center(center)
                    .radius(PERCEPTION_RADIUS)
                    .strokeColor(0xFF90CAF9)
                    .strokeWidth(2)
                    .fillColor(0x3090CAF9));
        } else {
            mPerceptionCircle.setCenter(center);
        }
    }

    private void initMapClick() {
        mAMap.setOnMapClickListener(latLng -> {
            hideEventPopup();
            if (!mapActive || mBattleEventPopup != null || mIsProcessingNeutral || mIsPlayingCircleAnim) return;
            GeoPoint tapped = new GeoPoint(latLng.latitude, latLng.longitude);
            for (MapEvent event : mEventManager.getEvents()) {
                if (tapped.distanceTo(event.position()) <= event.definition().getRadius()) {
                    if (eventSchedule.hasCurrentFix() && mEventManager.inTriggerRange(event)) {
                        playCircleAnimation(event);
                    } else {
                        showEventPopup(event);
                    }
                    break;
                }
            }
        });
    }

    private void processClickedEvent(MapEvent event) {
        EventManager.ResolvedEvent resolved = mEventManager.consume(event);
        refreshEventIcons();
        if (resolved == null) return;

        mWasInEvent = true;
        if (event.type() == EventType.UNKNOWN && resolved.action != null) {
            showFloatMsg("揭开神秘面纱！原来是：" + resolved.action.getName());
        }
        if (resolved.type == EventType.BATTLE) {
            List<Integer> ids = battlePreview(event);
            int level = PlayerCharacterHolder.getOrCreate(requireContext()).getLevel();
            if (!ids.isEmpty()) {
                showBattleEventPopup(new EncounterRequest(ids, level, BattleContext.SurpriseDirection.NONE));
            } else if (resolved.guardTemplateId > 0) {
                showBattleEventPopup(EncounterRequest.single(resolved.guardTemplateId,
                        BattleContext.SurpriseDirection.NONE));
            }
        } else {
            openNeutralEventPage(resolved.action, resolved.guardTemplateId);
            if (resolved.type == EventType.BENEFIT) {
                showFloatMsg("增益事件，你可以在此回复生命、增强力量或打开宝箱");
            }
        }
    }

    private void initIconOverlay() {
        FrameLayout icons = new FrameLayout(requireContext());
        icons.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        icons.setClickable(false);
        icons.setFocusable(false);
        mMapView.addView(icons);
        eventOverlay = new MapEventOverlay(mAMap, icons);
    }

    private void initCircleAnimOverlay() {
        mCircleAnimOverlay = new FrameLayout(requireContext());
        mCircleAnimOverlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        mCircleAnimOverlay.setClickable(false);
        mCircleAnimOverlay.setFocusable(false);
        mMapView.addView(mCircleAnimOverlay);
    }

    private void playCircleAnimation(MapEvent event) {
        mIsPlayingCircleAnim = true;
        mCircleAnimOverlay.removeAllViews();

        android.graphics.Point point = mAMap.getProjection().toScreenLocation(MapEventOverlay.toLatLng(event.position()));
        int animSize = (int) (72 * getResources().getDisplayMetrics().density);
        int color = MapEventOverlay.iconColor(event.type());

        int[] frameResIds = {
                R.drawable.circle_1, R.drawable.circle_2, R.drawable.circle_3,
                R.drawable.circle_4, R.drawable.circle_5
        };

        ImageView circleIv = new ImageView(requireContext());
        circleIv.setImageResource(frameResIds[0]);
        circleIv.setColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(animSize, animSize);
        params.leftMargin = point.x - animSize / 2;
        params.topMargin = point.y - animSize / 2;
        mCircleAnimOverlay.addView(circleIv, params);

        final int[] frameIndex = {0};
        mCircleAnimRunnable = new Runnable() {
            @Override
            public void run() {
                frameIndex[0]++;
                if (frameIndex[0] < frameResIds.length) {
                    circleIv.setImageResource(frameResIds[frameIndex[0]]);
                    mMainHandler.postDelayed(this, 60);
                } else {
                    mCircleAnimOverlay.removeAllViews();
                    mIsPlayingCircleAnim = false;
                    mCircleAnimRunnable = null;
                    processClickedEvent(event);
                }
            }
        };
        mMainHandler.postDelayed(mCircleAnimRunnable, 60);
    }

    private void refreshEventIcons() {
        eventOverlay.sync(mEventManager.getEvents());
    }

    private void initEventPopup(LayoutInflater inflater) {
        View popupContent = inflater.inflate(R.layout.layout_event_popup, null);
        tvEventName = popupContent.findViewById(R.id.tv_event_name);
        tvEventDesc = popupContent.findViewById(R.id.tv_event_desc);
        tvEventReward = popupContent.findViewById(R.id.tv_event_reward);
        tvEventRisk = popupContent.findViewById(R.id.tv_event_risk);
        btnClosePopup = popupContent.findViewById(R.id.btn_close_popup);

        popupContent.setClickable(true);
        popupContent.setFocusable(true);
        btnClosePopup.setOnClickListener(v -> hideEventPopup());

        FrameLayout overlay = new FrameLayout(requireContext());
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.setBackgroundColor(0x60000000);
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> hideEventPopup());

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        FrameLayout.LayoutParams popupParams = new FrameLayout.LayoutParams(
                (int) (screenW * 0.66),
                (int) (screenH * 0.66));
        popupParams.gravity = Gravity.CENTER;
        overlay.addView(popupContent, popupParams);
        overlay.setVisibility(View.GONE);
        mEventPopup = overlay;
        mMapView.addView(mEventPopup);
    }

    private void showEventPopup(MapEvent event) {
        EventConfig.EventSubItem action = event.action();
        String risk;
        if (event.type() == EventType.UNKNOWN) {
            tvEventName.setText("未知事件");
            tvEventDesc.setText("???");
            tvEventReward.setText("???");
            risk = "???";
        } else if (action != null) {
            tvEventName.setText(action.getName());
            StringBuilder description = new StringBuilder();
            if (action.getDesc() != null) description.append(action.getDesc());
            if (event.type() == EventType.BATTLE) {
                appendRoster(description, battlePreview(event));
            } else if (event.guardTemplateId() > 0) {
                description.append("\n【守卫】").append(monsterLabel(event.guardTemplateId()));
            }
            tvEventDesc.setText(description.toString());
            tvEventReward.setText(action.getReward());
            risk = action.getRisk();
        } else {
            tvEventName.setText(event.type().name());
            tvEventDesc.setText("暂无信息");
            tvEventReward.setText("暂无信息");
            risk = "暂无";
        }

        GeoPoint position = mEventManager.currentPosition();
        if (position != null) risk += "  |  距离：" + Math.round(position.distanceTo(event.position())) + "m";
        tvEventRisk.setText(risk);
        mEventPopup.setVisibility(View.VISIBLE);
        isPopupShowing = true;
    }

    private List<Integer> battlePreview(MapEvent event) {
        if (event.battlePreview().isEmpty()) {
            MonsterManager monsters = MonsterManager.getInstance(requireContext());
            int level = PlayerCharacterHolder.getOrCreate(requireContext()).getLevel();
            event.setBattlePreview(monsters.generateMonsterBatch(level, 5, new Random(), null));
        }
        return event.battlePreview();
    }

    private void appendRoster(StringBuilder text, List<Integer> ids) {
        if (ids.isEmpty()) return;
        text.append("\n\n【怪物阵容】共").append(ids.size()).append("只：");
        for (int id : ids) text.append("\n  · ").append(monsterLabel(id));
    }

    private String monsterLabel(int templateId) {
        MonsterTemplate template = MonsterManager.getInstance(requireContext()).getTemplate(templateId);
        if (template == null) return "???";
        Rarity rarity = Rarity.fromId(template.getRarityId());
        return template.getName() + "（" + (rarity == null ? "未知" : rarity.getDisplayName()) + "）";
    }

    private void hideEventPopup() {
        if (isPopupShowing) {
            mEventPopup.setVisibility(View.GONE);
            isPopupShowing = false;
        }
    }

    private void showBattleEventPopup(EncounterRequest request) {
        pendingBattle = request;
        int screenW = getResources().getDisplayMetrics().widthPixels;
        float density = getResources().getDisplayMetrics().density;
        int dp12 = (int) (12 * density);
        int dp14 = (int) (14 * density);
        int dp4 = (int) (4 * density);
        int dp20 = (int) (20 * density);
        int dp24 = (int) (24 * density);
        int dp8 = (int) (8 * density);
        int dp48 = (int) (48 * density);
        int dp6 = (int) (6 * density);

        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(dp20, dp20, dp20, dp20);

        ImageView ivBorder = new ImageView(requireContext());
        try (InputStream is = requireContext().getAssets().open("border/monster_camp.png")) {
            Bitmap raw = BitmapFactory.decodeStream(is);
            int targetW = screenW - dp24 * 2;
            float ratio = (float) targetW / raw.getWidth();
            int targetH = (int) (raw.getHeight() * ratio);
            Bitmap scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, false);
            raw.recycle();
            ivBorder.setImageBitmap(scaled);
        } catch (Exception e) {
            ivBorder.setVisibility(View.GONE);
        }
        ivBorder.setScaleType(ImageView.ScaleType.FIT_XY);

        OutlineTextView tvTitle = new OutlineTextView(requireContext());
        tvTitle.setText("战斗");
        tvTitle.setTextSize(34);
        tvTitle.setTextColor(getResources().getColor(R.color.tb_gold));
        tvTitle.setGravity(Gravity.CENTER);
        tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);

        LinearLayout panel = new LinearLayout(requireContext());
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.bg_panel_treasure_fill_only);
        panel.setForeground(ContextCompat.getDrawable(requireContext(), R.drawable.bg_panel_treasure_stroke_only));
        panel.setPadding(dp12, dp12, dp12, dp12);
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        panelParams.setMargins(dp8, (int) (48 * density), dp8, dp14);

        StringBuilder sb = new StringBuilder();
        sb.append("共").append(request.templateIds().size()).append("只怪物：");
        for (int id : request.templateIds()) sb.append("\n  · ").append(monsterLabel(id));

        TextView tvInfo = new TextView(requireContext());
        tvInfo.setText(sb.toString());
        tvInfo.setTextSize(16);
        tvInfo.setGravity(Gravity.CENTER);
        tvInfo.setTextColor(ContextCompat.getColor(requireContext(), R.color.tb_text_main));
        tvInfo.setLineSpacing(dp6, 1f);
        panel.addView(tvInfo);
        panel.setLayoutParams(panelParams);

        TextView btnEnter = new TextView(requireContext());
        btnEnter.setText("进入战斗");
        btnEnter.setTextSize(15);
        btnEnter.setTypeface(btnEnter.getTypeface(), android.graphics.Typeface.BOLD);
        btnEnter.setTextColor(ContextCompat.getColor(requireContext(), R.color.tb_bg_dark));
        btnEnter.setBackgroundResource(R.drawable.bg_tab_active);
        btnEnter.setGravity(Gravity.CENTER);
        btnEnter.setClickable(true);
        btnEnter.setFocusable(true);
        btnEnter.setAllCaps(false);
        btnEnter.setMinHeight(dp48);
        btnEnter.setPadding(dp12, dp14, dp12, dp14);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        btnParams.setMargins(dp8, dp4, dp8, dp4);
        btnEnter.setLayoutParams(btnParams);
        btnEnter.setOnClickListener(v -> {
            if (pendingBattle != request) return;
            pendingBattle = null;
            hideBattleEventPopup();
            startActivity(EncounterNavigation.battleIntent(requireContext(), request));
        });

        content.addView(tvTitle);
        content.addView(panel);
        content.addView(btnEnter);

        FrameLayout contentWrapper = new FrameLayout(requireContext());
        FrameLayout.LayoutParams borderParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        contentWrapper.addView(ivBorder, borderParams);
        contentWrapper.addView(content, borderParams);

        ScrollView scrollView = new ScrollView(requireContext());
        scrollView.addView(contentWrapper);

        FrameLayout overlay = new FrameLayout(requireContext());
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.setBackgroundColor(0x80000000);
        overlay.setClickable(true);
        overlay.setFocusable(true);

        FrameLayout.LayoutParams scrollParams = new FrameLayout.LayoutParams(
                (int) (screenW * 0.88),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        scrollParams.gravity = Gravity.CENTER;
        overlay.addView(scrollView, scrollParams);

        mBattleEventPopup = overlay;
        mMapView.addView(mBattleEventPopup);
    }

    private void hideBattleEventPopup() {
        if (mBattleEventPopup != null) {
            mMapView.removeView(mBattleEventPopup);
            mBattleEventPopup = null;
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        mIsProcessingNeutral = false;
        setMapActive(!isHidden());
        if (mWasInEvent) {
            mWasInEvent = false;
            GameManager.getInstance(requireContext()).triggerAutoSave();
        }
    }

    private void setMapActive(boolean active) {
        if (mMapView == null || mapActive == active) return;
        mapActive = active;
        eventSchedule.setVisible(active);
        if (!active) {
            stopMapCallbacks();
            mAMap.setMyLocationEnabled(false);
            if (mLocationClient != null) mLocationClient.stopLocation();
            mMapView.onPause();
            return;
        }

        mMapView.onResume();
        mEventManager.removeExpiredEvents();
        refreshEventIcons();
        refreshDebugButton();
        if (hasLocationPermission()) {
            startLocation();
        } else if (!locationRequested) {
            locationRequested = true;
            locationPermissions.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    private void resetEventsAndTimers() {
        applyRateSettings();
        mEventManager.clearAllEvents();
        if (!eventSchedule.hasCurrentFix()) {
            eventSchedule.resetAfter(0);
            return;
        }
        int count = mEventManager.generateRandomEvents();
        if (mapActive) refreshEventIcons();
        if (count > 0) showFloatMsg("速率已切换，生成事件：" + count);
        eventSchedule.resetAfter(mEventManager.generationInterval());
        runEventTick();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        setMapActive(!hidden && isResumed());
    }

    private void refreshDebugButton() {
        if (btnDebug != null) {
            btnDebug.setVisibility(DeveloperOptions.mapToolsEnabled(mPrefs) ? View.VISIBLE : View.GONE);
        }
    }

    private void stopMapCallbacks() {
        mMainHandler.removeCallbacksAndMessages(null);
        mDebugCountdownRunnable = null;
        mCircleAnimRunnable = null;
        mIsPlayingCircleAnim = false;
        if (btnDebug != null) btnDebug.setText("调试功能");
        mCircleAnimOverlay.removeAllViews();
        hideEventPopup();
        hideDebugPopup();
    }

    @Override
    public void onPause() {
        setMapActive(false);
        super.onPause();
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong(GENERATION_DEADLINE, eventSchedule.deadline());
        outState.putBoolean(EVENT_OPENED, mWasInEvent);
        if (pendingBattle != null) {
            outState.putParcelable(BATTLE_PREVIEW, EncounterNavigation.write(new Intent(), pendingBattle));
        }
        if (mMapView != null) mMapView.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        setMapActive(false);
        stopMapCallbacks();
        hideBattleEventPopup();
        mAMap.setOnMyLocationChangeListener(null);
        mAMap.setOnCameraChangeListener(null);
        mAMap.setOnMapClickListener(null);
        if (mLocationClient != null) {
            mLocationClient.onDestroy();
            mLocationClient = null;
        }
        if (mPerceptionCircle != null) {
            mPerceptionCircle.remove();
            mPerceptionCircle = null;
        }
        eventOverlay.clear();
        eventOverlay = null;
        mMapView.onDestroy();
        mMapView = null;
        mAMap = null;
        mMapRoot = null;
        mDebugPopup = null;
        mEventPopup = null;
        mCircleAnimOverlay = null;
        mEventCountdownText = null;
        btnDebug = null;
        btnClosePopup = null;
        tvEventName = null;
        tvEventDesc = null;
        tvEventReward = null;
        tvEventRisk = null;
        isFirstLocate = true;
        if (requireActivity().isFinishing()) {
            mEventManager.clearAllEvents();
            mEventManager.updateCurrentPosition(null);
        }
        super.onDestroyView();
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_NEUTRAL_EVENT && resultCode == Activity.RESULT_OK && data != null) {
            if (data.hasExtra("open_trade")) {
                FragmentManager fm = requireActivity().getSupportFragmentManager();
                TradeFragment tradeFrag = new TradeFragment();
                if (data.hasExtra("merchant_type")) {
                    Bundle args = new Bundle();
                    args.putString("merchant_type", data.getStringExtra("merchant_type"));
                    tradeFrag.setArguments(args);
                }
                fm.beginTransaction()
                        .setReorderingAllowed(true)
                        .add(R.id.fragment_container, tradeFrag, TradeFragment.TAG)
                        .hide(MapFragment.this)
                        .addToBackStack("trade")
                        .commit();
            } else {
                EncounterRequest request = EncounterNavigation.read(data);
                if (request != null) startActivity(EncounterNavigation.battleIntent(requireContext(), request));
            }
        }
    }

    private void showFloatMsg(String text) {
        if (!isAdded() || getActivity() == null) return;
        FloatMsgOverlay.showFloatMsg(getActivity(), text);
    }
}
