package com.five.carhome.core;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 车控读写通道（GWM Adapter）：供桌面车控卡片实际调用，所有读写都写「交互事件」日志
 * （模块 Car：read/write，含键名、值、sync、耗时、返回值、异常），定位问题只需导出一次日志。
 * 复用 CarProbe 的 Binder 协议实现（transact 1=getData，5=setData）。
 */
public final class CarBus {
    private static final String TAG = "CarBus";
    private static final String CONFIG_KEY = "adapter_servers_config";
    private static final String SERVER_ID = "gwm_adapter";
    private static final String DEFAULT_SERVER_PKG = "com.gwm.android.demo.server";
    private static final String KEY_WINDOW_STATUS = "car.basic.window_status";
    private static final String KEY_WINDOW_ACTION = "car.basic.window_control_action";
    private static final String KEY_WINDOW_ACTION_PRECISE = "car.basic.window_control_action_precise";

    private static volatile IBinder cachedBinder;
    private static volatile String via = "";

    private CarBus() {
    }

    public static final class WriteResult {
        public boolean ok;
        public String ret;
        public String error;
        public long ms;
    }

    /** 读取一组键；返回同长度数组，失败位置为 null。 */
    public static String[] read(Context ctx, String... keys) {
        long t0 = System.currentTimeMillis();
        String[] out = new String[keys.length];
        IBinder b = binder(ctx);
        if (b == null) {
            Events.fail("Car", "read", "keys=" + join(keys) + " binder=null");
            LogX.w(TAG, "read failed: binder null");
            return out;
        }
        try {
            String[] r = CarProbe.getData(b, ctx.getPackageName(), keys);
            for (int i = 0; i < keys.length; i++) {
                out[i] = (r != null && i < r.length) ? r[i] : null;
            }
            Events.log("Car", "read", "keys=" + join(keys) + " values=" + join(out)
                    + " ms=" + (System.currentTimeMillis() - t0) + " via=" + via);
            return out;
        } catch (Throwable t) {
            Events.fail("Car", "read", "keys=" + join(keys) + " err=" + Diag.safeText(t));
            LogX.e(TAG, "read error keys=" + join(keys), t);
            return out;
        }
    }

    public static String readOne(Context ctx, String key) {
        String[] r = read(ctx, key);
        return r.length > 0 ? r[0] : null;
    }

    /** 静默读取（不写交互事件，供状态轮询用，避免事件日志被轮询刷屏）。 */
    public static String[] readQuiet(Context ctx, String... keys) {
        String[] out = new String[keys.length];
        IBinder b = binder(ctx);
        if (b == null) return out;
        try {
            String[] r = CarProbe.getData(b, ctx.getPackageName(), keys);
            for (int i = 0; i < keys.length; i++) {
                out[i] = (r != null && i < r.length) ? r[i] : null;
            }
        } catch (Throwable t) {
            LogX.w(TAG, "readQuiet error: " + Diag.safeText(t));
        }
        return out;
    }

    /** 写请求的调用方包名。实测（12-27 探针写入实验）：服务端按该字符串鉴权——本应用 ret=false，
     *  官方 3D 桌面包名 ret=true；读走真实身份，写统一伪装官方桌面。 */
    private static final String WRITE_CALLER = "com.gwm.app.launcher3d";

    /** 写一个键（默认 sync=0 异步路径）。 */
    public static WriteResult write(Context ctx, String key, String value) {
        return write(ctx, key, value, 0);
    }

    public static WriteResult write(Context ctx, String key, String value, int sync) {
        long t0 = System.currentTimeMillis();
        WriteResult res = new WriteResult();
        IBinder b = binder(ctx);
        if (b == null) {
            res.error = "binder=null";
            res.ms = System.currentTimeMillis() - t0;
            Events.fail("Car", "write", "key=" + key + " value=" + value + " sync=" + sync + " err=binder null");
            return res;
        }
        try {
            String ret = CarProbe.setData(b, WRITE_CALLER, key, value, sync);
            res.ret = ret;
            res.ok = ret != null && !"false".equalsIgnoreCase(ret.trim());
            res.ms = System.currentTimeMillis() - t0;
            Events.log("Car", "write", "key=" + key + " value=" + value + " sync=" + sync
                    + " caller=" + WRITE_CALLER + " ret=" + ret + " ok=" + res.ok + " ms=" + res.ms);
            return res;
        } catch (Throwable t) {
            res.error = Diag.safeText(t);
            res.ms = System.currentTimeMillis() - t0;
            Events.fail("Car", "write", "key=" + key + " value=" + value + " sync=" + sync
                    + " ms=" + res.ms + " err=" + res.error);
            LogX.e(TAG, "write error key=" + key + " value=" + value, t);
            return res;
        }
    }

    /** 车窗动作码（服务端 convertWinSwtReqForFW 合法 1..7；开/关语义由「写+听」标定后存 Prefs，缺省按 2=开 1=关）。 */
    public static final int WIN_REQ_DEFAULT_OPEN = 2;
    public static final int WIN_REQ_DEFAULT_CLOSE = 1;
    public static final int WIN_REQ_DEFAULT_VENT = 4;
    public static final int WIN_REQ_DEFAULT_HALF = 6;

    /** 从标定存档解析动作码；无存档用默认。 */
    public static int winOpenCode(Context ctx) {
        return parseWinCode(ctx, "open", WIN_REQ_DEFAULT_OPEN);
    }

    public static int winCloseCode(Context ctx) {
        return parseWinCode(ctx, "close", WIN_REQ_DEFAULT_CLOSE);
    }

    /** 标定确认 precise 键按百分比定位后返回 true。 */
    public static boolean winPrecisePercent(Context ctx) {
        return Prefs.carWinCodes(ctx).contains("precise=1");
    }

    /** 控制命令键名（车模卡/探针共用）。 */
    public static String windowActionKey() {
        return KEY_WINDOW_ACTION;
    }

    /** 缝/半开动作码（round-7 实车标定 2026-12-28：[区,4] 从全关开到状态 17 停住、[区,6] 开到 15、
     *  [区,7] 从 15 变 11；3/5 为关窗变体。可用 Prefs carWinCodes 的 vent=/half= 覆盖）。 */
    public static int winVentCode(Context ctx) {
        return parseWinCode(ctx, "vent", WIN_REQ_DEFAULT_VENT);
    }

    public static int winHalfCode(Context ctx) {
        return parseWinCode(ctx, "half", WIN_REQ_DEFAULT_HALF);
    }

    private static int parseWinCode(Context ctx, String tag, int def) {
        String v = Prefs.carWinCodes(ctx);
        if (v != null) {
            for (String p : v.split(";")) {
                String[] kv = p.trim().split("=");
                if (kv.length == 2 && tag.equals(kv[0].trim())) {
                    try {
                        return Integer.parseInt(kv[1].trim());
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return def;
    }

    /** 车窗控制命令键（唯一有效控制通道，round-4/5 实车验证；码 1..7 直通固件，2=全开 1=关已验证，3..7 待 round-7 标定）。 */
    public static WriteResult writeWindowAction(Context ctx, int area, int code) {
        return write(ctx, KEY_WINDOW_ACTION, "[" + area + "," + code + "]", 0);
    }

    /** 全关四窗（控制命令键逐窗发 [i,关码]）。 */
    public static int closeAllWindows(Context ctx) {
        int ok = 0;
        for (int i = 0; i < 4; i++) {
            if (writeWindowAction(ctx, i, winCloseCode(ctx)).ok) ok++;
        }
        return ok;
    }

    private static String toArray(int[] arr) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(arr[i]);
        }
        return sb.append(']').toString();
    }

    /** 解析 "[a,b,c,d]" 形式的读值到数组；解析失败保持默认。 */
    private static void parseInts(String s, int[] def) {
        if (s == null) return;
        int i = s.indexOf('['), j = s.indexOf(']');
        if (i < 0 || j <= i) return;
        String[] parts = s.substring(i + 1, j).split(",");
        for (int k = 0; k < def.length && k < parts.length; k++) {
            try {
                def[k] = Integer.parseInt(parts[k].trim());
            } catch (Throwable ignored) {
            }
        }
    }

    private static String join(String[] arr) {
        if (arr == null) return "null";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(arr[i] == null ? "null" : arr[i]);
        }
        return sb.append(']').toString();
    }

    private static IBinder binder(Context anyCtx) {
        IBinder b = cachedBinder;
        if (b != null && b.isBinderAlive()) return b;
        synchronized (CarBus.class) {
            if (cachedBinder != null && cachedBinder.isBinderAlive()) return cachedBinder;
            IBinder found = null;
            String how = "";
            try {
                Class<?> sm = Class.forName("android.os.ServiceManager");
                Object o = sm.getMethod("getService", String.class).invoke(null, SERVER_ID);
                if (o instanceof IBinder) {
                    found = (IBinder) o;
                    how = "ServiceManager(" + SERVER_ID + ")";
                }
            } catch (Throwable t) {
                LogX.w(TAG, "ServiceManager failed: " + Diag.safeText(t));
            }
            if (found == null) {
                String pkg = DEFAULT_SERVER_PKG;
                try {
                    String cfg = Settings.System.getString(anyCtx.getContentResolver(), CONFIG_KEY);
                    if (cfg != null) {
                        for (String part : cfg.split("\\|")) {
                            String[] f = part.trim().split(",");
                            if (f.length == 3 && SERVER_ID.equals(f[1].trim())) pkg = f[0].trim();
                        }
                    }
                } catch (Throwable ignored) {
                }
                try {
                    found = bind(ctxApp(anyCtx), pkg);
                    if (found != null) how = "bindService(" + pkg + ")";
                } catch (Throwable t) {
                    LogX.w(TAG, "bindService failed: " + Diag.safeText(t));
                }
                if (found == null) {
                    Events.fail("Car", "binder", "ServiceManager 与 bindService 均未拿到 " + SERVER_ID + "（配置包 " + pkg + "），车控不可用");
                }
            }
            if (found != null) {
                cachedBinder = found;
                via = how;
                Events.state("Car", "binder", "connected via=" + how);
            }
            return found;
        }
    }

    public static boolean available(Context ctx) {
        return binder(ctx) != null;
    }

    private static Context ctxApp(Context c) {
        Context a = c.getApplicationContext();
        return a == null ? c : a;
    }

    private static IBinder bind(final Context ctx, String pkg) {
        final IBinder[] holder = new IBinder[1];
        final CountDownLatch latch = new CountDownLatch(1);
        final ServiceConnection conn = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {
                holder[0] = service;
                latch.countDown();
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
            }
        };
        Intent i = new Intent("gwm.android.intent.action.START_ADAPTER_SERVICE");
        i.setPackage(pkg);
        boolean bound;
        try {
            bound = ctx.bindService(i, conn, Context.BIND_AUTO_CREATE);
        } catch (Throwable t) {
            Events.fail("Car", "bindService", "pkg=" + pkg + " err=" + Diag.safeText(t));
            return null;
        }
        if (!bound) {
            Events.fail("Car", "bindService", "pkg=" + pkg + " returned false");
            return null;
        }
        boolean got;
        try {
            got = latch.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            got = false;
        }
        if (!got || holder[0] == null) {
            try {
                ctx.unbindService(conn);
            } catch (Throwable ignored) {
            }
            Events.fail("Car", "bindService", "pkg=" + pkg + " onServiceConnected timeout");
            return null;
        }
        Events.log("Car", "bindService", "pkg=" + pkg + " connected");
        return holder[0];
    }

    /** 解析形如 "[1,0,1,0]" 的数组值，失败返回 null。 */
    public static int[] parseArray(String raw) {
        if (raw == null) return null;
        try {
            String s = raw.trim();
            if (s.startsWith("[")) s = s.substring(1);
            if (s.endsWith("]")) s = s.substring(0, s.length() - 1);
            if (s.isEmpty()) return null;
            String[] parts = s.split(",");
            List<Integer> vals = new ArrayList<>();
            for (String x : parts) vals.add(Integer.parseInt(x.trim()));
            int[] out = new int[vals.size()];
            for (int i = 0; i < out.length; i++) out[i] = vals.get(i);
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    public static int parseInt(String raw, int def) {
        if (raw == null) return def;
        try {
            String s = raw.trim();
            if (s.contains(".")) s = s.substring(0, s.indexOf('.'));
            return Integer.parseInt(s);
        } catch (Throwable t) {
            return def;
        }
    }
}
