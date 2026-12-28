package com.five.carhome;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.core.AmapBroadcast;
import com.five.carhome.core.CarBus;
import com.five.carhome.core.Diag;
import com.five.carhome.core.DriveState;
import com.five.carhome.core.Events;
import com.five.carhome.core.Exporter;
import com.five.carhome.core.LogX;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Prefs;
import com.five.carhome.core.Scenes;
import com.five.carhome.core.SystemHome;
import com.five.carhome.core.Ui;
import com.five.carhome.map.MapPluginLoader;
import com.five.carhome.media.MediaState;
import com.five.carhome.media.MediaHub;
import com.five.carhome.view.AppDrawerView;
import com.five.carhome.view.CarCenterView;
import com.five.carhome.view.CarQuickCardView;
import com.five.carhome.view.ClockCardView;
import com.five.carhome.view.DiagView;
import com.five.carhome.view.DockView;
import com.five.carhome.view.MapCardView;
import com.five.carhome.view.MediaCardView;
import com.five.carhome.view.NavOverlayView;
import com.five.carhome.view.ScenePanelView;
import com.five.carhome.view.SceneStripView;
import com.five.carhome.view.WallpaperView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * five 桌面 v7 主界面（HOME）：
 * 顶部状态带（96）+ 内容区（1856×856 设计像素，五套布局）+ 常驻 Dock（92）。
 * 二级页（车控中心 / 全部应用 / 场景面板 / 诊断自检）覆盖在内容区之上，Dock 始终可见。
 */
public final class HomeActivity extends Activity implements MapCardView.Host {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int REQ_ROLE = 4321;
    private static final int REQ_EXPORT = 4322;

    private static final String MAP_PKG = "com.gwm.app.map";
    private static final String MAP_MAIN = "com.gwm.app.map.activity.MapMainActivity";
    private static final String UNION_PKG = "com.gwm.app.media.union";
    private static final String PLAYER_CARD = "com.gwm.app.media.union.playercard.ui.PlayerCardActivity";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaHub hub;
    private Palette p;

    private FrameLayout root, content;
    private WallpaperView wallpaper;
    private DockView dock;
    private MapCardView mapCard;
    private NavOverlayView navOverlay;
    private ClockCardView clockCard;
    private MediaCardView mediaCard;
    private CarQuickCardView carQuick;
    private SceneStripView sceneStrip;
    private CarCenterView carCenter;
    private AppDrawerView appDrawer;
    private ScenePanelView scenePanel;
    private DiagView diagView;
    private TextView toast;
    private LinearLayout appsPill;
    private int builtLayout = -1;
    private boolean isDefaultHome = false;
    private boolean defaultInited = false;
    private long mapOpenAt = 0L;
    private static final long MAP_WATCH_MS = 2500L;
    private int mapTry = 0;
    private boolean homeStopped = false;
    private final Runnable mapWatch = new Runnable() {
        @Override
        public void run() {
            if (homeStopped) return;
            if (mapTry >= 2) {
                LogX.w("Home", "openMap: map still not foreground after retries");
                Events.log("Map", "openMapGiveUp", SystemHome.describe(HomeActivity.this));
                return;
            }
            mapTry++;
            LogX.w("Home", "openMap: still on home after " + MAP_WATCH_MS + "ms, retry #" + mapTry);
            Events.log("Map", "openMapRetry", "try=" + mapTry + " " + SystemHome.describe(HomeActivity.this));
            if (mapTry == 1) {
                if (startMap(1)) ui.postDelayed(this, MAP_WATCH_MS);
            } else {
                try {
                    Intent b = new Intent("com.gwm.intent.Action.WidgetClick");
                    b.setPackage(MAP_PKG);
                    b.putExtra("WidgetRoute", 5);
                    b.putExtra("WidgetType", 5);
                    b.putExtra("WidgetEvent", true);
                    sendBroadcast(b);
                    LogX.i("Home", "sent WidgetClick broadcast (retry)");
                } catch (Throwable t) {
                    LogX.w("Home", "send WidgetClick failed: " + Diag.safeText(t));
                }
            }
        }
    };
    private String lastGearPill = "";
    private boolean lastDriving = false;
    private boolean lastHeadlight = false;

    // ======================= 监听器 =======================
    private final DockView.Listener dockListener = new DockView.Listener() {
        @Override
        public void onHome() {
            closeOverlays();
        }

        @Override
        public void onScenes() {
            openScenes();
        }

        @Override
        public void onCar() {
            openCarCenter();
        }

        @Override
        public void onDiag() {
            openDiag();
        }

        @Override
        public void onSettings() {
            openSettings();
        }

        @Override
        public void onPrev() {
            Events.tap("Music", "dockPrev", stateDetail());
            hub.previous();
        }

        @Override
        public void onToggle() {
            Events.tap("Music", "dockToggle", stateDetail());
            hub.playPause();
        }

        @Override
        public void onNext() {
            Events.tap("Music", "dockNext", stateDetail());
            hub.next();
        }

        @Override
        public void onClimate() {
            Events.tap("Dock", "climate", "");
            openSystemSettings();
        }
    };

    private final MediaCardView.Listener mediaListener = new MediaCardView.Listener() {
        @Override
        public void onPrev() {
            Events.tap("Music", "cardPrev", stateDetail());
            hub.previous();
        }

        @Override
        public void onToggle() {
            Events.tap("Music", "cardToggle", stateDetail());
            hub.playPause();
        }

        @Override
        public void onNext() {
            Events.tap("Music", "cardNext", stateDetail());
            hub.next();
        }

        @Override
        public void onOpenPlayer() {
            Events.tap("Music", "cardOpenPlayer", stateDetail());
            openPlayer();
        }
    };

    private final CarQuickCardView.Listener carQuickListener = new CarQuickCardView.Listener() {
        @Override
        public void onWindow(int idx, int level) {
            clickWindow(idx, level);
        }

        @Override
        public void onAllClose() {
            closeAllWindows();
        }

        @Override
        public void onMore() {
            openCarCenter();
        }

        @Override
        public void onHint(String msg) {
            showToast(msg);
        }
    };

    private final SceneStripView.Listener sceneStripListener = new SceneStripView.Listener() {
        @Override
        public void onScene(String id) {
            runScene(id);
        }
    };

    private final CarCenterView.Listener carCenterListener = new CarCenterView.Listener() {
        @Override
        public void onBack() {
            closeOverlays();
        }

        @Override
        public void onHint(String msg) {
            showToast(msg);
        }
    };

    private final AppDrawerView.Listener drawerListener = new AppDrawerView.Listener() {
        @Override
        public void onLaunch(AppDrawerView.Entry e) {
            launchApp(e);
        }

        @Override
        public void onClose() {
            closeOverlays();
        }
    };

    private final ScenePanelView.Listener scenePanelListener = new ScenePanelView.Listener() {
        @Override
        public void onScene(String id) {
            runScene(id);
            closeOverlays();
        }

        @Override
        public void onClose() {
            closeOverlays();
        }

        @Override
        public void onVolume(int v) {
            Events.tap("ScenePanel", "volume", "value=" + v);
            CarBus.write(HomeActivity.this, "sys.settings.audio.media_volume", String.valueOf(v));
            showToast("媒体音量 → " + v + "%");
        }

        @Override
        public void onBrightness(int v) {
            Events.tap("ScenePanel", "brightness", "value=" + v);
            CarBus.write(HomeActivity.this, "sys.settings.display.brightness_level", String.valueOf(v));
            showToast("屏幕亮度 → " + v + "%");
        }

        @Override
        public void onDayNight() {
            int cur = Prefs.themeMode(HomeActivity.this);
            int next = cur == 0 ? 2 : (cur == 2 ? 1 : 0);
            Prefs.setThemeMode(HomeActivity.this, next);
            Events.tap("ScenePanel", "dayNight", "to=" + next);
            applyTheme();
            if (scenePanel != null) scenePanel.setDayNightText(next == 0 ? "自动" : (next == 2 ? "日间" : "夜间"));
            showToast("显示模式：" + (next == 0 ? "跟随系统" : (next == 2 ? "日间" : "夜间")));
        }

        @Override
        public void onKeepScreen(boolean on) {
            Events.tap("ScenePanel", "keepScreen", "on=" + on);
            try {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                showToast("屏幕常亮已开启");
            } catch (Throwable ignored) {
            }
        }
    };

    private final DiagView.Listener diagListener = new DiagView.Listener() {
        @Override
        public void onBack() {
            closeOverlays();
        }

        @Override
        public void onExport() {
            Events.tap("Diag", "export", "");
            Exporter.start(HomeActivity.this, REQ_EXPORT);
        }
    };

    private final DriveState.Listener driveListener = new DriveState.Listener() {
        @Override
        public void onChanged() {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    applyDriveState();
                }
            });
        }
    };

    private final AmapBroadcast.Listener amapListener = new AmapBroadcast.Listener() {
        @Override
        public void onNavChanged() {
            ui.post(new Runnable() {
                @Override
                public void run() {
                    if (navOverlay != null) navOverlay.bind();
                }
            });
        }

        @Override
        public void onLaneChanged() {
            onNavChanged();
        }

        @Override
        public void onLightChanged() {
            onNavChanged();
        }

        @Override
        public void onMapState(int state) {
            Events.log("Nav", "mapState", "state=" + state);
        }

        @Override
        public void onHeadlight(boolean on) {
            LogX.i("Home", "headlight=" + on);
        }

        @Override
        public void onAcc(boolean on) {
            Events.log("Home", "acc", "on=" + on);
            if (on) {
                LogX.i("Home", "ACC ON");
                if (mapCard != null) mapCard.reload();
            } else {
                LogX.i("Home", "ACC OFF");
                Prefs.setLastScene(HomeActivity.this, Prefs.lastScene(HomeActivity.this));
            }
        }
    };

    // ======================= 生命周期 =======================
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pullFullscreen();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        Ui.setScale(Math.max(dm.widthPixels, dm.heightPixels) / 1920f);
        LogX.i("Home", "onCreate screen=" + dm.widthPixels + "x" + dm.heightPixels + " scale=" + Ui.scale());
        Events.log("Home", "onCreate", "screen=" + dm.widthPixels + "x" + dm.heightPixels + " layout=" + Prefs.uiLayout(this)
                + " theme=" + Theme_name() + " mode=" + Prefs.themeMode(this));

        hub = new MediaHub(this);
        hub.setListener(new MediaHub.Listener() {
            @Override
            public void onState(MediaState st, String note) {
                if (mediaCard != null) mediaCard.bind(st);
                if (dock != null) dock.bind(st);
                LogX.d("Home", "media state: " + note);
                if (!note.contains("metadata")) {
                    Events.log("Media", "state", note + " | hasMedia=" + st.hasMedia + " playing=" + st.isPlaying()
                            + " title=" + st.title + " artist=" + st.artist + " pkg=" + st.pkg
                            + " pos=" + st.currentPositionMs() + "/" + st.durationMs);
                }
            }
        });

        buildUi();
        if (hub != null) {
            MediaState initSt = hub.getState();
            if (mediaCard != null) mediaCard.bind(initSt);
            if (dock != null) dock.bind(initSt);
        }
        refreshDefaultState();
        logHomeType("onCreate");
        AmapBroadcast.setListener(amapListener);
        AmapBroadcast.start(this);
        DriveState.setListener(driveListener);
        DriveState.start(this);
        applyTheme();
        updateClock();
        applyDriveState();
        if (mapCard != null) mapCard.startLoad();
    }

    private String Theme_name() {
        return com.five.carhome.core.Theme.familyName(Prefs.themeFamily(this));
    }

    @Override
    protected void onStart() {
        super.onStart();
        homeStopped = false;
        ui.removeCallbacks(mapWatch);
        LogX.i("Home", "onStart reconnectReq=" + Prefs.isReconnectRequested(this));
        Events.log("Home", "onStart", "reconnectReq=" + Prefs.isReconnectRequested(this) + " layout=" + builtLayout);
        if (mapOpenAt > 0) {
            long dt = SystemClock.elapsedRealtime() - mapOpenAt;
            if (dt < 8000) {
                mapOpenAt = 0;
                int ht = SystemHome.current(this);
                Events.log("Map", "openMapBounced", "afterMs=" + dt + " home_type=" + ht);
                LogX.w("Home", "openMap bounced back after " + dt + " ms, home_type=" + ht + " (" + SystemHome.name(ht) + ")");
                Diag.Step s = Diag.step("openmap", "打开高德地图");
                s.state = Diag.WARN;
                s.detail = "启动后 " + dt + " ms 就回到了桌面（" + SystemHome.describe(this) + "）";
            }
        }
        logHomeType("onStart");
        if (Prefs.isReconnectRequested(this)) {
            Prefs.clearReconnect(this);
            hub.reconnectNow();
        } else {
            hub.connect();
        }
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    @Override
    protected void onResume() {
        super.onResume();
        int want = Prefs.uiLayout(this);
        if (builtLayout >= 0 && want != builtLayout) {
            Events.log("Home", "layoutChanged", "from=" + builtLayout + " to=" + want + " -> recreate");
            LogX.i("Home", "layout changed " + builtLayout + " -> " + want + ", recreate");
            recreate();
            return;
        }
        refreshDefaultState();
        applyTheme();
        if (clockCard != null) clockCard.update();
        if (carQuick != null) carQuick.refresh();
        if (carCenter != null && carCenter.getVisibility() == View.VISIBLE) carCenter.refresh();
        if (diagView != null && diagView.getVisibility() == View.VISIBLE) diagView.refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        homeStopped = true;
        ui.removeCallbacks(mapWatch);
        LogX.i("Home", "onStop");
        Events.log("Home", "onStop", "");
        ui.removeCallbacks(tick);
        ui.removeCallbacks(hideToast);
        if (toast != null) toast.setAlpha(0f);
    }

    @Override
    protected void onDestroy() {
        LogX.i("Home", "onDestroy");
        Events.log("Home", "onDestroy", "");
        ui.removeCallbacksAndMessages(null);
        if (hub != null) hub.disconnect();
        AmapBroadcast.setListener(null);
        AmapBroadcast.stop();
        DriveState.stop();
        MapPluginLoader.stopStateProbe();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra("reload_map", false)) {
            LogX.i("Home", "onNewIntent reload_map");
            if (mapCard != null) {
                mapCard.reload();
                showToast("正在重新加载地图…");
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean dark = (newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        LogX.i("Home", "onConfigurationChanged uiModeNight=" + dark);
        Events.log("Home", "configChanged", "night=" + dark);
        applyTheme();
    }

    @Override
    public void onBackPressed() {
        if (closeOverlays()) return;
        LogX.d("Home", "back ignored on home");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ROLE) {
            LogX.i("Home", "role request result=" + resultCode);
            refreshDefaultState();
            showToast(isDefaultHome ? "已设为默认桌面" : "未设置成功，可在系统设置 → 默认应用里选择 five 桌面");
        } else if (requestCode == REQ_EXPORT) {
            Exporter.onResult(this, resultCode, data, new Exporter.Callback() {
                @Override
                public void onDone(String msg) {
                    showToast(msg);
                }
            });
        }
    }

    // ======================= 布局 =======================
    private void pullFullscreen() {
        try {
            Window win = getWindow();
            if (Build.VERSION.SDK_INT >= 30) {
                win.setDecorFitsSystemWindows(false);
            } else {
                win.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
            win.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            win.setStatusBarColor(0x00000000);
            win.setNavigationBarColor(0x00000000);
        } catch (Throwable t) {
            LogX.w("Home", "pullFullscreen failed: " + Diag.safeText(t));
        }
    }

    /** 车机系统顶栏高度（真实屏高 - 应用可用高度，本车 1080-984=96px）；顶部留给原厂状态栏，不遮挡。 */
    private int carTopBarHeight() {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            DisplayMetrics real = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(real);
            int h = real.heightPixels - dm.heightPixels;
            if (h < 0) h = 0;
            if (h > 200) h = 200;
            LogX.i("Home", "carTopBar=" + h + " real=" + real.widthPixels + "x" + real.heightPixels
                    + " dm=" + dm.widthPixels + "x" + dm.heightPixels);
            return h;
        } catch (Throwable t) {
            return Ui.p(96);
        }
    }

    private void buildUi() {
        builtLayout = Prefs.uiLayout(this);
        mapCard = null; navOverlay = null; clockCard = null; mediaCard = null; carQuick = null; sceneStrip = null;
        LogX.i("Home", "buildUi layout=" + builtLayout + " (" + Prefs.uiLayoutName(builtLayout) + ")");
        Events.log("Home", "buildUi", "layout=" + builtLayout + " (" + Prefs.uiLayoutName(builtLayout) + ")");

        root = new FrameLayout(this);
        wallpaper = new WallpaperView(this);
        root.addView(wallpaper, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, carTopBarHeight(), 0, 0);
        root.addView(col, new FrameLayout.LayoutParams(MATCH, MATCH));

        content = new FrameLayout(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        clp.leftMargin = Ui.p(32);
        clp.rightMargin = Ui.p(32);
        clp.topMargin = Ui.p(8);
        clp.bottomMargin = Ui.p(8);
        col.addView(content, clp);

        dock = new DockView(this, dockListener);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(MATCH, Ui.p(92));
        dlp.leftMargin = Ui.p(32);
        dlp.rightMargin = Ui.p(32);
        dlp.bottomMargin = Ui.p(12);
        col.addView(dock, dlp);

        if (builtLayout == 2) buildTall();
        else if (builtLayout == 3) buildFull();
        else if (builtLayout == 4) buildHalf();
        else if (builtLayout == 5) buildBar();
        else buildWide();

        appsPill = new LinearLayout(this);
        appsPill.setOrientation(LinearLayout.HORIZONTAL);
        appsPill.setGravity(Gravity.CENTER_VERTICAL);
        appsPill.setPadding(Ui.p(18), 0, Ui.p(22), 0);
        appsPill.addView(Ui.icon(this, R.drawable.ic_grid, 0xFFA6B4C6, 26));
        TextView appsTv = Ui.tv(this, "全部应用", 20, 0xFFEBF0F6, 1);
        LinearLayout.LayoutParams atlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        atlp.leftMargin = Ui.p(10);
        appsPill.addView(appsTv, atlp);
        appsPill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openApps();
            }
        });
        FrameLayout.LayoutParams aplp = new FrameLayout.LayoutParams(WRAP, Ui.p(60), Gravity.TOP | Gravity.START);
        aplp.leftMargin = Ui.p(16);
        aplp.topMargin = Ui.p(16);
        content.addView(appsPill, aplp);

        carCenter = new CarCenterView(this, carCenterListener);
        content.addView(carCenter, new FrameLayout.LayoutParams(MATCH, MATCH));
        carCenter.setVisibility(View.GONE);

        appDrawer = new AppDrawerView(this, drawerListener);
        content.addView(appDrawer, new FrameLayout.LayoutParams(MATCH, MATCH));
        appDrawer.setVisibility(View.GONE);

        scenePanel = new ScenePanelView(this, scenePanelListener);
        content.addView(scenePanel, new FrameLayout.LayoutParams(MATCH, MATCH));
        scenePanel.setVisibility(View.GONE);

        diagView = new DiagView(this, diagListener);
        content.addView(diagView, new FrameLayout.LayoutParams(MATCH, MATCH));
        diagView.setVisibility(View.GONE);

        toast = Ui.tv(this, "", 19, 0xFFEBF0F6, 1);
        toast.setGravity(Gravity.CENTER);
        toast.setPadding(Ui.p(24), Ui.p(12), Ui.p(24), Ui.p(12));
        toast.setAlpha(0f);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        toastLp.bottomMargin = Ui.p(120);
        root.addView(toast, toastLp);

        setContentView(root);
    }

    private FrameLayout mapBox() {
        FrameLayout box = new FrameLayout(this);
        mapCard = new MapCardView(this, this);
        box.addView(mapCard, new FrameLayout.LayoutParams(MATCH, MATCH));
        navOverlay = new NavOverlayView(this);
        box.addView(navOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        return box;
    }

    /** P01 宽版 4:2：左地图 1220 + 右列 620（时间 164 / 媒体 164 / 车控 368 / 场景 112）。 */
    private void buildWide() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(row, new FrameLayout.LayoutParams(MATCH, MATCH));

        FrameLayout mb = mapBox();
        mapCard.setDesign("com.gwm.app.map.biz.multidisplay.view.WidgetMapAgileBallView4x2", 1228f / 856f);
        row.addView(mb, new LinearLayout.LayoutParams(0, MATCH, 1f));
        navOverlay.setGeometry(760, 760, 24);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.p(620), MATCH);
        rlp.leftMargin = Ui.p(16);
        row.addView(right, rlp);

        clockCard = new ClockCardView(this, new ClockCardView.Listener() {
            @Override
            public void onSettings() {
                openSettings();
            }
        }, 0);
        right.addView(clockCard, new LinearLayout.LayoutParams(MATCH, 0, 164f));

        mediaCard = new MediaCardView(this, mediaListener, 0);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(MATCH, 0, 164f);
        mlp.topMargin = Ui.p(16);
        right.addView(mediaCard, mlp);

        carQuick = new CarQuickCardView(this, carQuickListener, 0);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MATCH, 0, 368f);
        clp.topMargin = Ui.p(16);
        right.addView(carQuick, clp);

        sceneStrip = new SceneStripView(this, sceneStripListener);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, 0, 112f);
        slp.topMargin = Ui.p(16);
        right.addView(sceneStrip, slp);
    }

    /** P03 竖版 2:3：左 598 地图 + 中列（时间 184 / 音乐大卡 464 / 场景 176）+ 右 606 车控四档。 */
    private void buildTall() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(row, new FrameLayout.LayoutParams(MATCH, MATCH));

        FrameLayout mb = mapBox();
        mapCard.setDesign("com.gwm.app.map.biz.multidisplay.view.WidgetMapAgileBallView2x3", 598f / 856f);
        row.addView(mb, new LinearLayout.LayoutParams(Ui.p(598), MATCH));
        navOverlay.setGeometry(558, 558, 24);
        navOverlay.setLaneEnabled(false);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        mlp.leftMargin = Ui.p(16);
        row.addView(mid, mlp);

        clockCard = new ClockCardView(this, new ClockCardView.Listener() {
            @Override
            public void onSettings() {
                openSettings();
            }
        }, 0);
        mid.addView(clockCard, new LinearLayout.LayoutParams(MATCH, 0, 184f));

        mediaCard = new MediaCardView(this, mediaListener, 1);
        LinearLayout.LayoutParams mmlp = new LinearLayout.LayoutParams(MATCH, 0, 464f);
        mmlp.topMargin = Ui.p(16);
        mid.addView(mediaCard, mmlp);

        sceneStrip = new SceneStripView(this, sceneStripListener);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, 0, 176f);
        slp.topMargin = Ui.p(16);
        mid.addView(sceneStrip, slp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.p(606), MATCH);
        rlp.leftMargin = Ui.p(16);
        row.addView(right, rlp);
        carQuick = new CarQuickCardView(this, carQuickListener, 1);
        right.addView(carQuick, new LinearLayout.LayoutParams(MATCH, MATCH));
    }

    /** P02 导航优先（全屏）：地图铺满 + 转向条 + 车道/红绿灯 + ETA + 右下媒体/车控条。 */
    private void buildFull() {
        FrameLayout box = new FrameLayout(this);
        content.addView(box, new FrameLayout.LayoutParams(MATCH, MATCH));
        mapCard = new MapCardView(this, this);
        mapCard.setDesign("com.gwm.app.map.biz.multidisplay.view.WidgetMapAgileBallView4x2", 1228f / 856f);
        box.addView(mapCard, new FrameLayout.LayoutParams(MATCH, MATCH));
        navOverlay = new NavOverlayView(this);
        box.addView(navOverlay, new FrameLayout.LayoutParams(MATCH, MATCH));
        navOverlay.setGeometry(900, 720, 24);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(Ui.p(528), Ui.p(112), Gravity.BOTTOM | Gravity.END);
        blp.rightMargin = Ui.p(24);
        blp.bottomMargin = Ui.p(24);
        box.addView(bar, blp);
        bar.setTag("fullBar");
        bar.setBackground(Ui.roundStroke(p == null ? 0xFF17202C : p.surface, Ui.p(16), p == null ? 0x29EBF0F6 : p.line2, 1f));
        mediaCard = new MediaCardView(this, mediaListener, 2);
        bar.addView(mediaCard, new LinearLayout.LayoutParams(0, MATCH, 1f));
        FrameLayout carBtn = new FrameLayout(this);
        ImageView carIc = Ui.icon(this, R.drawable.ic_car, 0xFFFFFFFF, 32);
        carBtn.addView(carIc, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));
        carBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openCarCenter();
            }
        });
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(Ui.p(72), Ui.p(72));
        cblp.rightMargin = Ui.p(18);
        bar.addView(carBtn, cblp);
        carBtn.setTag("carBtn");
    }

    /** P04 半屏 2:2：2×2 四宫格。 */
    private void buildHalf() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        content.addView(col, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        col.addView(row1, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        FrameLayout mb = mapBox();
        mapCard.setDesign("com.gwm.app.map.biz.multidisplay.view.WidgetMapAgileBallView4x2", 1228f / 856f);
        row1.addView(mb, new LinearLayout.LayoutParams(0, MATCH, 1f));
        navOverlay.setGeometry(620, 0, 24);
        navOverlay.setLaneEnabled(false);
        navOverlay.setEtaEnabled(false);

        mediaCard = new MediaCardView(this, mediaListener, 1);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        mlp.leftMargin = Ui.p(16);
        row1.addView(mediaCard, mlp);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        r2lp.topMargin = Ui.p(16);
        col.addView(row2, r2lp);

        LinearLayout left2 = new LinearLayout(this);
        left2.setOrientation(LinearLayout.VERTICAL);
        row2.addView(left2, new LinearLayout.LayoutParams(0, MATCH, 1f));
        clockCard = new ClockCardView(this, new ClockCardView.Listener() {
            @Override
            public void onSettings() {
                openSettings();
            }
        }, 1);
        left2.addView(clockCard, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        sceneStrip = new SceneStripView(this, sceneStripListener);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        slp.topMargin = Ui.p(12);
        left2.addView(sceneStrip, slp);

        carQuick = new CarQuickCardView(this, carQuickListener, 0);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        clp.leftMargin = Ui.p(16);
        row2.addView(carQuick, clp);
    }

    /** P05 横条 2:1：上排 地图 1220 + 媒体 620；下排 时间+场景 620 + 车控宽卡 1220。 */
    private void buildBar() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        content.addView(col, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        col.addView(row1, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        FrameLayout mb = mapBox();
        mapCard.setDesign("com.gwm.app.map.biz.multidisplay.view.WidgetMapAgileBallView4x2", 1228f / 856f);
        row1.addView(mb, new LinearLayout.LayoutParams(Ui.p(1220), MATCH));
        navOverlay.setGeometry(640, 0, 24);
        navOverlay.setLaneEnabled(false);
        navOverlay.setEtaEnabled(false);

        mediaCard = new MediaCardView(this, mediaListener, 1);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        mlp.leftMargin = Ui.p(16);
        row1.addView(mediaCard, mlp);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        r2lp.topMargin = Ui.p(16);
        col.addView(row2, r2lp);

        LinearLayout left2 = new LinearLayout(this);
        left2.setOrientation(LinearLayout.VERTICAL);
        row2.addView(left2, new LinearLayout.LayoutParams(Ui.p(620), MATCH));
        clockCard = new ClockCardView(this, new ClockCardView.Listener() {
            @Override
            public void onSettings() {
                openSettings();
            }
        }, 1);
        left2.addView(clockCard, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        sceneStrip = new SceneStripView(this, sceneStripListener);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        slp.topMargin = Ui.p(12);
        left2.addView(sceneStrip, slp);

        carQuick = new CarQuickCardView(this, carQuickListener, 2);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        clp.leftMargin = Ui.p(16);
        row2.addView(carQuick, clp);
    }

    // ======================= 主题 =======================
    private void applyTheme() {
        p = Palette.get(this);
        if (wallpaper != null) wallpaper.setPalette(p);
        if (dock != null) dock.applyPalette(p);
        if (mapCard != null) mapCard.applyPalette(p);
        if (navOverlay != null) navOverlay.applyPalette(p);
        if (clockCard != null) clockCard.applyPalette(p);
        if (mediaCard != null) mediaCard.applyPalette(p);
        if (carQuick != null) carQuick.applyPalette(p);
        if (sceneStrip != null) sceneStrip.applyPalette(p);
        if (carCenter != null) carCenter.applyPalette(p);
        if (appDrawer != null) appDrawer.applyPalette(p);
        if (scenePanel != null) scenePanel.applyPalette(p);
        if (diagView != null) diagView.applyPalette(p);
        if (toast != null) {
            toast.setTextColor(p.txt);
            toast.setBackground(Ui.roundStroke(p.toastBg, Ui.p(22), p.line2, 1f));
        }
        if (appsPill != null) {
            appsPill.setBackground(Ui.roundStroke(p.surface, Ui.p(p.rCtl), p.line, 1f));
            ((ImageView) appsPill.getChildAt(0)).setColorFilter(p.acc);
            ((TextView) appsPill.getChildAt(1)).setTextColor(p.txt);
        }
        View carBtn = content == null ? null : content.findViewWithTag("carBtn");
        if (carBtn != null) carBtn.setBackground(Ui.round(p.acc, Ui.p(14)));
        View fullBar = content == null ? null : content.findViewWithTag("fullBar");
        if (fullBar != null) fullBar.setBackground(Ui.roundStroke(p.surface, Ui.p(16), p.line2, 1f));
        LogX.d("Theme", "applied family=" + p.family + " dark=" + p.dark + " mode=" + Prefs.themeMode(this));
    }

    // ======================= 时钟 / 状态 =======================
    private void updateClock() {
        if (clockCard != null) clockCard.update();
    }

    private void applyDriveState() {
        DriveState.State s = DriveState.get();
        String pill = DriveState.gearPill();
        if (!pill.equals(lastGearPill)) {
            lastGearPill = pill;
            if (dock != null) dock.setGearPill(pill);
        }
        boolean driving = DriveState.locked();
        if (driving != lastDriving) {
            lastDriving = driving;
            if (carQuick != null) carQuick.setDriving(driving);
            if (carCenter != null) carCenter.setDriving(driving);
            if (appDrawer != null) appDrawer.setDriving(driving);
            if (dock != null) dock.setActive(dockActive);
        }
        if (clockCard != null) clockCard.update();
        if (s.headlight != lastHeadlight) {
            lastHeadlight = s.headlight;
            if (Prefs.themeMode(this) == 0) applyTheme();
        }
    }

    private String dockActive = "home";

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            try {
                MediaState st = hub == null ? null : hub.getState();
                if (st != null && st.hasMedia) {
                    long cur = st.currentPositionMs();
                    if (mediaCard != null) mediaCard.updateProgress(cur, st.durationMs);
                }
            } catch (Throwable t) {
                LogX.e("Home", "tick failed", t);
            }
            if (navOverlay != null) navOverlay.bind();
            ui.postDelayed(this, 1000);
        }
    };

    private final Runnable hideToast = new Runnable() {
        @Override
        public void run() {
            if (toast != null) toast.animate().alpha(0f).setDuration(240).start();
        }
    };

    private void showToast(String msg) {
        if (toast == null) return;
        toast.animate().cancel();
        toast.bringToFront();
        toast.setText(msg);
        toast.setAlpha(0f);
        toast.animate().alpha(1f).setDuration(150).start();
        ui.removeCallbacks(hideToast);
        ui.postDelayed(hideToast, 2400);
    }

    // ======================= 车控 =======================
    private void clickWindow(int idx, int level) {
        if (DriveState.locked() && level > 1) {
            showToast("行驶中已锁定四档，请用「关」或「通风」");
            return;
        }
        int code;
        String label;
        if (level == 0) {
            code = CarBus.winCloseCode(this);
            label = "关闭";
        } else if (level == 1) {
            code = CarBus.winVentCode(this);
            label = "留缝";
        } else if (level == 2) {
            code = CarBus.winHalfCode(this);
            label = "半开";
        } else {
            code = CarBus.winOpenCode(this);
            label = "全开";
        }
        final String[] names = {"左前窗", "右前窗", "左后窗", "右后窗"};
        Events.tap("Car", "winLevel", "index=" + idx + " code=" + code + " label=" + label);
        writeCar(CarBus.windowActionKey(), "[" + idx + "," + code + "]", names[idx] + " → " + label);
    }

    private void closeAllWindows() {
        Events.tap("Car", "closeAll", "");
        showToast("正在发送「全部关窗」…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int ok = CarBus.closeAllWindows(HomeActivity.this);
                Events.log("Car", "closeAll", "ok=" + ok + "/4");
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        showToast(ok == 4 ? "全部关窗已发送 · 回读中" : "全部关窗发送 " + ok + "/4");
                        if (carQuick != null) carQuick.refresh();
                        if (carCenter != null) carCenter.refresh();
                    }
                });
            }
        }, "car-closeAll").start();
    }

    private void writeCar(final String key, final String value, final String label) {
        showToast("正在发送「" + label + "」…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final CarBus.WriteResult r = CarBus.write(HomeActivity.this, key, value);
                Events.log("Car", "write", "key=" + key + " value=" + value + " ret=" + r.ret + " ok=" + r.ok);
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        showToast(r.ok ? "已发送「" + label + "」· 回读中" : "发送失败：" + label);
                        if (carQuick != null) carQuick.refresh();
                        if (carCenter != null) carCenter.refresh();
                    }
                });
            }
        }, "car-write").start();
    }

    // ======================= 场景 =======================
    private void runScene(final String id) {
        Scenes.run(this, new Scenes.Host() {
            @Override
            public void openMap() {
                HomeActivity.this.openMap();
            }

            @Override
            public void mediaPause() {
                try {
                    MediaState st = hub == null ? null : hub.getState();
                    if (st != null && st.isPlaying()) hub.playPause();
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void applyThemeFamily(int family) {
                Prefs.setThemeFamily(HomeActivity.this, family);
                applyTheme();
            }

            @Override
            public void toast(String msg) {
                showToast(msg);
            }
        }, id);
        if (sceneStrip != null) sceneStrip.setActive(id);
        if (scenePanel != null) scenePanel.setActive(id);
        if (carQuick != null) carQuick.refresh();
    }

    // ======================= 二级页 =======================
    private boolean closeOverlays() {
        boolean any = false;
        if (carCenter != null && carCenter.getVisibility() == View.VISIBLE) {
            carCenter.stopPolling();
            carCenter.setVisibility(View.GONE);
            any = true;
        }
        if (appDrawer != null && appDrawer.isOpen()) {
            appDrawer.close();
            any = true;
        }
        if (scenePanel != null && scenePanel.getVisibility() == View.VISIBLE) {
            scenePanel.setVisibility(View.GONE);
            any = true;
        }
        if (diagView != null && diagView.getVisibility() == View.VISIBLE) {
            diagView.setVisibility(View.GONE);
            any = true;
        }
        if (any) setDockActive("home");
        return any;
    }

    private void setDockActive(String key) {
        dockActive = key;
        if (dock != null) dock.setActive(key);
    }

    private void openCarCenter() {
        closeOverlays();
        Events.tap("Home", "openCarCenter", "");
        if (carCenter != null) {
            carCenter.setVisibility(View.VISIBLE);
            carCenter.startPolling();
            carCenter.refresh();
        }
        setDockActive("car");
    }

    private void openApps() {
        closeOverlays();
        Events.tap("Apps", "openDrawer", "");
        loadApps();
        if (appDrawer != null) appDrawer.open();
        setDockActive("apps");
    }

    private void openScenes() {
        closeOverlays();
        Events.tap("Home", "openScenes", "");
        if (scenePanel != null) {
            scenePanel.setVisibility(View.VISIBLE);
            scenePanel.setActive(Scenes.lastId());
            scenePanel.setDayNightText(Prefs.themeMode(this) == 0 ? "自动" : (Prefs.themeMode(this) == 2 ? "日间" : "夜间"));
        }
        setDockActive("scenes");
    }

    private void openDiag() {
        closeOverlays();
        Events.tap("Home", "openDiag", "");
        if (diagView != null) {
            diagView.setVisibility(View.VISIBLE);
            diagView.refresh();
        }
        setDockActive("diag");
    }

    private void openSettings() {
        Events.tap("Home", "openSettings", "");
        try {
            startActivity(new Intent(this, SettingsActivity.class));
        } catch (Throwable t) {
            LogX.e("Home", "open settings failed", t);
            showToast("无法打开设置");
        }
    }

    private void openSystemSettings() {
        Events.tap("Dock", "openSystemSettings", "");
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            LogX.e("Home", "open system settings failed", t);
            showToast("无法打开系统设置");
        }
    }

    // ======================= 应用抽屉 =======================
    private void loadApps() {
        List<AppDrawerView.Entry> list = new ArrayList<>();
        try {
            PackageManager pm = getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN);
            q.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(q, 0);
            Set<String> seen = new HashSet<>();
            if (ris != null) {
                for (ResolveInfo ri : ris) {
                    if (ri == null || ri.activityInfo == null) continue;
                    ActivityInfo ai = ri.activityInfo;
                    String pkg = ai.packageName;
                    String cls = ai.name;
                    if (pkg == null || cls == null) continue;
                    if (getPackageName().equals(pkg)) continue;
                    if (!ai.exported) continue;
                    if (!seen.add(pkg + "/" + cls)) continue;
                    AppDrawerView.Entry e = new AppDrawerView.Entry();
                    e.pkg = pkg;
                    e.activity = cls;
                    CharSequence label = null;
                    try {
                        label = ri.loadLabel(pm);
                    } catch (Throwable ignored) {
                    }
                    e.label = (label == null || label.length() == 0) ? cls : label.toString();
                    try {
                        e.icon = ri.loadIcon(pm);
                    } catch (Throwable ignored) {
                    }
                    e.category = AppDrawerView.classify(pkg, e.label);
                    list.add(e);
                }
            }
            Collections.sort(list, new Comparator<AppDrawerView.Entry>() {
                @Override
                public int compare(AppDrawerView.Entry a, AppDrawerView.Entry b) {
                    return a.label.compareToIgnoreCase(b.label);
                }
            });
        } catch (Throwable t) {
            LogX.e("Apps", "loadApps failed", t);
        }
        LogX.i("Apps", "launcher entries=" + list.size());
        if (appDrawer != null) appDrawer.setEntries(list);
    }

    private void launchApp(AppDrawerView.Entry e) {
        Events.log("Apps", "launch", "label=" + e.label + " pkg=" + e.pkg + " cls=" + e.activity);
        closeOverlays();
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            i.setClassName(e.pkg, e.activity);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
            LogX.i("Apps", "launch " + e.pkg + "/" + e.activity);
        } catch (Throwable t) {
            LogX.e("Apps", "launch failed " + e.pkg + "/" + e.activity, t);
            showToast("无法打开 " + e.label);
        }
    }

    // ======================= 打开外部应用 =======================
    @Override
    public Activity activity() {
        return this;
    }

    @Override
    public void openMap() {
        openMapNow();
    }

    private void openMapNow() {
        LogX.i("Home", "openMap " + SystemHome.describe(this));
        Events.tap("Map", "openMap", SystemHome.describe(this) + " layout=" + builtLayout);
        mapOpenAt = SystemClock.elapsedRealtime();
        Diag.Step os = Diag.step("openmap", "打开高德地图");
        os.state = Diag.RUNNING;
        os.detail = "已请求启动 MapMainActivity，" + SystemHome.describe(this);
        mapTry = 0;
        ui.removeCallbacks(mapWatch);
        if (startMap(0)) {
            ui.postDelayed(mapWatch, MAP_WATCH_MS);
            return;
        }
        try {
            Intent b = new Intent("com.gwm.intent.Action.WidgetClick");
            b.setPackage(MAP_PKG);
            b.putExtra("WidgetRoute", 5);
            b.putExtra("WidgetType", 5);
            b.putExtra("WidgetEvent", true);
            sendBroadcast(b);
            LogX.i("Home", "sent WidgetClick broadcast");
            return;
        } catch (Throwable t) {
            LogX.w("Home", "send WidgetClick failed: " + Diag.safeText(t));
        }
        if (startMap(1)) return;
        showToast("未能打开高德地图");
    }

    /** strategy 0=MapMainActivity 组件；1=启动器 intent（MAIN/LAUNCHER）。 */
    private boolean startMap(int strategy) {
        int ht = SystemHome.current(this);
        int flags = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP;
        if (ht == SystemHome.MAP || ht == 5) flags |= Intent.FLAG_ACTIVITY_TASK_ON_HOME;
        try {
            Intent i;
            if (strategy == 1) {
                i = getPackageManager().getLaunchIntentForPackage(MAP_PKG);
                if (i == null) {
                    LogX.w("Home", "startMap strategy=1: no launch intent for " + MAP_PKG);
                    return false;
                }
                i.addFlags(flags);
            } else {
                i = new Intent();
                i.setComponent(new ComponentName(MAP_PKG, MAP_MAIN));
                i.addFlags(flags);
            }
            try {
                android.app.ActivityOptions opts = android.app.ActivityOptions.makeBasic();
                opts.setLaunchDisplayId(0);
                startActivity(i, opts.toBundle());
            } catch (Throwable t) {
                LogX.w("Home", "start with options failed: " + Diag.safeText(t));
                startActivity(i);
            }
            LogX.i("Home", "start MapMainActivity strategy=" + strategy + " flags=0x" + Integer.toHexString(flags) + " display=0");
            return true;
        } catch (Throwable t) {
            LogX.w("Home", "start MapMainActivity strategy=" + strategy + " failed: " + Diag.safeText(t));
            return false;
        }
    }

    private void openPlayer() {
        LogX.i("Home", "openPlayer");
        Events.tap("Media", "openPlayer", stateDetail());
        try {
            String ap = hub == null ? "" : hub.activePackage();
            if (ap != null && !ap.isEmpty()) {
                Intent ti = getPackageManager().getLaunchIntentForPackage(ap);
                if (ti != null) {
                    ti.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(ti);
                    return;
                }
            }
        } catch (Throwable t) {
            LogX.w("Home", "launch third player failed: " + Diag.safeText(t));
        }
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(UNION_PKG, PLAYER_CARD));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        } catch (Throwable t) {
            LogX.w("Home", "start PlayerCardActivity failed: " + Diag.safeText(t));
        }
        try {
            Intent li = getPackageManager().getLaunchIntentForPackage(UNION_PKG);
            if (li != null) {
                li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(li);
                return;
            }
        } catch (Throwable t) {
            LogX.w("Home", "launch union failed: " + Diag.safeText(t));
        }
        showToast("未能打开多媒体播放器");
    }

    private String stateDetail() {
        try {
            MediaState st = hub == null ? null : hub.getState();
            if (st == null) return "state=null";
            return "hasMedia=" + st.hasMedia + " playing=" + st.isPlaying() + " title=" + st.title
                    + " artist=" + st.artist + " pkg=" + st.pkg + " pos=" + st.currentPositionMs() + "/" + st.durationMs;
        } catch (Throwable t) {
            return "stateErr=" + Diag.safeText(t);
        }
    }

    // ======================= 默认桌面 / home_type =======================
    private void logHomeType(String where) {
        int ht = SystemHome.current(this);
        LogX.i("Home", where + " " + SystemHome.describe(this));
        Diag.Step s = Diag.step("home_type", "系统桌面风格（home_type）");
        s.state = Diag.OK;
        s.detail = SystemHome.describe(this);
    }

    private void refreshDefaultState() {
        boolean now = queryDefaultHome();
        if (!defaultInited || now != isDefaultHome) {
            defaultInited = true;
            isDefaultHome = now;
            LogX.i("Home", "isDefaultHome=" + isDefaultHome);
        }
    }

    @SuppressWarnings("deprecation")
    private boolean queryDefaultHome() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    return rm.isRoleHeld(RoleManager.ROLE_HOME);
                }
            }
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
        } catch (Throwable t) {
            LogX.w("Home", "queryDefaultHome failed: " + Diag.safeText(t));
            return false;
        }
    }
}
