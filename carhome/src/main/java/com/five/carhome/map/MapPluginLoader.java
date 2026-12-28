package com.five.carhome.map;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import com.five.carhome.core.Diag;
import com.five.carhome.core.LogX;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import dalvik.system.PathClassLoader;

/**
 * 加载高德地图的“卡片插件视图”（原厂桌面的地图卡片就是这套）：
 * 独立 PathClassLoader 加载高德 APK 里的 View 类 → PluginContext 提供高德资源 → 反射实例化。
 * 实例化后，高德 View 自己会通过 AIDL 绑定高德渲染服务并在 TextureView 上出画面（不需要系统权限）。
 *
 * 每一步结果写入 Diag，失败自动尝试下一个候选类，绝不抛出到调用方。
 */
public final class MapPluginLoader {
    public static final String MAP_PKG = "com.gwm.app.map";
    public static final String SVC_ACTION = "com.gwm.app.card.service.intent.action.WidgetService";
    public static final String TOOL_CLASS = "com.gwm.app.map.biz.multidisplay.cardClient.LocalMapDataTool";

    public static final String[] AUTO_CANDIDATES = {
            "com.gwm.app.map.biz.multidisplay.view.WidgetMapAgileBallView4x2",
            "com.gwm.app.map.biz.multidisplay.view.WidgetMapAgileBallView2x3",
            "com.gwm.app.map.biz.multidisplay.view.WidgetMapView4x2",
            "com.gwm.app.map.biz.multidisplay.view.WidgetMapView2x2"
    };

    public interface Callback {
        void onLoaded(View view, String className);

        void onFailed(String reason);
    }

    /** 兜底重挂结果：status 取值见下方 KICK_*，detail 用于自检页展示。 */
    public static final class KickResult {
        public int status;
        public String detail;
    }

    public static final int KICK_FAIL = -1;
    public static final int KICK_WAIT_SERVICE = 0;
    public static final int KICK_ADDED = 1;
    public static final int KICK_ALREADY = 2;
    public static final int KICK_NO_SURFACE = 3;

    private static Handler probeHandler;
    private static ClassLoader activeLoader;
    private static ClassLoader cachedLoader;
    private static String cachedSourceDir = "";
    private static String lastProbe = "";
    private static String lastProbeError = "";

    private MapPluginLoader() {
    }

    public static void load(final Activity activity, final String preferred, final Callback cb) {
        Diag.resetMap();
        final Handler main = new Handler(Looper.getMainLooper());
        main.post(new Runnable() {
            @Override
            public void run() {
                try {
                    doLoad(activity, preferred, cb);
                } catch (Throwable t) {
                    LogX.e("Map", "load crashed", t);
                    Diag.set("crash", "整体加载", Diag.FAIL, Diag.safeText(t));
                    cb.onFailed("加载异常: " + Diag.safeText(t));
                }
            }
        });
    }

    private static void doLoad(Activity activity, String preferred, Callback cb) {
        PackageManager pm = activity.getPackageManager();

        // 1. 高德包可见性
        ApplicationInfo ai;
        String versionName = "";
        try {
            ai = pm.getApplicationInfo(MAP_PKG, 0);
            try {
                versionName = pm.getPackageInfo(MAP_PKG, 0).versionName;
            } catch (Throwable ignored) {
            }
            Diag.ok("pkg", "高德包可见性", "version=" + versionName + " sourceDir=" + ai.sourceDir
                    + " nativeLib=" + ai.nativeLibraryDir);
        } catch (Throwable t) {
            Diag.fail("pkg", "高德包可见性", Diag.safeText(t));
            cb.onFailed("找不到高德地图包 " + MAP_PKG + "（未安装或包可见性受限）");
            return;
        }

        // 2. 高德渲染服务能否解析（高德 View 内部会用隐式 Intent 查询后显式绑定）
        try {
            List<ResolveInfo> list = pm.queryIntentServices(new Intent(SVC_ACTION), 0);
            if (list == null || list.isEmpty()) {
                Diag.warn("service", "高德渲染服务可解析", "queryIntentServices(" + SVC_ACTION + ") 返回 0 条，高德 View 可能无法绑定渲染服务");
            } else {
                ResolveInfo ri = list.get(0);
                Diag.ok("service", "高德渲染服务可解析", "count=" + list.size() + " component="
                        + ri.serviceInfo.packageName + "/" + ri.serviceInfo.name + " exported=" + ri.serviceInfo.exported);
            }
        } catch (Throwable t) {
            Diag.warn("service", "高德渲染服务可解析", "查询异常: " + Diag.safeText(t));
        }

        // 3. 高德资源与主题
        final Resources pluginRes;
        try {
            pluginRes = pm.getResourcesForApplication(ai);
            pluginRes.newTheme();
            Diag.ok("resources", "高德资源/主题", " density=" + pluginRes.getDisplayMetrics().density
                    + " " + pluginRes.getDisplayMetrics().widthPixels + "x" + pluginRes.getDisplayMetrics().heightPixels);
        } catch (Throwable t) {
            Diag.fail("resources", "高德资源/主题", Diag.safeText(t));
            cb.onFailed("高德资源加载失败: " + Diag.safeText(t));
            return;
        }

        // 4. 高德类加载器：进程内只建一次并复用（和原厂 launcher 一致）。
        //    复用后高德客户端静态单例 LocalMapDataTool / WidgetServiceManager 的状态（mapReady、服务连接、静态缓存）
        //    在重载地图、切换候选、Activity 重建时都延续；每次新建会把 mapReady 重置为 false，导致 addSurface 门槛永远过不去。
        final ClassLoader loader;
        try {
            if (cachedLoader != null && ai.sourceDir != null && ai.sourceDir.equals(cachedSourceDir)) {
                loader = cachedLoader;
                Diag.ok("classloader", "独立类加载器", "复用进程内 PathClassLoader(" + ai.sourceDir + ")（保留高德静态状态）");
            } else {
                loader = new PathClassLoader(ai.sourceDir, MapPluginLoader.class.getClassLoader());
                cachedLoader = loader;
                cachedSourceDir = ai.sourceDir == null ? "" : ai.sourceDir;
                Diag.ok("classloader", "独立类加载器", "新建 PathClassLoader(" + ai.sourceDir + ")");
            }
        } catch (Throwable t) {
            Diag.fail("classloader", "独立类加载器", Diag.safeText(t));
            cb.onFailed("类加载器创建失败: " + Diag.safeText(t));
            return;
        }

        List<String> candidates = new ArrayList<>();
        if (preferred != null && !preferred.isEmpty()) candidates.add(preferred);
        for (String c : AUTO_CANDIDATES) {
            if (!candidates.contains(c)) candidates.add(c);
        }

        String lastErr = "";
        for (String clsName : candidates) {
            String shortName = clsName.substring(clsName.lastIndexOf('.') + 1);
            String classStep = "class_" + shortName;
            String newStep = "new_" + shortName;

            Class<?> clazz;
            try {
                clazz = loader.loadClass(clsName);
                Diag.ok(classStep, "加载类 " + shortName, "super=" + (clazz.getSuperclass() == null ? "?" : clazz.getSuperclass().getName()));
            } catch (Throwable t) {
                Diag.fail(classStep, "加载类 " + shortName, Diag.safeText(t));
                lastErr = shortName + ": " + Diag.safeText(t);
                continue;
            }

            long ts = SystemClock.uptimeMillis();
            try {
                PluginContext pctx = new PluginContext(activity, MAP_PKG, ai, pluginRes, loader);
                Constructor<?> ctor = clazz.getDeclaredConstructor(android.content.Context.class);
                ctor.setAccessible(true);
                Object obj = ctor.newInstance(pctx);
                if (!(obj instanceof View)) {
                    Diag.fail(newStep, "实例化 " + shortName, "构造返回的不是 View: " + (obj == null ? "null" : obj.getClass().getName()));
                    lastErr = shortName + ": not a View";
                    continue;
                }
                View v = (View) obj;
                int children = v instanceof android.view.ViewGroup ? ((android.view.ViewGroup) v).getChildCount() : -1;
                Diag.ok(newStep, "实例化 " + shortName, "ctor+inflate " + (SystemClock.uptimeMillis() - ts) + "ms, children=" + children);
                activeLoader = loader;
                startStateProbe();
                cb.onLoaded(v, clsName);
                return;
            } catch (Throwable t) {
                Diag.fail(newStep, "实例化 " + shortName, Diag.safeText(t));
                LogX.e("Map", "instantiate " + clsName + " failed", t);
                lastErr = shortName + ": " + Diag.safeText(t);
            }
        }

        String reason = "所有候选地图视图加载失败（最后错误: " + lastErr + "）";
        Diag.set("final", "候选视图结果", Diag.FAIL, reason);
        cb.onFailed(reason);
    }

    /**
     * 周期探测高德客户端内部状态（LocalMapDataTool 的静态字段），
     * 用来判断“高德渲染服务是否已连接 / 地图是否就绪”，只读反射，不改任何行为。
     */
    private static void startStateProbe() {
        stopStateProbe();
        lastProbe = "";
        lastProbeError = "";
        probeHandler = new Handler(Looper.getMainLooper());
        probeHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                probeOnce();
                Handler h = probeHandler;
                if (h != null) h.postDelayed(this, 1500);
            }
        }, 1500);
    }

    public static void stopStateProbe() {
        Handler h = probeHandler;
        probeHandler = null;
        if (h != null) h.removeCallbacksAndMessages(null);
    }

    private static void probeOnce() {
        ClassLoader loader = activeLoader;
        if (loader == null) return;
        try {
            Class<?> c = Class.forName(TOOL_CLASS, true, loader);
            Field instF = c.getDeclaredField("INSTANCE");
            instF.setAccessible(true);
            Object inst = instF.get(null);
            boolean serviceConnected = readBool(c, instF, inst, "serviceConnected");
            boolean isInitService = readBool(c, instF, inst, "isInitService");
            boolean mapReady = readBool(c, instF, inst, "mMapReady");
            Object pkg = readField(c, inst, "packageName");
            // 服务端最近一次回的 GwMapServiceState.state（1=可用；0 或 ? 表示高德主程序未就绪/没回过）
            String serverState = "?";
            Object svcState = readField(c, inst, "mGwMapServiceState");
            if (svcState != null) {
                try {
                    Field sf = svcState.getClass().getDeclaredField("state");
                    sf.setAccessible(true);
                    serverState = String.valueOf(sf.getInt(svcState));
                } catch (Throwable ignored) {
                }
            }
            String detail = "isInit=" + isInitService + " serviceConnected=" + serviceConnected
                    + " mapReady=" + mapReady + " serverState=" + serverState + " packageName=" + pkg;
            Diag.Step s = Diag.step("service_state", "高德服务内部状态");
            s.state = (serviceConnected || mapReady) ? Diag.OK : Diag.WARN;
            s.detail = detail;
            if (!detail.equals(lastProbe)) {
                lastProbe = detail;
                LogX.i("Map", "state probe: " + detail);
            }
        } catch (Throwable t) {
            String err = Diag.safeText(t);
            if (!err.equals(lastProbeError)) {
                lastProbeError = err;
                LogX.w("Map", "state probe failed: " + err);
                Diag.Step s = Diag.step("service_state", "高德服务内部状态");
                s.state = Diag.WARN;
                s.detail = "读取内部状态失败: " + err;
            }
        }
    }

    /**
     * 兜底重挂：高德卡片视图的 addSurface() 有个前置门槛
     *   if (LocalMapDataTool.getMapReady() && mSurface != null && !hasAddSurface) { ...addSurface... }
     * mapReady 只来自高德服务端对地图状态查询的回复（state==1），高德主程序没起来时一直是 false，
     * 视图就永远不会把 Surface 交给渲染服务（表现为黑屏/错误层，且不会自己重试）。
     *
     * 这里在确认“渲染服务 binder 已连接”后，反射把 LocalMapDataTool.mMapReady 置 true，
     * 再调用视图自己的 addSurface()（私有方法），把 Surface 挂上去；
     * forceReset=true 时还会先把 hasAddSurface 复位，用于首帧 20 秒不来时的硬重挂。
     * 只操作高德客户端进程内的类与实例，不修改服务端任何状态；失败不抛出。
     */
    public static KickResult kickSurface(View view, boolean forceReset) {
        KickResult r = new KickResult();
        ClassLoader loader = activeLoader;
        if (loader == null) {
            r.status = KICK_FAIL;
            r.detail = "类加载器未就绪";
            return r;
        }
        if (view == null) {
            r.status = KICK_FAIL;
            r.detail = "地图视图为空";
            return r;
        }
        try {
            Class<?> tool = Class.forName(TOOL_CLASS, true, loader);
            Field instF = tool.getDeclaredField("INSTANCE");
            instF.setAccessible(true);
            Object inst = instF.get(null);
            boolean serviceConnected = readBool(tool, instF, inst, "serviceConnected");
            if (!serviceConnected) {
                r.status = KICK_WAIT_SERVICE;
                r.detail = "serviceConnected=false（等待高德渲染服务连接）";
                return r;
            }
            boolean binderAlive = true;
            try {
                Class<?> mgrCls = Class.forName(
                        "com.gwm.app.map.biz.multidisplay.cardClient.WidgetServiceManager", true, loader);
                Object mgr = mgrCls.getMethod("getInstance").invoke(null);
                binderAlive = Boolean.TRUE.equals(mgrCls.getMethod("isBinderAlive").invoke(mgr));
            } catch (Throwable ignored) {
                // 拿不到连接状态时不拦，后面 addSurface 自己还有一次 isBinderAlive 判断
            }
            if (!binderAlive) {
                r.status = KICK_WAIT_SERVICE;
                r.detail = "serviceConnected=true 但渲染服务 binder 不在线（等待自动重连）";
                return r;
            }
            Field hasF = findField(view.getClass(), "hasAddSurface");
            boolean hasAdd = hasF != null && Boolean.TRUE.equals(hasF.get(view));
            if (hasAdd && !forceReset) {
                r.status = KICK_ALREADY;
                r.detail = "视图 hasAddSurface 已为 true（等待首帧）";
                return r;
            }
            Field surfF = findField(view.getClass(), "mSurface");
            Object surface = surfF == null ? null : surfF.get(view);
            if (surface == null) {
                r.status = KICK_NO_SURFACE;
                r.detail = "视图 mSurface 尚未创建（TextureView 还没给出 Surface）";
                return r;
            }
            Method add = findMethod(view.getClass(), "addSurface");
            if (add == null) {
                r.status = KICK_FAIL;
                r.detail = "候选视图没有 addSurface() 方法，无法兜底重挂";
                return r;
            }
            Field readyF = findField(tool, "mMapReady");
            boolean oldReady = false;
            if (readyF != null) {
                oldReady = readyF.getBoolean(inst);
                readyF.setBoolean(inst, true);
            }
            if (forceReset && hasF != null) hasF.setBoolean(view, false);
            add.invoke(view);
            boolean after = hasF != null && Boolean.TRUE.equals(hasF.get(view));
            if (after) {
                r.status = KICK_ADDED;
                r.detail = (forceReset ? "硬重挂: " : "")
                        + "已置 mapReady=true（原 " + oldReady + "）并调用 addSurface()";
            } else {
                r.status = KICK_FAIL;
                r.detail = "调用 addSurface() 后 hasAddSurface 仍为 false";
            }
            return r;
        } catch (Throwable t) {
            Throwable cause = t;
            if (t instanceof InvocationTargetException && t.getCause() != null) cause = t.getCause();
            r.status = KICK_FAIL;
            r.detail = "兜底重挂异常: " + Diag.safeText(cause);
            return r;
        }
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Method m = c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static boolean readBool(Class<?> c, Field instField, Object inst, String name) {
        try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f.getBoolean(inst);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Object readField(Class<?> c, Object inst, String name) {
        try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(inst);
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
