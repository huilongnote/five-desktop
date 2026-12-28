package com.five.carhome.core;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

/**
 * 车机系统桌面风格（Settings.Global "home_type"）的读取与切换。
 *
 * 取值（取自原厂 Launcher 的 LauncherModel.LauncherType）：
 *   0 = 地图桌面：高德作为原厂桌面的壁纸层挂载，此时高德 MapMainActivity 不会独立显示
 *   1 = 3D 桌面：原厂桌面内嵌 com.gwm.app.launcher3d
 *   2 = 壁纸桌面
 *
 * 切换走原厂 launcher 导出的 ContentProvider（与原厂桌面上的切换开关同一通道，无权限校验）：
 *   uri    content://com.android.launcher3.widgets.controller
 *   method setLauncherHomeType
 *   extras change_type=2（永久切换）、home_type=目标值
 */
public final class SystemHome {
    public static final int MAP = 0;
    public static final int VEHICLE_3D = 1;
    public static final int WALLPAPER = 2;

    private static final String KEY = "home_type";
    private static final Uri PROVIDER = Uri.parse("content://com.android.launcher3.widgets.controller");
    private static final String METHOD = "setLauncherHomeType";

    private SystemHome() {
    }

    /** 读取当前 home_type；读不到时返回负数。 */
    public static int current(Context ctx) {
        try {
            return Settings.Global.getInt(ctx.getContentResolver(), KEY, -1);
        } catch (Throwable t) {
            LogX.w("SystemHome", "read home_type failed: " + Diag.safeText(t));
            return -2;
        }
    }

    public static String name(int v) {
        switch (v) {
            case MAP:
                return "地图桌面";
            case VEHICLE_3D:
                return "3D 桌面";
            case WALLPAPER:
                return "壁纸桌面";
            default:
                return "未知(" + v + ")";
        }
    }

    public static String describe(Context ctx) {
        int v = current(ctx);
        return "home_type=" + v + "（" + name(v) + "）";
    }

    /**
     * 请求切换到指定桌面风格。
     * 返回 null 表示请求已被原厂 launcher 接受（它会写出 home_type 并拉起原厂桌面显示新风格）；
     * 否则返回失败原因。
     */
    public static String switchTo(Context ctx, int type) {
        String result;
        try {
            ContentResolver cr = ctx.getContentResolver();
            boolean direct = false;
            try {
                direct = Settings.Global.putInt(cr, KEY, type);
            } catch (Throwable ignored) {
            }
            if (direct && current(ctx) == type) {
                LogX.i("SystemHome", "switchTo " + type + " (" + name(type) + ") -> ok (direct)");
                return null;
            }
            Bundle b = new Bundle();
            b.putInt("change_type", 2);
            b.putInt("home_type", type);
            Bundle r = cr.call(PROVIDER, METHOD, null, b);
            if (r != null && r.containsKey("error_code")) {
                result = "原厂桌面返回错误码 " + r.getInt("error_code", -1);
            } else {
                result = null;
            }
        } catch (Throwable t) {
            result = Diag.safeText(t);
        }
        LogX.i("SystemHome", "switchTo " + type + " (" + name(type) + ") -> "
                + (result == null ? "ok" : "fail: " + result));
        return result;
    }
}
