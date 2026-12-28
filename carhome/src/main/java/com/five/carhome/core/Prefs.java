package com.five.carhome.core;

import android.content.Context;
import android.content.SharedPreferences;

/** 桌面自己的偏好设置（应用私有）。 */
public final class Prefs {
    private static final String NAME = "five_home";

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    /** 0 = 跟随系统，1 = 夜间，2 = 日间 */
    public static int themeMode(Context c) {
        return sp(c).getInt("theme_mode", 0);
    }

    public static void setThemeMode(Context c, int v) {
        sp(c).edit().putInt("theme_mode", v).apply();
    }

    /** 主题家族 0..6（山河/青瓷/大漠/冰川/越野/琥珀夜驾/森野）。 */
    public static int themeFamily(Context c) {
        int v = sp(c).getInt("theme_family", 0);
        return (v >= 0 && v < Theme.FAMILY_COUNT) ? v : 0;
    }

    public static void setThemeFamily(Context c, int v) {
        if (v < 0 || v >= Theme.FAMILY_COUNT) v = 0;
        sp(c).edit().putInt("theme_family", v).apply();
    }

    /** 车牌尾号（限行提醒用；空串 = 关闭）。 */
    public static String plateTail(Context c) {
        String v = sp(c).getString("plate_tail", "");
        return v == null ? "" : v;
    }

    public static void setPlateTail(Context c, String v) {
        sp(c).edit().putString("plate_tail", v == null ? "" : v.trim()).apply();
    }

    /** 行车锁：D/R 挡或车速 > 3km/h 时锁定复杂操作（默认开）。 */
    public static boolean drivingLock(Context c) {
        return sp(c).getBoolean("driving_lock", true);
    }

    public static void setDrivingLock(Context c, boolean v) {
        sp(c).edit().putBoolean("driving_lock", v).apply();
    }

    /** 手动行驶模式（挡位/车速都读不到时的兜底开关）。 */
    public static boolean manualDriving(Context c) {
        return sp(c).getBoolean("manual_driving", false);
    }

    public static void setManualDriving(Context c, boolean v) {
        sp(c).edit().putBoolean("manual_driving", v).apply();
    }

    /** 场景联动主题（驻车休息/露营自动切森野）。 */
    public static boolean sceneAutoTheme(Context c) {
        return sp(c).getBoolean("scene_auto_theme", true);
    }

    public static void setSceneAutoTheme(Context c, boolean v) {
        sp(c).edit().putBoolean("scene_auto_theme", v).apply();
    }

    /** 最近一次执行的场景 id（空 = 无）。 */
    public static String lastScene(Context c) {
        String v = sp(c).getString("last_scene", "");
        return v == null ? "" : v;
    }

    public static void setLastScene(Context c, String v) {
        sp(c).edit().putString("last_scene", v == null ? "" : v).apply();
    }

    /** 安全区上边额外微调（像素，可为负） */
    public static int safeTop(Context c) {
        return sp(c).getInt("safe_top", 0);
    }

    public static void setSafeTop(Context c, int v) {
        sp(c).edit().putInt("safe_top", v).apply();
    }

    /** 安全区下边额外微调（像素，可为负） */
    public static int safeBottom(Context c) {
        return sp(c).getInt("safe_bottom", 0);
    }

    public static void setSafeBottom(Context c, int v) {
        sp(c).edit().putInt("safe_bottom", v).apply();
    }

    /** 地图插件视图候选类（"" = 自动按顺序尝试） */
    public static String mapCandidate(Context c) {
        String v = sp(c).getString("map_candidate", "");
        return v == null ? "" : v;
    }

    public static void setMapCandidate(Context c, String v) {
        sp(c).edit().putString("map_candidate", v == null ? "" : v).apply();
    }

    public static boolean isReconnectRequested(Context c) {
        return sp(c).getBoolean("need_reconnect", false);
    }

    public static void requestReconnect(Context c) {
        sp(c).edit().putBoolean("need_reconnect", true).apply();
    }

    public static void clearReconnect(Context c) {
        sp(c).edit().putBoolean("need_reconnect", false).apply();
    }

    /** 最近一次车控探针结果（文本），用于跨进程/重启后在设置页与导出日志里回看。 */
    public static String carProbeText(Context c) {
        String v = sp(c).getString("car_probe_text", "");
        return v == null ? "" : v;
    }

    public static void setCarProbeText(Context c, String v) {
        sp(c).edit().putString("car_probe_text", v == null ? "" : v).apply();
    }

    /** 车窗动作码标定存档："open=N;close=M;precise=0/1"（precise=1 表示 precise 键按百分比定位有效）。 */
    public static String carWinCodes(Context c) {
        String v = sp(c).getString("car_win_codes", "");
        return v == null ? "" : v;
    }

    public static void setCarWinCodes(Context c, String v) {
        sp(c).edit().putString("car_win_codes", v == null ? "" : v).apply();
    }

    /** 桌面布局：0 = 经典版，1 = 宽版（4:2 地图 + 底部音乐条），2 = 竖版（2:3 地图 + 中间音乐）。 */
    public static int uiLayout(Context c) {
        int v = sp(c).getInt("ui_layout", 1);
        return (v >= 1 && v <= 5) ? v : 1;
    }

    public static void setUiLayout(Context c, int v) {
        if (v < 1 || v > 5) v = 1;
        sp(c).edit().putInt("ui_layout", v).apply();
    }

    /** 车模卡车身颜色（RRGGBB，不含 #）。 */
    public static String carModelColor(Context c) {
        String v = sp(c).getString("car_model_color", "");
        return v == null || v.isEmpty() ? "F2F4F7" : v;
    }

    public static void setCarModelColor(Context c, String hex) {
        sp(c).edit().putString("car_model_color", hex).apply();
    }

    public static String uiLayoutName(int v) {
        if (v == 2) return "竖版 2:3";
        if (v == 3) return "全屏";
        if (v == 4) return "半屏 2:2";
        if (v == 5) return "横条 2:1";
        return "宽版 4:2";
    }

    /** 自定义快捷入口（行格式：kind|pkg|cls|label；kind=act 或 app）。空串表示使用默认。 */
    public static String quickItems(Context c) {
        String v = sp(c).getString("quick_items", "");
        return v == null ? "" : v;
    }

    public static void setQuickItems(Context c, String v) {
        sp(c).edit().putString("quick_items", v == null ? "" : v).apply();
    }
}
