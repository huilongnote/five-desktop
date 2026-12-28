package com.five.carhome.core;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.provider.Settings;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 车控探针：验证 five 桌面（第三方签名）能否连上长城的 GWM Adapter 数据总线，并可选发一次车窗测试。
 *
 * 通道（取自 3DLauncher 自带的 com.gwm.android.adapter SDK）：
 *   - 服务配置：Settings.System "adapter_servers_config"，格式 "包名,serverId,连接方式|..."（1=ServiceManager，2=bindService）
 *   - Binder 协议：descriptor com.gwm.android.adapter.IGwmAdapterService
 *       transact(1) getData(RequestData{packageName, ids[], values[]=null, sync}) -> String[]
 *       transact(5) setData(RequestData{packageName, ids[1], values[1], sync}) -> String
 *   - RequestData 的 Parcel 布局：packageName(String) ids(String[]) values(String[]) sync(int) bundle(Bundle)
 *   - SDK 里异步 setData 用 sync=0，setDataSync 用 sync=1；3DLauncher 改车窗走的是异步路径，因此两种都试并分别记录。
 *
 * 车窗键（launcher3d 反编译 + 实车六轮验证）：
 *   读  car.basic.window_status        形如 "[1,1,1,1]"（索引 0=左前 1=右前 2=左后 3=右后；1=关 2=开，运动中 9~24 为过程值）
 *   写  car.basic.window_status        "{窗位,值}"：仅 3D 显示状态同步（服务端存储不执行，写它窗不动；官方 t5 setData 写它喂 3D 模型）
 *   写  car.basic.window_control_action "[区域,动作码]"：真正的控制命令，码 1..7 直通固件（convertWinSwtReqForFW 直通映射）；
 *       已实车验证 2=全开 1=关，3..7 语义待 round-7 标定
 * 其它只读参考键：door_status / door_lock_status / sunroof_status / trunk_status
 */
public final class CarProbe {
    private static final String TAG = "CarProbe";
    private static final String DESCRIPTOR = "com.gwm.android.adapter.IGwmAdapterService";
    private static final String CONFIG_KEY = "adapter_servers_config";
    private static final String DEFAULT_SERVER_PKG = "com.gwm.android.demo.server";
    private static final String SERVER_ID = "gwm_adapter";
    private static final String ACTION_START_ADAPTER_SERVICE = "gwm.android.intent.action.START_ADAPTER_SERVICE";

    private static final String KEY_WINDOW_STATUS = "car.basic.window_status";
    private static final String KEY_WINDOW_ACTION = "car.basic.window_control_action";
    private static final String KEY_WINDOW_ACTION_PRECISE = "car.basic.window_control_action_precise";
    private static final String KEY_DOOR_STATUS = "car.basic.door_status";
    private static final String KEY_DOOR_LOCK = "car.basic.door_lock_status";
    private static final String KEY_SUNROOF = "car.basic.sunroof_status";
    private static final String KEY_TRUNK = "car.basic.trunk_status";

    public static final int MODE_READ = 0;
    /** 关窗测试：左前窗（窗位 0）请求值 0。 */
    public static final int MODE_CLOSE = 1;
    /** 开窗测试：左前窗（窗位 0）请求值 20（开一条缝），用于区分“指令被拒”和“窗本来就关着所以没变化”。 */
    public static final int MODE_OPEN_CRACK = 2;
    /** 写入实验：多通道（gwm_adapter / vehicle / hvac）× 多调用方（自身 / 3DLauncher）× sync，命中可用写入路径即停。 */
    public static final int MODE_WRITE_MATRIX = 3;
    /** 语义标定：连续 60 秒每秒读取关键状态并记录变化（用户在车内实际操作），用于确定窗值/门锁数值含义。 */
    public static final int MODE_WATCH = 4;
    /** 写+听标定 round7：控制命令键 window_control_action 的动作码 3..7 逐个实测（先开窗再逐码试，收尾自动关窗），
     *  寻找部分开度档位供车控卡接线。 */
    public static final int MODE_WRITE_WATCH = 5;

    private static final String CLOSE_VALUE = "{0,0}";
    private static final String OPEN_CRACK_VALUE = "{0,20}";

    private static final String[] READ_KEYS = {
            KEY_WINDOW_STATUS, KEY_DOOR_STATUS, KEY_DOOR_LOCK, KEY_SUNROOF, KEY_TRUNK, KEY_WINDOW_ACTION
    };

    private static final String EMPTY_TEXT = "（尚未运行探针）";
    private static volatile String lastText = EMPTY_TEXT;
    private static volatile boolean restored = false;

    public static final class Result {
        public boolean connected;
        public String via = "";
        public String text = "";
    }

    private CarProbe() {
    }

    public static String lastText() {
        return lastText;
    }

    /** 启动后恢复上次探针结果（进程被杀后设置页仍能看到上次结果，导出日志也会带上）。 */
    public static void restore(Context ctx) {
        if (restored) return;
        restored = true;
        try {
            String saved = Prefs.carProbeText(ctx);
            if (saved != null && saved.length() > 0 && EMPTY_TEXT.equals(lastText)) {
                lastText = saved;
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * 在后台线程执行探针。
     *
     * @param mode MODE_READ 只读；MODE_CLOSE 写完读一次关窗指令；MODE_OPEN_CRACK 写一次开窗 20% 指令。
     */
    public static Result run(Context anyCtx, int mode) {
        final Context ctx = anyCtx.getApplicationContext();
        restore(ctx);
        Result res = new Result();
        List<String> out = new ArrayList<>();
        Events.log("CarProbe", "run", "mode=" + mode + " sdk=" + android.os.Build.VERSION.SDK_INT);

        out.add("===== 车控探针（" + (mode == MODE_READ ? "只读" : mode == MODE_CLOSE ? "关窗测试"
                : mode == MODE_WRITE_MATRIX ? "写入实验（多通道×多调用方）" : mode == MODE_WATCH ? "语义标定监听 60 秒"
                : mode == MODE_WRITE_WATCH ? "写+听（伪装身份标定）" : "开窗 20% 测试")
                + "）" + new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date()) + " =====");

        PackageManager pm = ctx.getPackageManager();
        for (String perm : new String[]{"com.gwm.android.adapter.permission.GET_DATA", "com.gwm.android.adapter.permission.SET_DATA"}) {
            try {
                PermissionInfo pi = pm.getPermissionInfo(perm, 0);
                int self = pm.checkPermission(perm, ctx.getPackageName());
                String lvl = protectionText(pi.protectionLevel);
                out.add("perm " + perm.substring(perm.lastIndexOf('.') + 1) + ": level=" + lvl
                        + " self=" + (self == PackageManager.PERMISSION_GRANTED ? "GRANTED" : "DENIED"));
            } catch (Throwable t) {
                out.add("perm " + perm + ": " + Diag.safeText(t));
            }
        }

        String cfg;
        try {
            cfg = Settings.System.getString(ctx.getContentResolver(), CONFIG_KEY);
        } catch (Throwable t) {
            cfg = null;
            out.add("读取 " + CONFIG_KEY + " 异常: " + Diag.safeText(t));
        }
        if (cfg != null) {
            out.add(CONFIG_KEY + " = " + (cfg.length() > 400 ? cfg.substring(0, 400) + "…" : cfg));
        }

        String srvPkg = null;
        int connType = 1;
        if (cfg != null && !cfg.isEmpty()) {
            for (String part : cfg.split("\\|")) {
                String[] f = part.trim().split(",");
                if (f.length != 3) continue;
                if (SERVER_ID.equals(f[1].trim())) {
                    srvPkg = f[0].trim();
                    try {
                        connType = Integer.parseInt(f[2].trim());
                    } catch (Throwable ignored) {
                        connType = 1;
                    }
                }
            }
        }
        if (srvPkg == null) {
            srvPkg = DEFAULT_SERVER_PKG;
            out.add("未在 " + CONFIG_KEY + " 中找到 " + SERVER_ID + "，使用 SDK 默认包名 " + srvPkg + "（type=1）");
        }
        out.add("selected server: pkg=" + srvPkg + " id=" + SERVER_ID + " type=" + connType);

        final String pkg = ctx.getPackageName();
        IBinder binder = null;
        String via = "";

        // 优先按配置的连接方式；失败时两种通道都试一遍，方便现场判断是能力被拦还是配置不对
        if (connType == 1) {
            long t0 = System.currentTimeMillis();
            binder = tryServiceManager(SERVER_ID, out);
            if (binder != null) via = "ServiceManager(" + SERVER_ID + ")";
            out.add("ServiceManager 耗时 " + (System.currentTimeMillis() - t0) + " ms");
        }
        BindHolder bindHolder = null;
        if (binder == null) {
            long t0 = System.currentTimeMillis();
            bindHolder = tryBind(ctx, srvPkg, out);
            if (bindHolder != null && bindHolder.binder != null) {
                binder = bindHolder.binder;
                via = "bindService(" + srvPkg + ")";
            }
            out.add("bindService 耗时 " + (System.currentTimeMillis() - t0) + " ms");
        }
        if (binder == null && connType != 1) {
            long t0 = System.currentTimeMillis();
            binder = tryServiceManager(SERVER_ID, out);
            if (binder != null) via = "ServiceManager(" + SERVER_ID + ")";
            out.add("ServiceManager 耗时 " + (System.currentTimeMillis() - t0) + " ms");
        }

        res.via = via;
        Events.log("CarProbe", "connect", "connected=" + (binder != null) + " via=" + via + " pkg=" + srvPkg + " type=" + connType);
        if (binder == null) {
            out.add("结论: 未能拿到 " + SERVER_ID + " 的 binder（ServiceManager 与 bindService 均失败）");
            res.connected = false;
            res.text = joinLines(out);
            emitLog(res.text);
            return res;
        }

        try {
            res.connected = true;
            out.add("结论: 已拿到 binder（" + via + "），开始调用 IGwmAdapterService");
            out.add("调用方包名: " + pkg + "；调用时间: " + new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date()));

            String before = null;
            for (String key : READ_KEYS) {
                try {
                    String[] r = getData(binder, pkg, new String[]{key});
                    String v = (r != null && r.length > 0) ? r[0] : null;
                    out.add("get " + key + " -> " + (v == null ? "(null)" : v));
                    Events.log("CarProbe", "get " + key, v);
                    if (KEY_WINDOW_STATUS.equals(key)) before = v;
                } catch (Throwable t) {
                    out.add("get " + key + " 失败: " + Diag.safeText(t));
                }
            }

            if (mode == MODE_WRITE_MATRIX) {
                writeMatrix(ctx, binder, pkg, out);
            } else if (mode == MODE_WRITE_WATCH) {
                writeWatch(ctx, binder, pkg, out);
            } else if (mode == MODE_WATCH) {
                watchSemantics(binder, pkg, out, 60000L);
            } else if (mode == MODE_CLOSE || mode == MODE_OPEN_CRACK) {
                String val = mode == MODE_CLOSE ? CLOSE_VALUE : OPEN_CRACK_VALUE;
                String label = mode == MODE_CLOSE ? "关窗（左前窗）" : "开窗 20%（左前窗）";
                out.add("---- " + label + "：写 " + KEY_WINDOW_STATUS + " = " + val + " ----");
                // sync=0 是 SDK 里普通 setData 走的异步路径（3DLauncher 拖车窗用的就是它）；sync=1 是 setDataSync。
                // 两个都试，分别记录返回值，便于区分“协议不对/权限被拒”。
                for (int sync : new int[]{0, 1}) {
                    try {
                        long ts = System.currentTimeMillis();
                        String ret = setData(binder, pkg, KEY_WINDOW_STATUS, val, sync);
                        out.add("set(sync=" + sync + ") " + KEY_WINDOW_STATUS + " = " + val + " -> "
                                + (ret == null ? "(null)" : ret));
                        Events.log("CarProbe", "set " + KEY_WINDOW_STATUS, "value=" + val + " sync=" + sync
                                + " ret=" + ret + " ms=" + (System.currentTimeMillis() - ts));
                    } catch (Throwable t) {
                        out.add("set(sync=" + sync + ") 失败: " + Diag.safeText(t));
                    }
                    sleepQuiet(1200);
                    try {
                        String[] r = getData(binder, pkg, new String[]{KEY_WINDOW_STATUS});
                        String after = (r != null && r.length > 0) ? r[0] : null;
                        out.add("after(sync=" + sync + ") get " + KEY_WINDOW_STATUS + " -> "
                                + (after == null ? "(null)" : after)
                                + "（写前: " + (before == null ? "(null)" : before) + "）");
                        Events.log("CarProbe", "after sync=" + sync, after + " (before=" + before + ")");
                    } catch (Throwable t) {
                        out.add("after(sync=" + sync + ") get 失败: " + Diag.safeText(t));
                    }
                }
            }

            res.text = joinLines(out);
            emitLog(res.text);
            return res;
        } finally {
            if (bindHolder != null && bindHolder.conn != null) {
                try {
                    ctx.unbindService(bindHolder.conn);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void sleepQuiet(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    private static String protectionText(int level) {
        String base;
        switch (level & 0x0f) {
            case PermissionInfo.PROTECTION_NORMAL:
                base = "normal";
                break;
            case PermissionInfo.PROTECTION_DANGEROUS:
                base = "dangerous";
                break;
            case PermissionInfo.PROTECTION_SIGNATURE:
                base = "signature";
                break;
            case PermissionInfo.PROTECTION_SIGNATURE_OR_SYSTEM:
                base = "signatureOrSystem";
                break;
            default:
                base = "0x" + Integer.toHexString(level);
        }
        if ((level & 0x10) != 0) base += "|privileged";
        if ((level & 0x20) != 0) base += "|appop";
        if ((level & 0x40) != 0) base += "|pre23";
        if ((level & 0x80) != 0) base += "|installer";
        return base + "(" + level + ")";
    }

    /** 把结果逐行写进文件日志（导出日志一定能看到），并记到 logcat。 */
    private static void emitLog(String text) {
        lastText = text;
        LogX.i(TAG, "===== 车控探针结果 begin =====");
        if (text != null) {
            for (String line : text.split("\n")) {
                LogX.i(TAG, line);
            }
        }
        LogX.i(TAG, "===== 车控探针结果 end =====");
    }

    private static String joinLines(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(lines.get(i));
        }
        return sb.toString();
    }

    // ======================= 通道 1：ServiceManager（SDK 原生方式，type=1） =======================
    private static IBinder tryServiceManager(String serverId, List<String> out) {
        try {
            Class<?> sm = Class.forName("android.os.ServiceManager");
            Method m = sm.getMethod("getService", String.class);
            Object o = m.invoke(null, serverId);
            if (o instanceof IBinder) {
                out.add("ServiceManager.getService(" + serverId + ") -> binder@" + Integer.toHexString(System.identityHashCode(o)));
                return (IBinder) o;
            }
            out.add("ServiceManager.getService(" + serverId + ") -> null");
            return null;
        } catch (Throwable t) {
            out.add("ServiceManager.getService(" + serverId + ") 异常: " + Diag.safeText(t));
            return null;
        }
    }

    // ======================= 通道 2：bindService（SDK type=2） =======================
    private static final class BindHolder {
        IBinder binder;
        ServiceConnection conn;
    }

    private static BindHolder tryBind(Context ctx, String serverPkg, List<String> out) {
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
        Intent i = new Intent(ACTION_START_ADAPTER_SERVICE);
        i.setPackage(serverPkg);
        boolean bound;
        try {
            bound = ctx.bindService(i, conn, Context.BIND_AUTO_CREATE);
        } catch (Throwable t) {
            out.add("bindService(" + serverPkg + ") 异常: " + Diag.safeText(t));
            return null;
        }
        out.add("bindService(" + serverPkg + ") -> " + bound);
        if (!bound) return null;
        boolean got;
        try {
            got = latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            got = false;
        }
        if (!got || holder[0] == null) {
            out.add("bindService 3s 内未收到 onServiceConnected");
            try {
                ctx.unbindService(conn);
            } catch (Throwable ignored) {
            }
            return null;
        }
        out.add("bindService 已连接 binder@" + Integer.toHexString(System.identityHashCode(holder[0])));
        BindHolder h = new BindHolder();
        h.binder = holder[0];
        h.conn = conn;
        return h;
    }

    // ======================= 写入实验：多通道 × 多调用方（结果全部进日志，实车验证后判断） =======================
    private static final String CALLER_3D = "com.gwm.app.launcher3d";

    private static final class SrvEntry {
        String id;
        String pkg;
        int type;
    }

    private static void writeMatrix(Context ctx, IBinder mainBinder, String selfPkg, List<String> out) {
        out.add("实验矩阵：通道 [gwm_adapter, gwm_adapter_vehicle, gwm_adapter_hvac] × 调用方 [本应用, " + CALLER_3D
                + "] × sync [0,1]，写 " + KEY_WINDOW_STATUS + " = " + OPEN_CRACK_VALUE + "，命中（ret 非 false）即停。");
        String cfg;
        try {
            cfg = Settings.System.getString(ctx.getContentResolver(), CONFIG_KEY);
        } catch (Throwable t) {
            cfg = null;
        }
        List<SrvEntry> entries = new ArrayList<>();
        for (String id : new String[]{"gwm_adapter", "gwm_adapter_vehicle", "gwm_adapter_hvac"}) {
            SrvEntry e = new SrvEntry();
            e.id = id;
            e.type = 1;
            if (cfg != null) {
                for (String part : cfg.split("\\|")) {
                    String[] f = part.trim().split(",");
                    if (f.length == 3 && id.equals(f[1].trim())) {
                        e.pkg = f[0].trim();
                        try {
                            e.type = Integer.parseInt(f[2].trim());
                        } catch (Throwable ignored) {
                            e.type = 1;
                        }
                    }
                }
            }
            if (e.pkg == null) e.pkg = DEFAULT_SERVER_PKG;
            entries.add(e);
        }
        String before = readWin(out, mainBinder, selfPkg);
        boolean done = false;
        for (SrvEntry e : entries) {
            if (done) break;
            out.add("---- 通道 " + e.id + "（pkg=" + e.pkg + " type=" + e.type + "）----");
            Events.log("CarProbe", "matrix channel", "id=" + e.id + " pkg=" + e.pkg + " type=" + e.type);
            BindHolder holder = null;
            IBinder b = null;
            String via = "";
            if (e.type == 1) {
                b = tryServiceManager(e.id, out);
                if (b != null) via = "ServiceManager(" + e.id + ")";
            }
            if (b == null) {
                holder = tryBind(ctx, e.pkg, out);
                if (holder != null && holder.binder != null) {
                    b = holder.binder;
                    via = "bindService(" + e.pkg + ")";
                }
            }
            if (b == null && e.type != 1) {
                b = tryServiceManager(e.id, out);
                if (b != null) via = "ServiceManager(" + e.id + ")";
            }
            if (b == null) {
                out.add("[" + e.id + "] 未连上，跳过");
                continue;
            }
            try {
                out.add("[" + e.id + "] 已连（" + via + "），开始写入实验");
                for (String caller : new String[]{selfPkg, CALLER_3D}) {
                    if (done) break;
                    for (int sync : new int[]{0, 1}) {
                        long t0 = System.currentTimeMillis();
                        String ret;
                        try {
                            ret = setData(b, caller, KEY_WINDOW_STATUS, OPEN_CRACK_VALUE, sync);
                        } catch (Throwable t) {
                            ret = "EX:" + Diag.safeText(t);
                        }
                        out.add("[" + e.id + "] set caller=" + caller + " sync=" + sync + " -> " + ret
                                + " (" + (System.currentTimeMillis() - t0) + "ms)");
                        Events.log("CarProbe", "matrix set", "channel=" + e.id + " caller=" + caller
                                + " sync=" + sync + " ret=" + ret);
                        boolean accepted = ret != null && !"false".equalsIgnoreCase(ret.trim()) && !ret.startsWith("EX:");
                        sleepQuiet(1200);
                        String after = readWin(out, b, caller);
                        boolean moved = before != null && after != null && !before.equals(after);
                        out.add("[" + e.id + "] 回读 " + (after == null ? "(null)" : after)
                                + "（写前 " + (before == null ? "(null)" : before) + "）值变化=" + moved);
                        if (accepted) {
                            out.add(">>> 命中可用写入路径：通道=" + e.id + " caller=" + caller + " sync=" + sync
                                    + " ret=" + ret + "（窗值" + (moved ? "已变化" : "未变化，值语义待标定") + "）");
                            LogX.i(TAG, "write matrix hit: channel=" + e.id + " caller=" + caller + " sync=" + sync + " ret=" + ret);
                            done = true;
                            break;
                        }
                    }
                }
            } finally {
                if (holder != null && holder.conn != null) {
                    try {
                        ctx.unbindService(holder.conn);
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        if (!done) {
            out.add("结论: 全部通道×调用方均未成功写入（ret=false 或异常）。SET_DATA 为 signature|privileged，"
                    + "服务端大概率按 Binder uid 拒绝第三方应用；请把本结果导出发给助手判断下一步（系统层白名单或其它协议）。");
        }
    }

    private static String readWin(List<String> out, IBinder b, String caller) {
        if (b == null) return null;
        try {
            String[] r = getData(b, caller, new String[]{KEY_WINDOW_STATUS});
            return (r != null && r.length > 0) ? r[0] : null;
        } catch (Throwable t) {
            out.add("回读失败: " + Diag.safeText(t));
            return null;
        }
    }

    /** 语义标定：每秒读取一次关键键，持续 durationMs；值变化就记录（时间点 + 键 + 旧→新）。 */
    private static void watchSemantics(IBinder b, String pkg, List<String> out, long durationMs) {
        out.add("---- 语义标定：每 1 秒读取一次，持续 " + (durationMs / 1000L) + " 秒。请在车内实际操作（开/关车窗、天窗、锁车等），变化会记录在下面 ----");
        LogX.i(TAG, "watch semantics start (" + (durationMs / 1000L) + "s)");
        String[] keys = {KEY_WINDOW_STATUS, KEY_DOOR_STATUS, KEY_DOOR_LOCK, KEY_SUNROOF, KEY_TRUNK, KEY_WINDOW_ACTION};
        String[] prev = new String[keys.length];
        long t0 = System.currentTimeMillis();
        int changes = 0;
        while (System.currentTimeMillis() - t0 < durationMs) {
            for (int i = 0; i < keys.length; i++) {
                try {
                    String[] r = getData(b, pkg, new String[]{keys[i]});
                    String v = (r != null && r.length > 0) ? r[0] : null;
                    if (v != null && !v.equals(prev[i])) {
                        double t = (System.currentTimeMillis() - t0) / 1000.0;
                        out.add(String.format(java.util.Locale.US, "t+%.1fs %s: %s -> %s", t, keys[i],
                                prev[i] == null ? "(初值)" : prev[i], v));
                        Events.log("CarProbe", "watch", "t+" + String.format(java.util.Locale.US, "%.1fs", t)
                                + " " + keys[i] + ": " + prev[i] + " -> " + v);
                        prev[i] = v;
                        changes++;
                    }
                } catch (Throwable ignored) {
                }
            }
            sleepQuiet(1000);
        }
        out.add("---- 语义标定结束：共记录 " + changes + " 次变化（用于确定各键数值含义） ----");
        LogX.i(TAG, "watch semantics end, changes=" + changes);
    }

    // ======================= 写+听标定 round7：控制命令键动作码 3..7 =======================

    private static void writeWatch(Context ctx, IBinder b, String selfPkg, List<String> out) {
        String caller = CALLER_3D;
        out.add("实验流程：伪装身份 " + caller + "，走已验证的控制命令键 " + KEY_WINDOW_ACTION
                + " = [区域,动作码]（transact5，round-4/5 实车验证 2=全开 1=关）。"
                + "先开窗，再逐个测动作码 3/4/5/6/7 并监听左前窗，寻找部分开度档位。"
                + "实验会让车窗反复移动，请确保安全，结束后自动关窗。");
        Events.log("CarProbe", "writeWatch", "caller=" + caller + " round=7 action3-7");

        String base = readWin(out, b, caller);
        int lf0 = winLf(base);
        out.add("初始窗值: " + (base == null ? "(null)" : base) + "（左前=" + (lf0 < 0 ? "?" : lf0) + "）");

        out.add("---- 预开窗：[0,2]（已验证=全开） ----");
        writeQuiet(b, caller, KEY_WINDOW_ACTION, "[0,2]", out);
        watchWin(b, caller, out, 12000);

        int[] codes = {3, 4, 5, 6, 7};
        for (int v : codes) {
            out.add("---- 动作码 " + v + "：[0," + v + "] ----");
            writeQuiet(b, caller, KEY_WINDOW_ACTION, "[0," + v + "]", out);
            String end = watchWin(b, caller, out, 10000);
            out.add("动作码 " + v + " 结束左前=" + (winLf(end) < 0 ? "?" : winLf(end)));
        }

        out.add("收尾：发 [0,1] 关回");
        writeQuiet(b, caller, KEY_WINDOW_ACTION, "[0,1]", out);
        watchWin(b, caller, out, 12000);
        out.add(">>> 请导出日志：按各动作码的左前变化判定语义，车控档位将按结果接成 关/缝/半开/全开。");
        LogX.i(TAG, "write watch round7 done");
    }

    /** 监听左前窗 ms 毫秒并记录变化（基线自读），返回结束窗值。 */
    private static String watchWin(IBinder b, String caller, List<String> out, long ms) {
        String prev = readWin(out, b, caller);
        out.add("监听基线: " + (prev == null ? "(null)" : prev) + "（左前=" + (winLf(prev) < 0 ? "?" : winLf(prev)) + "）");
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < ms) {
            String cur = readWin(out, b, caller);
            if (cur != null && !cur.equals(prev)) {
                double t = (System.currentTimeMillis() - t0) / 1000.0;
                out.add(String.format(java.util.Locale.US, "t+%.1fs %s -> %s（左前=%s）", t, prev, cur,
                        winLf(cur) < 0 ? "?" : String.valueOf(winLf(cur))));
                Events.log("CarProbe", "writeWatch watch", "t+" + String.format(java.util.Locale.US, "%.1fs", t)
                        + " " + prev + " -> " + cur);
                prev = cur;
            }
            sleepQuiet(1000);
        }
        return prev;
    }

    /** 写控制命令（transact5 setData，伪装身份；异常转文本不中断实验）。 */
    private static String writeQuiet(IBinder b, String caller, String key, String value, List<String> out) {
        try {
            String ret = setData(b, caller, key, value, 0);
            out.add("写(t5) -> " + ret);
            Events.log("CarProbe", "writeWatch set", "key=" + key + " value=" + value + " ret=" + ret);
            return ret;
        } catch (Throwable t) {
            String r = "EX:" + Diag.safeText(t);
            out.add("写失败: " + r);
            return r;
        }
    }

    /** "[a,b,c,d]" → 左前窗值；解析失败返回 -1。 */
    private static int winLf(String s) {
        if (s == null) return -1;
        int i = s.indexOf('['), j = s.indexOf(']');
        if (i < 0 || j <= i) return -1;
        int c = s.indexOf(',', i);
        if (c < 0 || c > j) return -1;
        try {
            return Integer.parseInt(s.substring(i + 1, c).trim());
        } catch (Throwable t) {
            return -1;
        }
    }
    // ======================= Binder 协议（反向自 IGwmAdapterService.aidl） =======================
    static String[] getData(IBinder b, String pkg, String[] ids) throws Exception {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(1);              // RequestData != null
            data.writeString(pkg);         // RequestData.packageName
            data.writeStringArray(ids);    // RequestData.ids
            data.writeStringArray(null);   // RequestData.values
            data.writeInt(1);              // RequestData.sync = 1
            data.writeBundle(null);        // RequestData.bundle
            boolean ok = b.transact(1, data, reply, 0);
            if (!ok) throw new IllegalStateException("transact(1) returned false");
            reply.readException();
            return reply.createStringArray();
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    static String setData(IBinder b, String pkg, String id, String value, int sync) throws Exception {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(DESCRIPTOR);
            data.writeInt(1);
            data.writeString(pkg);
            data.writeStringArray(new String[]{id});
            data.writeStringArray(new String[]{value});
            data.writeInt(sync);           // 0 = 异步（SDK setData），1 = 同步（SDK setDataSync）
            data.writeBundle(null);
            boolean ok = b.transact(5, data, reply, 0);
            if (!ok) throw new IllegalStateException("transact(5) returned false");
            reply.readException();
            return reply.readString();
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

}
