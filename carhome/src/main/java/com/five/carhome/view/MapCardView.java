package com.five.carhome.view;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.five.carhome.R;
import com.five.carhome.core.Diag;
import com.five.carhome.core.LogX;
import com.five.carhome.core.Palette;
import com.five.carhome.core.Prefs;
import com.five.carhome.core.Ui;
import com.five.carhome.map.MapPluginLoader;

import java.util.ArrayList;
import java.util.List;

/**
 * 地图卡片：承载高德插件视图（实时地图），并提供加载中/失败降级、自检探针（Surface/首帧）。
 * 地图就绪后点击卡片由本视图统一接管（不再交给高德 View 自己的点击：它发点击广播后会走
 * jumpLauncher → HOME，而本桌面就是默认 HOME，表现为“点了没反应”），直接启动高德地图页。
 */
public final class MapCardView extends FrameLayout {
    public interface Host {
        Activity activity();

        void openMap();
    }

    private static final String STEP_ATTACH = "attach";
    private static final String STEP_SURFACE = "surface";
    private static final String STEP_FRAME = "first_frame";
    private static final String STEP_KICK = "kick";
    private static final String T_ATTACH = "高德视图挂载到桌面";
    private static final String T_SURFACE = "TextureView Surface 就绪";
    private static final String T_FRAME = "收到首帧渲染回调";
    private static final String T_KICK = "兜底重挂渲染 Surface";
    private static final long KICK_INTERVAL = 300L;
    private static final int KICK_MAX_TICKS = 40; // 300ms × 40 = 12 秒

    private final Host host;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Palette p;

    private final FrameLayout mapHost;
    private final LinearLayout statusBox;
    private final ImageView statusIcon;
    private final TextView statusTitle;
    private final TextView statusSub;
    private final FrameLayout retryWrap;
    private final TextView cta;

    private String state = "idle"; // idle / loading / ok / failed
    private boolean loaded = false;
    private boolean surfaceGot = false;
    private boolean frameGot = false;
    private boolean timeoutReported = false;
    private boolean timeoutWarned = false;

    // 兜底重挂状态
    private View mapView;
    private boolean kickRunning = false;
    private int kickTicks = 0;
    private String lastKickLogged = "";

    // 铺满裁切：高德视图保持自然尺寸与设计比例，按较大缩放铺满卡片后居中，超出部分被卡片裁掉（不拉伸变形）
    private static final float FALLBACK_RATIO = 2.0f; // 4x2 设计比例兜底
    private float mapRatio = FALLBACK_RATIO;
    private int naturalW = 0;
    private int naturalH = 0;
    private String lastFitLogged = "";
    private String preferredClass = "";
    private float fallbackRatio = FALLBACK_RATIO;
    // 高德卡片自带的三个按钮（搜索 / 回家 / 去公司，WidgetAgileBallBottomView4x2）：点了没用，直接隐藏
    private View threeBtnBar;

    private final Runnable timeoutTask = new Runnable() {
        @Override
        public void run() {
            if (loaded && !frameGot && !timeoutWarned) {
                timeoutWarned = true;
                Diag.Step s = Diag.step(STEP_FRAME, T_FRAME);
                s.state = Diag.WARN;
                s.detail = "20 秒内未收到画面更新回调（可能渲染服务未连上或未在渲染，已尝试硬重挂）";
                LogX.w("Map", "first_frame timeout (20s): surfaceGot=" + surfaceGot + " serviceState=" + serviceDetail());
                // 硬重挂：复位 hasAddSurface 后重新 addSurface
                if (mapView != null && loaded) {
                    MapPluginLoader.KickResult kr = MapPluginLoader.kickSurface(mapView, true);
                    applyKickResult(kr, 0, true);
                    if (kr.status != MapPluginLoader.KICK_ADDED && kr.status != MapPluginLoader.KICK_ALREADY) {
                        // 硬重挂没成功（服务正好掉线/surface 未就绪等），再给一轮兜底重试
                        stopKick();
                        startKick();
                    }
                }
            }
        }
    };

    private final Runnable kickTask = new Runnable() {
        @Override
        public void run() {
            if (!kickRunning) return;
            if (!loaded || frameGot || !surfaceGot || mapView == null) {
                kickRunning = false;
                return;
            }
            kickTicks++;
            MapPluginLoader.KickResult kr = MapPluginLoader.kickSurface(mapView, false);
            applyKickResult(kr, kickTicks, false);
            if (kr.status == MapPluginLoader.KICK_ADDED || kr.status == MapPluginLoader.KICK_ALREADY) {
                kickRunning = false;
                return;
            }
            if (kr.status == MapPluginLoader.KICK_FAIL && kickTicks >= 3) {
                kickRunning = false;
                return;
            }
            if (kickTicks >= KICK_MAX_TICKS) {
                kickRunning = false;
                Diag.Step s = Diag.step(STEP_KICK, T_KICK);
                s.state = Diag.WARN;
                s.detail = "12 秒内未能完成兜底重挂：" + kr.detail;
                LogX.w("Map", "kick loop gave up after " + kickTicks + " tries: " + kr.detail);
                return;
            }
            h.postDelayed(this, KICK_INTERVAL);
        }
    };

    public MapCardView(Context context, Host host) {
        super(context);
        this.host = host;
        setClipToOutline(true);
        setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                host.openMap();
            }
        });

        mapHost = new FrameLayout(context);
        addView(mapHost, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        mapHost.addOnLayoutChangeListener(new OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                applyMapFit();
                enforceHideThreeButtons();
            }
        });
        mapHost.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                enforceHideThreeButtons();
            }
        });

        // 状态覆盖层（居中）
        statusBox = new LinearLayout(context);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        statusBox.setGravity(Gravity.CENTER_HORIZONTAL);
        statusIcon = new ImageView(context);
        statusIcon.setImageResource(R.drawable.ic_nav);
        statusBox.addView(statusIcon, new LinearLayout.LayoutParams(Ui.p(46), Ui.p(46)));
        statusTitle = Ui.tv(context, "地图加载中…", 26, 0xFFFFFFFF, 2);
        statusTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.p(14);
        statusBox.addView(statusTitle, tlp);
        statusSub = Ui.tv(context, "", 17, 0xFF9FB0C4, 0);
        statusSub.setSingleLine(false);
        statusSub.setMaxLines(5);
        statusSub.setGravity(Gravity.CENTER);
        statusSub.setLineSpacing(Ui.p(4), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.p(620), LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.p(8);
        statusBox.addView(statusSub, slp);

        retryWrap = new FrameLayout(context);
        TextView retryTv = Ui.tv(context, "重新加载地图", 17, 0xFFCFE0FF, 1);
        retryTv.setGravity(Gravity.CENTER);
        retryWrap.addView(retryTv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        retryWrap.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                LogX.i("Map", "user requested reload map");
                reload();
            }
        });
        Ui.press(retryWrap);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.p(200), Ui.p(44));
        rlp.topMargin = Ui.p(18);
        statusBox.addView(retryWrap, rlp);

        LayoutParams sbLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(statusBox, sbLp);

        // 右上角 CTA chip（不遮挡高德自带的下方引导层）
        cta = Ui.tv(context, "高德地图 ›", 17, 0xFFFFFFFF, 1);
        cta.setGravity(Gravity.CENTER);
        cta.setPadding(Ui.p(15), 0, Ui.p(15), 0);
        cta.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                host.openMap();
            }
        });
        Ui.press(cta);
        LayoutParams ctaLp = new LayoutParams(LayoutParams.WRAP_CONTENT, Ui.p(38), Gravity.TOP | Gravity.END);
        ctaLp.topMargin = Ui.p(16);
        ctaLp.rightMargin = Ui.p(16);
        addView(cta, ctaLp);

        state = "idle";
        showStatusUi();
    }

    public void applyPalette(Palette palette) {
        this.p = palette;
        float r = Ui.p(p.rCard);
        if ("failed".equals(state)) {
            setBackground(Ui.gradV(p.mapFallback0, p.mapFallback1, r));
        } else {
            GradientDrawable bg = Ui.roundStroke(p.mapBg, r, p.mapLine, 1f);
            setBackground(bg);
        }
        statusIcon.setColorFilter(p.acc);
        statusTitle.setTextColor(p.txt);
        statusSub.setTextColor(p.txt2);
        if (retryWrap.getChildCount() > 0 && retryWrap.getChildAt(0) instanceof TextView) {
            ((TextView) retryWrap.getChildAt(0)).setTextColor(p.accTxt);
        }
        retryWrap.setBackground(Ui.roundStroke(p.accSoft, Ui.p(22), p.accLine, 1f));
        cta.setTextColor(p.txt);
        cta.setBackground(Ui.roundStroke(p.chip, Ui.p(19), p.chipLine, 1f));
    }

    /** 开始加载（占位状态）。 */
    /** 按布局指定优先尝试的高德卡片类与兜底比例（4:2 -> 2.0；2:3 -> 0.667）。 */
    public void setDesign(String preferred, float fallback) {
        this.preferredClass = preferred == null ? "" : preferred;
        if (fallback > 0.3f && fallback < 4f) this.fallbackRatio = fallback;
        this.mapRatio = this.fallbackRatio;
    }

    public void startLoad() {
        h.removeCallbacks(timeoutTask);
        stopKick();
        mapView = null;
        threeBtnBar = null;
        lastKickLogged = "";
        naturalW = 0;
        naturalH = 0;
        if (p == null) p = Palette.DARK;
        state = "loading";
        loaded = false;
        surfaceGot = false;
        frameGot = false;
        timeoutReported = false;
        timeoutWarned = false;
        mapHost.removeAllViews();
        showLoading("地图加载中…", "正在加载高德地图卡片视图…");
        String preferred = Prefs.mapCandidate(getContext());
        if ((preferred == null || preferred.isEmpty()) && !preferredClass.isEmpty()) preferred = preferredClass;
        LogX.i("Map", "startLoad preferred=" + preferred);
        MapPluginLoader.load(host.activity(), preferred, new MapPluginLoader.Callback() {
            @Override
            public void onLoaded(View view, String className) {
                attachMap(view, className);
            }

            @Override
            public void onFailed(String reason) {
                showFailed(reason);
            }
        });
    }

    public void reload() {
        MapPluginLoader.stopStateProbe();
        h.removeCallbacks(timeoutTask);
        startLoad();
    }

    private void attachMap(View view, String className) {
        loaded = true;
        state = "ok";
        mapView = view;
        threeBtnBar = null;
        lastFitLogged = "";
        stopKick();
        Diag.step(STEP_ATTACH, T_ATTACH);
        Diag.step(STEP_SURFACE, T_SURFACE);
        Diag.step(STEP_FRAME, T_FRAME);

        mapRatio = measureDesignRatio(view);
        mapHost.removeAllViews();
        try {
            mapHost.addView(view, new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT,
                    LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        } catch (Throwable t) {
            LogX.e("Map", "addView failed", t);
            showFailed("地图视图挂载失败: " + Diag.safeText(t));
            return;
        }
        mapHost.post(new Runnable() {
            @Override
            public void run() {
                applyMapFit();
                enforceHideThreeButtons();
            }
        });

        List<TextureView> tvs = new ArrayList<>();
        collectTextureViews(view, tvs);
        Diag.ok(STEP_ATTACH, T_ATTACH, className + "，TextureView=" + tvs.size());
        LogX.i("Map", "attached " + className + ", textureViews=" + tvs.size());

        if (tvs.isEmpty()) {
            Diag.set(STEP_SURFACE, T_SURFACE, Diag.WARN, "视图树中未找到 TextureView，无法探测出图（仍可能会显示）");
        } else {
            for (TextureView tv : tvs) installProbe(tv);
        }

        showStatusUi();
        h.removeCallbacks(timeoutTask);
        h.postDelayed(timeoutTask, 20000);
    }

    private void installProbe(final TextureView tv) {
        final TextureView.SurfaceTextureListener orig = tv.getSurfaceTextureListener();
        if (orig == null) {
            Diag.set(STEP_SURFACE, T_SURFACE, Diag.WARN, "TextureView 没有自带 SurfaceTextureListener（可能延迟设置）");
            return;
        }
        tv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture st, int w, int h) {
                surfaceGot = true;
                Diag.ok(STEP_SURFACE, T_SURFACE, w + "x" + h);
                LogX.i("Map", "surface available " + w + "x" + h);
                try {
                    orig.onSurfaceTextureAvailable(st, w, h);
                } catch (Throwable t) {
                    LogX.e("Map", "orig.onSurfaceTextureAvailable threw", t);
                }
                // 高德视图此时已创建 mSurface 并调过一次 addSurface；若当时 mapReady=false 这次调用是空转，
                // 开始兜底重挂循环：等服务连接 → 置 mapReady=true → 再调 addSurface
                if (loaded && !frameGot) startKick();
            }

            @Override
            public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture st, int w, int h) {
                try {
                    orig.onSurfaceTextureSizeChanged(st, w, h);
                } catch (Throwable t) {
                    LogX.e("Map", "orig.onSurfaceTextureSizeChanged threw", t);
                }
            }

            @Override
            public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture st) {
                LogX.w("Map", "surface destroyed");
                boolean r = true;
                try {
                    r = orig.onSurfaceTextureDestroyed(st);
                } catch (Throwable t) {
                    LogX.e("Map", "orig.onSurfaceTextureDestroyed threw", t);
                }
                surfaceGot = false;
                stopKick();
                return r;
            }

            @Override
            public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture st) {
                if (!frameGot) {
                    frameGot = true;
                    h.removeCallbacks(timeoutTask);
                    stopKick();
                    Diag.ok(STEP_FRAME, T_FRAME, "已收到画面更新（" + tv.getWidth() + "x" + tv.getHeight()
                            + "），" + serviceDetail());
                    LogX.i("Map", "first frame received (onSurfaceTextureUpdated) " + tv.getWidth() + "x" + tv.getHeight());
                }
                try {
                    orig.onSurfaceTextureUpdated(st);
                } catch (Throwable t) {
                    LogX.e("Map", "orig.onSurfaceTextureUpdated threw", t);
                }
            }
        });
    }

    private static void collectTextureViews(View v, List<TextureView> out) {
        if (v instanceof TextureView) out.add((TextureView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectTextureViews(g.getChildAt(i), out);
            }
        }
    }

    /** 量一下高德视图的自然尺寸，推断它的设计比例；量不到时退回 2:1（4x2 设计比例）。 */
    private float measureDesignRatio(View view) {
        try {
            int spec = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            view.measure(spec, spec);
            int w = view.getMeasuredWidth();
            int h = view.getMeasuredHeight();
            LogX.i("Map", "natural measure " + w + "x" + h);
            if (w >= 240 && h >= 120 && w <= 3000 && h <= 3000) {
                float r = (float) w / (float) h;
                if (r >= 0.45f && r <= 3.2f) {
                    naturalW = w;
                    naturalH = h;
                    LogX.i("Map", "use design ratio " + r + " from " + w + "x" + h);
                    return r;
                }
            }
            naturalW = 0;
            naturalH = 0;
            LogX.i("Map", "natural measure unusable, use fallback ratio " + fallbackRatio);
        } catch (Throwable t) {
            naturalW = 0;
            naturalH = 0;
            LogX.w("Map", "natural measure failed: " + Diag.safeText(t));
        }
        return fallbackRatio;
    }

    /** 铺满裁切：保持高德视图自然尺寸与设计比例，取较大缩放铺满卡片，超出部分被卡片（圆角）裁掉。 */
    private void applyMapFit() {
        if (mapView == null) return;
        int cw = mapHost.getWidth();
        int ch = mapHost.getHeight();
        if (cw <= 0 || ch <= 0) return;
        if (naturalW < 240 || naturalH < 120) {
            fitInsideLegacy(cw, ch);
            return;
        }
        // 先把视图布局尺寸固定为自然尺寸（EXACT，避免被父容器 AT_MOST 压小），再整体等比放大铺满
        ViewGroup.LayoutParams lp = mapView.getLayoutParams();
        if (lp == null || lp.width != naturalW || lp.height != naturalH) {
            if (lp == null) {
                lp = new FrameLayout.LayoutParams(naturalW, naturalH, Gravity.CENTER);
            } else {
                lp.width = naturalW;
                lp.height = naturalH;
            }
            mapView.setLayoutParams(lp);
        }
        float scale = Math.max((float) cw / (float) naturalW, (float) ch / (float) naturalH);
        if (scale <= 0f || Float.isInfinite(scale) || Float.isNaN(scale)) return;
        mapView.setPivotX(naturalW / 2f);
        mapView.setPivotY(naturalH / 2f);
        if (Math.abs(mapView.getScaleX() - scale) < 0.001f
                && Math.abs(mapView.getScaleY() - scale) < 0.001f) return;
        mapView.setScaleX(scale);
        mapView.setScaleY(scale);
        String sig = "cover " + naturalW + "x" + naturalH
                + " scale=" + String.format(java.util.Locale.US, "%.3f", scale)
                + " in " + cw + "x" + ch;
        if (!sig.equals(lastFitLogged)) {
            lastFitLogged = sig;
            LogX.i("Map", "fit map " + sig);
        }
    }

    /** 兜底：量不到自然尺寸时，退回旧的“等比缩小居中”方式。 */
    private void fitInsideLegacy(int cw, int ch) {
        int w = cw;
        int h = Math.round(cw / mapRatio);
        if (h > ch) {
            h = ch;
            w = Math.round(ch * mapRatio);
        }
        if (w <= 0 || h <= 0) return;
        if (mapView.getScaleX() != 1f || mapView.getScaleY() != 1f) {
            mapView.setScaleX(1f);
            mapView.setScaleY(1f);
        }
        ViewGroup.LayoutParams lp = mapView.getLayoutParams();
        if (lp != null && lp.width == w && lp.height == h) return;
        if (lp == null) {
            lp = new FrameLayout.LayoutParams(w, h, Gravity.CENTER);
        } else {
            lp.width = w;
            lp.height = h;
        }
        mapView.setLayoutParams(lp);
        String sig = "fit " + w + "x" + h + " in " + cw + "x" + ch;
        if (!sig.equals(lastFitLogged)) {
            lastFitLogged = sig;
            LogX.i("Map", "fit map " + sig + " ratio=" + mapRatio);
        }
    }

    /** 找到高德卡片自带的三个按钮（搜索 / 回家 / 去公司）并隐藏。 */
    private void findThreeBtnBar(View v) {
        if (v == null || threeBtnBar != null) return;
        String n = v.getClass().getSimpleName();
        if (n.startsWith("WidgetAgileBallBottomView") || n.startsWith("WidgetBottomView")) {
            threeBtnBar = v;
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findThreeBtnBar(g.getChildAt(i));
                if (threeBtnBar != null) return;
            }
        }
    }

    private void enforceHideThreeButtons() {
        if (mapView == null) return;
        if (threeBtnBar == null) findThreeBtnBar(mapView);
        if (threeBtnBar != null && threeBtnBar.getVisibility() != GONE) {
            int was = threeBtnBar.getVisibility();
            threeBtnBar.setVisibility(GONE);
            LogX.i("Map", "hide amap bottom buttons (" + threeBtnBar.getClass().getSimpleName() + ") was=" + was);
        }
    }

    private void startKick() {
        if (kickRunning || !loaded || frameGot || !surfaceGot || mapView == null) return;
        kickRunning = true;
        kickTicks = 0;
        lastKickLogged = "";
        LogX.i("Map", "kick loop start (surfaceGot=" + surfaceGot + ")");
        h.postDelayed(kickTask, KICK_INTERVAL);
    }

    private void stopKick() {
        kickRunning = false;
        h.removeCallbacks(kickTask);
    }

    private void applyKickResult(MapPluginLoader.KickResult kr, int tick, boolean hard) {
        String d;
        if (hard) {
            d = "20 秒硬重挂: " + kr.detail;
        } else {
            d = kr.detail + "（第 " + tick + " 次尝试）";
        }
        Diag.Step s = Diag.step(STEP_KICK, T_KICK);
        boolean done = kr.status == MapPluginLoader.KICK_ADDED || kr.status == MapPluginLoader.KICK_ALREADY;
        s.state = done ? Diag.OK : Diag.WARN;
        s.detail = d;
        if (done || kr.status == MapPluginLoader.KICK_FAIL) {
            if (!kr.detail.equals(lastKickLogged) || hard) {
                lastKickLogged = kr.detail;
                if (kr.status == MapPluginLoader.KICK_FAIL) LogX.e("Map", "kick: " + d);
                else LogX.i("Map", "kick: " + d);
            }
        } else if (!kr.detail.equals(lastKickLogged)) {
            lastKickLogged = kr.detail;
            LogX.w("Map", "kick waiting: " + d);
        }
    }

    private void showLoading(String title, String sub) {
        statusBox.setVisibility(VISIBLE);
        statusIcon.setVisibility(VISIBLE);
        statusTitle.setVisibility(VISIBLE);
        statusSub.setVisibility(VISIBLE);
        statusTitle.setText(title);
        statusSub.setText(sub);
        retryWrap.setVisibility(GONE);
        cta.setVisibility(GONE);
        if (p != null) applyPalette(p);
    }

    private void showFailed(String reason) {
        state = "failed";
        loaded = false;
        stopKick();
        mapView = null;
        h.removeCallbacks(timeoutTask);
        statusBox.setVisibility(VISIBLE);
        statusIcon.setVisibility(VISIBLE);
        statusTitle.setVisibility(VISIBLE);
        statusSub.setVisibility(VISIBLE);
        statusTitle.setText("地图暂不可用");
        statusSub.setText(reason + "\n\n点按卡片打开高德地图；自检详情见「设置 → 地图自检」");
        retryWrap.setVisibility(VISIBLE);
        cta.setVisibility(GONE);
        if (p == null) p = Palette.DARK;
        applyPalette(p);
        LogX.e("Map", "load failed: " + reason);
    }

    /** 加载完成后隐藏状态覆盖层；失败时显示降级文案。 */
    private void showStatusUi() {
        if ("ok".equals(state)) {
            statusBox.setVisibility(GONE);
            cta.setVisibility(VISIBLE);
            applyPalette(p == null ? Palette.DARK : p);
        }
    }

    private String serviceDetail() {
        for (Diag.Step s : Diag.mapSteps()) {
            if ("service_state".equals(s.id)) return s.detail;
        }
        return "(service_state 待探测)";
    }

    private float downX;
    private float downY;
    private long downTime;

    private boolean hitRetry(MotionEvent ev) {
        if (retryWrap.getVisibility() != VISIBLE || statusBox.getVisibility() != VISIBLE) return false;
        float x = ev.getX() - statusBox.getLeft() - retryWrap.getLeft();
        float y = ev.getY() - statusBox.getTop() - retryWrap.getTop();
        return x >= 0 && x <= retryWrap.getWidth() && y >= 0 && y <= retryWrap.getHeight();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        boolean onCta = cta.getVisibility() == VISIBLE
                && ev.getX() >= cta.getLeft() && ev.getX() <= cta.getRight()
                && ev.getY() >= cta.getTop() && ev.getY() <= cta.getBottom();
        if (!onCta && !hitRetry(ev)) {
            if (action == MotionEvent.ACTION_DOWN) {
                downX = ev.getX();
                downY = ev.getY();
                downTime = SystemClock.uptimeMillis();
                return true;
            }
            if (action == MotionEvent.ACTION_UP) {
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                boolean tap = dx * dx + dy * dy <= (float) slop * slop * 4
                        && SystemClock.uptimeMillis() - downTime < 700L;
                if (tap) {
                    LogX.i("Map", "card tapped -> openMap");
                    host.openMap();
                }
                return true;
            }
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        h.removeCallbacks(timeoutTask);
        stopKick();
    }

    public boolean isLoadedOk() {
        return loaded && "ok".equals(state);
    }
}
