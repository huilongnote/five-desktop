package com.five.carhome;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.five.carhome.core.CarBus;
import com.five.carhome.core.CarInfo;
import com.five.carhome.core.Diag;
import com.five.carhome.core.DriveState;
import com.five.carhome.core.Events;
import com.five.carhome.core.Exporter;
import com.five.carhome.core.LogX;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Prefs;
import com.five.carhome.core.SystemHome;
import com.five.carhome.core.Theme;
import com.five.carhome.core.Ui;
import com.five.carhome.media.SessionMedia;
import com.five.carhome.view.LogoView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** P09 设置中心：左分类导航 + 右实时预览 + 设置列表（桌面布局 / 外观主题 / 车辆信息 / 驾驶与安全 / 关于与反馈）。 */
public final class SettingsActivity extends Activity {
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final int REQ_EXPORT = 4401;
    private static final int TAB_CAR_INFO = 2;
    private static final int CAR_INFO_INTERVAL_MS = 3000;

    private static final String FEEDBACK_EMAIL = "1484411586@qq.com";
    private static final String[] TABS = {"桌面布局", "外观主题", "车辆信息", "驾驶与安全", "关于与反馈"};
    private static final int[] TAB_ICONS = {R.drawable.ic_layer, R.drawable.ic_palette, R.drawable.ic_car, R.drawable.ic_shield, R.drawable.ic_info};

    private final Handler h = new Handler(Looper.getMainLooper());
    private Palette p;
    private int tab = 0;
    private LinearLayout navBox, listBox;
    private TextView previewTitle, previewDesc;
    private LinearLayout previewMini;
    private final List<TextView> carInfoValueTvs = new ArrayList<>();
    private TextView notifDesc, notifPill;
    private TextView carInfoStatusTv;
    private boolean carInfoVisible = false;
    private boolean carInfoReading = false;
    private boolean resumed = false;
    private String carInfoCopyText = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            Window w = getWindow();
            w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            w.setStatusBarColor(0x00000000);
            w.setNavigationBarColor(0x00000000);
        } catch (Throwable ignored) {
        }
        if (savedInstanceState != null) {
            tab = Math.max(0, Math.min(TABS.length - 1, savedInstanceState.getInt("tab", 0)));
        }
        p = Palette.get(this);
        buildUi();
        selectTab(tab);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        refreshNotifRow();
        if (tab == TAB_CAR_INFO && carInfoStatusTv != null) {
            carInfoVisible = true;
            readCarInfo(false);
            h.removeCallbacks(carInfoTick);
            h.postDelayed(carInfoTick, CAR_INFO_INTERVAL_MS);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        carInfoVisible = false;
        h.removeCallbacks(carInfoTick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        h.removeCallbacksAndMessages(null);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(p.bg);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.p(32), Ui.p(24), Ui.p(32), Ui.p(24));
        root.addView(col, new FrameLayout.LayoutParams(MATCH, MATCH));

        // 顶栏
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(head, new LinearLayout.LayoutParams(MATCH, Ui.p(88)));
        LinearLayout back = new LinearLayout(this);
        back.setOrientation(LinearLayout.HORIZONTAL);
        back.setGravity(Gravity.CENTER);
        ImageView bic = Ui.icon(this, R.drawable.ic_back, p.txt, 24);
        back.addView(bic);
        TextView btv = Ui.tv(this, "返回桌面", 21, p.txt, 0);
        LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        btlp.leftMargin = Ui.p(10);
        back.addView(btv, btlp);
        back.setBackground(Ui.roundStroke(p.surface, Ui.p(p.rCtl), p.line, 1f));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        head.addView(back, new LinearLayout.LayoutParams(Ui.p(150), Ui.p(72)));
        TextView title = Ui.tv(this, "设置", 32, p.txt, 2);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(WRAP, WRAP);
        tlp.leftMargin = Ui.p(18);
        head.addView(title, tlp);
        TextView sub = Ui.tv(this, "five 桌面 v" + versionName(), 19, p.txt2, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(WRAP, WRAP);
        slp.leftMargin = Ui.p(18);
        head.addView(sub, slp);

        // 主体
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        col.addView(body, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        navBox = new LinearLayout(this);
        navBox.setOrientation(LinearLayout.VERTICAL);
        navBox.setPadding(Ui.p(16), Ui.p(16), Ui.p(16), Ui.p(16));
        navBox.setBackground(Ui.card(p, Ui.p(p.rCard)));
        body.addView(navBox, new LinearLayout.LayoutParams(Ui.p(340), MATCH));
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.p(20), 0, Ui.p(20), 0);
            ImageView ic = Ui.icon(this, TAB_ICONS[i], p.txt2, 26);
            row.addView(ic);
            TextView tv = Ui.tv(this, TABS[i], 22, p.txt2, 0);
            LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(WRAP, WRAP);
            tlp2.leftMargin = Ui.p(14);
            row.addView(tv, tlp2);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    selectTab(idx);
                }
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, Ui.p(88));
            if (i > 0) rlp.topMargin = Ui.p(8);
            navBox.addView(row, rlp);
        }

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        mlp.leftMargin = Ui.p(16);
        body.addView(main, mlp);

        // 预览
        LinearLayout preview = new LinearLayout(this);
        preview.setOrientation(LinearLayout.HORIZONTAL);
        preview.setGravity(Gravity.CENTER_VERTICAL);
        preview.setPadding(Ui.p(24), Ui.p(18), Ui.p(24), Ui.p(18));
        preview.setBackground(Ui.card(p, Ui.p(p.rCard)));
        main.addView(preview, new LinearLayout.LayoutParams(MATCH, Ui.p(220)));

        previewMini = new LinearLayout(this);
        previewMini.setOrientation(LinearLayout.HORIZONTAL);
        previewMini.setPadding(Ui.p(10), Ui.p(10), Ui.p(10), Ui.p(10));
        previewMini.setBackground(Ui.roundStroke(p.bg2, Ui.p(12), p.line2, 1f));
        preview.addView(previewMini, new LinearLayout.LayoutParams(Ui.p(420), Ui.p(184)));
        View mMap = new View(this);
        mMap.setBackground(Ui.roundStroke(p.mapBg, Ui.p(8), p.line, 1f));
        previewMini.addView(mMap, new LinearLayout.LayoutParams(0, MATCH, 1.8f));
        LinearLayout mCol = new LinearLayout(this);
        mCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mclp = new LinearLayout.LayoutParams(0, MATCH, 1f);
        mclp.leftMargin = Ui.p(8);
        previewMini.addView(mCol, mclp);
        for (int i = 0; i < 3; i++) {
            View c = new View(this);
            c.setBackground(Ui.roundStroke(p.surface2, Ui.p(8), p.line, 1f));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(MATCH, 0, i == 2 ? 1.4f : 1f);
            if (i > 0) clp.topMargin = Ui.p(8);
            mCol.addView(c, clp);
        }
        LinearLayout pInfo = new LinearLayout(this);
        pInfo.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams pilp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        pilp.leftMargin = Ui.p(24);
        preview.addView(pInfo, pilp);
        previewTitle = Ui.tv(this, "", 22, p.txt, 2);
        pInfo.addView(previewTitle);
        previewDesc = Ui.tv(this, "", 18, p.txt2, 0);
        previewDesc.setSingleLine(false);
        previewDesc.setEllipsize(null);
        previewDesc.setLineSpacing(Ui.p(6), 1f);
        LinearLayout.LayoutParams pdlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        pdlp.topMargin = Ui.p(8);
        pInfo.addView(previewDesc, pdlp);

        // 列表
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackground(Ui.card(p, Ui.p(p.rCard)));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        svlp.topMargin = Ui.p(16);
        main.addView(sv, svlp);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(Ui.p(24), Ui.p(8), Ui.p(24), Ui.p(16));
        sv.addView(listBox, new FrameLayout.LayoutParams(MATCH, WRAP));

        setContentView(root);
    }

    private void selectTab(int idx) {
        tab = idx;
        h.removeCallbacks(carInfoTick);
        carInfoVisible = false;
        carInfoStatusTv = null;
        notifDesc = null;
        notifPill = null;
        for (int i = 0; i < navBox.getChildCount(); i++) {
            LinearLayout row = (LinearLayout) navBox.getChildAt(i);
            boolean on = i == idx;
            row.setBackground(Ui.round(on ? p.accSoft : 0x00000000, Ui.p(p.rCtl)));
            ((ImageView) row.getChildAt(0)).setColorFilter(on ? p.acc : p.txt2);
            TextView tv = (TextView) row.getChildAt(1);
            tv.setTextColor(on ? p.acc : p.txt2);
            tv.setTypeface(Ui.tf(on ? 2 : 0));
        }
        updatePreview();
        listBox.removeAllViews();
        if (idx == 0) buildLayoutTab();
        else if (idx == 1) buildThemeTab();
        else if (idx == TAB_CAR_INFO) buildCarInfoTab();
        else if (idx == 3) buildSafetyTab();
        else buildAboutTab();
    }

    private void updatePreview() {
        if (tab == TAB_CAR_INFO) {
            previewTitle.setText("车辆信息 · 实时读取");
            previewDesc.setText("一张卡片一页显示能读到的全部车况信息（" + CarInfo.ITEMS.length
                    + " 项），每 3 秒自动刷新。\n读不到的项显示 —；点「刷新」立即重读，点「分享」把全部车辆信息分享出去。");
            return;
        }
        if (tab == 3) {
            previewTitle.setText("驾驶与安全");
            previewDesc.setText("行车锁在行驶中自动限制车窗操作并隐藏视频类应用；车牌尾号用于限行提醒。");
            return;
        }
        if (tab == 4) {
            previewTitle.setText("关于与反馈");
            previewDesc.setText("five 桌面 v" + versionName() + " · 遇到 Bug 或有意见建议，欢迎通过微信或邮箱联系我。");
            return;
        }
        previewTitle.setText(Prefs.uiLayoutName(Prefs.uiLayout(this)) + " · " + Theme.familyName(Prefs.themeFamily(this))
                + (p.dark ? " · 夜间" : " · 日间"));
        previewDesc.setText("在这里调整桌面布局、主题配色和显示模式，改完立即生效，桌面同步更新。");
    }

    // ======================= 通用行 =======================
    private LinearLayout row(String label, String desc) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, Ui.p(12), 0, Ui.p(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        listBox.addView(r, lp);
        TextView l = Ui.tv(this, label, 22, p.txt, 1);
        r.addView(l, new LinearLayout.LayoutParams(Ui.p(320), WRAP));
        TextView d = Ui.tv(this, desc, 18, p.txt3, 0);
        d.setSingleLine(false);
        d.setEllipsize(null);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        r.addView(d, dlp);
        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        pills.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(pills, new LinearLayout.LayoutParams(WRAP, WRAP));
        return r;
    }

    private LinearLayout pillsOf(LinearLayout row) {
        return (LinearLayout) row.getChildAt(2);
    }

    private TextView pill(String text, boolean on, View.OnClickListener l) {
        TextView t = Ui.tv(this, text, 19, on ? p.accInk : p.txt2, on ? 2 : 0);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.p(20), 0, Ui.p(20), 0);
        t.setBackground(Ui.roundStroke(on ? p.acc : p.surface2, Ui.p(12), on ? p.acc : p.line, 1f));
        t.setOnClickListener(l);
        return t;
    }

    private void addPill(LinearLayout pills, TextView pill) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, Ui.p(60));
        if (pills.getChildCount() > 0) lp.leftMargin = Ui.p(10);
        pills.addView(pill, lp);
    }

    private TextView switchView(boolean on, View.OnClickListener l) {
        TextView t = Ui.tv(this, on ? "开" : "关", 19, on ? p.accInk : p.txt2, 1);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(on ? p.acc : p.surface3, Ui.p(999)));
        t.setOnClickListener(l);
        return t;
    }

    private void addSwitch(LinearLayout row, TextView sw) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.p(104), Ui.p(56));
        lp.leftMargin = Ui.p(10);
        ((LinearLayout) row.getChildAt(2)).addView(sw, lp);
    }

    private void divider() {
        View v = new View(this);
        v.setBackgroundColor(p.line);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, Ui.p(1));
        listBox.addView(v, lp);
    }

    // ======================= Tab 0 桌面布局 =======================
    private void buildLayoutTab() {
        final String[] names = {"宽版 4:2", "竖版 2:3", "全屏", "半屏 2:2", "横条 2:1"};
        LinearLayout r1 = row("桌面界面布局", "选一种顺眼的布局，切换后立即生效");
        for (int i = 0; i < names.length; i++) {
            final int v = i + 1;
            addPill(pillsOf(r1), pill(names[i], Prefs.uiLayout(this) == v, new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    Events.tap("Settings", "uiLayout", "to=" + v);
                    Prefs.setUiLayout(SettingsActivity.this, v);
                    LogX.i("Settings", "uiLayout=" + v + " (" + Prefs.uiLayoutName(v) + ")");
                    selectTab(0);
                }
            }));
        }
    }

    // ======================= Tab 1 外观主题 =======================
    private void buildThemeTab() {
        LinearLayout r1 = row("主题家族", "7 套主题，每套都有日间和夜间两种配色");
        for (int i = 0; i < Theme.FAMILY_COUNT; i++) {
            final int f = i;
            addPill(pillsOf(r1), pill(Theme.FAMILY_NAMES[i], Prefs.themeFamily(this) == f, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Events.tap("Settings", "themeFamily", "to=" + f);
                    Prefs.setThemeFamily(SettingsActivity.this, f);
                    recreate();
                }
            }));
        }
        divider();

        final int mode = Prefs.themeMode(this);
        LinearLayout r2 = row("显示模式", "跟随系统会随大灯 / 环境光自动切换日夜");
        addPill(pillsOf(r2), pill("跟随系统", mode == 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setThemeMode(SettingsActivity.this, 0);
                recreate();
            }
        }));
        addPill(pillsOf(r2), pill("日间", mode == 2, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setThemeMode(SettingsActivity.this, 2);
                recreate();
            }
        }));
        addPill(pillsOf(r2), pill("夜间", mode == 1, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setThemeMode(SettingsActivity.this, 1);
                recreate();
            }
        }));
    }

    // ======================= Tab 3 驾驶与安全 =======================
    private void buildSafetyTab() {
        LinearLayout r1 = row("行车锁", "D/R 挡或车速超过 3km/h 时，车窗只保留「关闭 / 通风」，并隐藏视频类应用");
        addSwitch(r1, switchView(Prefs.drivingLock(this), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setDrivingLock(SettingsActivity.this, !Prefs.drivingLock(SettingsActivity.this));
                selectTab(3);
            }
        }));
        divider();

        LinearLayout r3 = row("车牌尾号", "限行提醒：周一 1/6、周二 2/7、周三 3/8、周四 4/9、周五 5/0（留空 = 关闭）");
        final EditText et = new EditText(this);
        et.setText(Prefs.plateTail(this));
        et.setHint("如 4");
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setSingleLine(true);
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.p(20));
        et.setTextColor(p.txt);
        et.setHintTextColor(p.txt3);
        et.setBackground(Ui.roundStroke(p.surface2, Ui.p(12), p.line, 1f));
        et.setPadding(Ui.p(16), 0, Ui.p(16), 0);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(Ui.p(160), Ui.p(60));
        elp.leftMargin = Ui.p(10);
        pillsOf(r3).addView(et, elp);
        addPill(pillsOf(r3), pill("保存", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setPlateTail(SettingsActivity.this, et.getText().toString());
                Events.tap("Settings", "plateTail", Prefs.plateTail(SettingsActivity.this));
                toast("已保存车牌尾号：" + (Prefs.plateTail(SettingsActivity.this).isEmpty() ? "关闭" : Prefs.plateTail(SettingsActivity.this)));
                selectTab(3);
            }
        }));
    }

    // ======================= Tab 2 车辆信息 =======================
    private void buildCarInfoTab() {
        carInfoValueTvs.clear();

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.p(14), Ui.p(12), Ui.p(14), Ui.p(12));
        card.setBackground(Ui.roundStroke(p.surface2, Ui.p(p.rCard), p.line, 1f));
        listBox.addView(card, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(head, new LinearLayout.LayoutParams(MATCH, Ui.p(36)));
        head.addView(Ui.tv(this, "车辆信息", 20, p.txt, 2));
        carInfoStatusTv = Ui.tv(this, "正在读取…", 15, p.txt3, 0);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        stlp.leftMargin = Ui.p(12);
        head.addView(carInfoStatusTv, stlp);
        head.addView(cardPill("刷新", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Events.tap("Settings", "carInfoRefresh", "");
                readCarInfo(true);
            }
        }), cardPillLp(false));
        head.addView(cardPill("分享", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareCarInfo();
            }
        }), cardPillLp(true));

        int n = CarInfo.ITEMS.length;
        int cols = 3;
        int rows = (n + cols - 1) / cols;
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(MATCH, WRAP);
        glp.topMargin = Ui.p(8);
        card.addView(grid, glp);
        for (int r = 0; r < rows; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(MATCH, Ui.p(34));
            if (r > 0) llp.topMargin = Ui.p(3);
            grid.addView(line, llp);
            for (int c = 0; c < cols; c++) {
                int idx = r * cols + c;
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, MATCH, 1f);
                if (c > 0) clp.leftMargin = Ui.p(8);
                if (idx >= n) {
                    line.addView(new View(this), clp);
                    continue;
                }
                CarInfo.Item it = CarInfo.ITEMS[idx];
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.HORIZONTAL);
                cell.setGravity(Gravity.CENTER_VERTICAL);
                cell.setPadding(Ui.p(8), 0, Ui.p(8), 0);
                cell.setBackground(Ui.round(p.surface, Ui.p(8)));
                cell.addView(Ui.tv(this, it.label, 14, p.txt3, 0));
                TextView v = Ui.tv(this, "—", 16, p.txt, 2);
                v.setGravity(Gravity.END);
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
                vlp.leftMargin = Ui.p(6);
                cell.addView(v, vlp);
                line.addView(cell, clp);
                carInfoValueTvs.add(v);
            }
        }

        carInfoVisible = true;
        readCarInfo(true);
        h.removeCallbacks(carInfoTick);
        h.postDelayed(carInfoTick, CAR_INFO_INTERVAL_MS);
    }

    private TextView cardPill(String text, boolean on, View.OnClickListener l) {
        TextView t = Ui.tv(this, text, 16, on ? p.accInk : p.txt2, on ? 2 : 0);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.p(16), 0, Ui.p(16), 0);
        t.setBackground(Ui.roundStroke(on ? p.acc : p.surface, Ui.p(10), on ? p.acc : p.line, 1f));
        t.setOnClickListener(l);
        return t;
    }

    private LinearLayout.LayoutParams cardPillLp(boolean margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, Ui.p(34));
        if (margin) lp.leftMargin = Ui.p(8);
        return lp;
    }

    private final Runnable carInfoTick = new Runnable() {
        @Override
        public void run() {
            if (!resumed || !carInfoVisible || tab != TAB_CAR_INFO) return;
            readCarInfo(false);
            h.postDelayed(this, CAR_INFO_INTERVAL_MS);
        }
    };

    private void readCarInfo(final boolean manual) {
        if (carInfoReading) return;
        carInfoReading = true;
        if (manual && carInfoStatusTv != null) carInfoStatusTv.setText("正在读取…");
        final android.content.Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String[] vals = null;
                String err = null;
                try {
                    vals = CarInfo.readAll(app);
                } catch (Throwable t) {
                    err = Diag.safeText(t);
                    LogX.e("CarInfo", "read failed", t);
                }
                final String[] fv = vals;
                final String fe = err;
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        carInfoReading = false;
                        if (fv == null) {
                            if (carInfoStatusTv != null) carInfoStatusTv.setText("读取失败：" + fe);
                            return;
                        }
                        applyCarInfo(fv);
                    }
                });
            }
        }, "five-carinfo").start();
    }

    private void applyCarInfo(String[] vals) {
        int ok = 0;
        StringBuilder copy = new StringBuilder();
        for (int i = 0; i < CarInfo.ITEMS.length && i < vals.length; i++) {
            CarInfo.Item it = CarInfo.ITEMS[i];
            String raw = vals[i];
            String f = CarInfo.format(it, raw);
            String rt = CarInfo.rawText(raw);
            boolean missing = "—".equals(f);
            if (!missing) ok++;
            if (i < carInfoValueTvs.size()) {
                TextView v = carInfoValueTvs.get(i);
                if (missing && !"null".equals(rt) && !"(空)".equals(rt)) {
                    v.setText(rt);
                    v.setTextColor(p.txt3);
                } else {
                    v.setText(f);
                    v.setTextColor(missing ? p.txt3 : p.txt);
                }
            }
            copy.append(it.label).append(" = ").append(f).append("  [").append(it.key).append("=")
                    .append(rt).append("]\n");
        }
        carInfoCopyText = copy.toString();
        if (carInfoStatusTv != null) {
            carInfoStatusTv.setText("已读取 " + ok + "/" + CarInfo.ITEMS.length + " 项 · "
                    + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()));
        }
    }

    private void shareCarInfo() {
        if (carInfoCopyText.isEmpty()) {
            toast("还没有读取到数据");
            return;
        }
        shareText("five 桌面车辆信息", carInfoCopyText);
    }

    private void shareText(String subject, String text) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, subject);
            i.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(i, subject));
        } catch (Throwable t) {
            toast("没有可用的分享应用");
        }
    }

    // ======================= Tab 4 关于与反馈 =======================
    private void buildAboutTab() {
        LinearLayout r0 = row("反馈与建议", "遇到 Bug 或有意见建议，欢迎加微信或发邮件联系我");
        addPill(pillsOf(r0), pill("分享邮箱", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Events.tap("Settings", "shareEmail", "");
                shareText("five 桌面反馈邮箱", "反馈邮箱：" + FEEDBACK_EMAIL);
            }
        }));

        LinearLayout fb = new LinearLayout(this);
        fb.setOrientation(LinearLayout.HORIZONTAL);
        fb.setGravity(Gravity.CENTER_VERTICAL);
        fb.setPadding(Ui.p(20), Ui.p(16), Ui.p(20), Ui.p(16));
        fb.setBackground(Ui.roundStroke(p.surface2, Ui.p(p.rCard), p.line, 1f));
        LinearLayout.LayoutParams fblp = new LinearLayout.LayoutParams(MATCH, WRAP);
        fblp.topMargin = Ui.p(8);
        listBox.addView(fb, fblp);

        FrameLayout qrBox = new FrameLayout(this);
        qrBox.setBackground(Ui.round(0xFFFFFFFF, Ui.p(14)));
        ImageView qr = new ImageView(this);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setImageResource(R.drawable.wechat_qr);
        qrBox.addView(qr, new FrameLayout.LayoutParams(MATCH, MATCH));
        fb.addView(qrBox, new LinearLayout.LayoutParams(Ui.p(240), Ui.p(240)));

        LinearLayout fcol = new LinearLayout(this);
        fcol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fclp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        fclp.leftMargin = Ui.p(24);
        fb.addView(fcol, fclp);
        fcol.addView(Ui.tv(this, "微信：扫左侧二维码添加（Five）", 22, p.txt, 1));
        TextView t2 = Ui.tv(this, "邮箱：" + FEEDBACK_EMAIL, 22, p.txt, 1);
        LinearLayout.LayoutParams t2lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        t2lp.topMargin = Ui.p(14);
        fcol.addView(t2, t2lp);
        TextView t3 = Ui.tv(this, "反馈时如果能附上「一键全量导出」的日志文件，定位会快很多。", 18, p.txt3, 0);
        t3.setSingleLine(false);
        t3.setEllipsize(null);
        LinearLayout.LayoutParams t3lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        t3lp.topMargin = Ui.p(14);
        fcol.addView(t3, t3lp);
        divider();

        LinearLayout rMusic = row("第三方音乐控制", notifText(SessionMedia.isConnected() || SessionMedia.isNotificationAccessGranted(this)));
        notifDesc = (TextView) rMusic.getChildAt(1);
        notifPill = pill(notifOn() ? "已开启" : "去开启", notifOn(), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Events.tap("Settings", "notifAccess", "");
                openNotificationAccess();
            }
        });
        addPill(pillsOf(rMusic), notifPill);
        divider();

        LinearLayout r1 = row("一键全量导出", "把设备信息 / 事件记录 / 自检结果 / 运行日志打包成一个文本文件，方便发给我排查");
        addPill(pillsOf(r1), pill("导出全部信息", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Events.tap("Settings", "export", "");
                Exporter.start(SettingsActivity.this, REQ_EXPORT);
            }
        }));
        divider();

        LinearLayout about = new LinearLayout(this);
        about.setOrientation(LinearLayout.HORIZONTAL);
        about.setGravity(Gravity.CENTER_VERTICAL);
        about.setPadding(0, Ui.p(18), 0, Ui.p(10));
        listBox.addView(about, new LinearLayout.LayoutParams(MATCH, WRAP));
        LogoView logo = new LogoView(this);
        logo.setPalette(p);
        int lw = Ui.p(340);
        about.addView(logo, new LinearLayout.LayoutParams(lw, Math.round(lw * 160f / 560f)));
        LinearLayout acol = new LinearLayout(this);
        acol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams aclp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        aclp.leftMargin = Ui.p(24);
        about.addView(acol, aclp);
        acol.addView(Ui.tv(this, "five 桌面 v" + versionName(), 22, p.txt, 1));
        TextView ad = Ui.tv(this, "为长城车机定制的第三方桌面 · 五 · 山河", 18, p.txt3, 0);
        ad.setSingleLine(false);
        ad.setEllipsize(null);
        LinearLayout.LayoutParams adlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        adlp.topMargin = Ui.p(8);
        acol.addView(ad, adlp);
    }

    private boolean notifOn() {
        return SessionMedia.isConnected() || SessionMedia.isNotificationAccessGranted(this);
    }

    private String notifText(boolean on) {
        return "网易云、蓝牙音乐等原厂协议 App 自动接入；QQ 音乐等其它 App 需开启系统「通知使用权」（当前："
                + (on ? "已开启" : "未开启") + "）";
    }

    private void refreshNotifRow() {
        if (notifDesc == null || notifPill == null) return;
        boolean on = notifOn();
        notifDesc.setText(notifText(on));
        notifPill.setText(on ? "已开启" : "去开启");
        notifPill.setTextColor(on ? p.accInk : p.txt2);
        notifPill.setTypeface(Ui.tf(on ? 2 : 0));
        notifPill.setBackground(Ui.roundStroke(on ? p.acc : p.surface2, Ui.p(12), on ? p.acc : p.line, 1f));
    }

    private void openNotificationAccess() {
        try {
            Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return;
        } catch (Throwable t) {
            LogX.w("Settings", "open notif access failed: " + Diag.safeText(t));
        }
        try {
            Intent i = new Intent(Settings.ACTION_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            LogX.w("Settings", "open system settings failed: " + Diag.safeText(t));
            toast("未能打开系统设置，请手动到 系统设置 → 应用 → 特殊权限 → 通知使用权 开启");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT) {
            Exporter.onResult(this, resultCode, data, new Exporter.Callback() {
                @Override
                public void onDone(String msg) {
                    toast(msg);
                }
            });
        }
    }

    private String versionName() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName == null ? "?" : pi.versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private void toast(String msg) {
        try {
            android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }
}
