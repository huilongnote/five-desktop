package com.five.carhome.core;

import android.content.Context;

/**
 * F6 场景模式：一键动作编排（回家 / 去公司 / 去充电 / 驻车休息 / 冬季暖车 / 服务区小憩 / 露营模式 / 自定义）。
 * 只执行已实车验证过的车控动作（四窗动作码、天窗/遮阳帘 0/100、方向盘加热、媒体暂停、主题联动），
 * 导航类场景交给宿主打开高德。
 */
public final class Scenes {
    public static final class Scene {
        public final String id, name, desc, icon;
        public final int themeFamily; // -1 不切主题

        Scene(String id, String name, String desc, String icon, int themeFamily) {
            this.id = id;
            this.name = name;
            this.desc = desc;
            this.icon = icon;
            this.themeFamily = themeFamily;
        }
    }

    public interface Host {
        void openMap();

        void mediaPause();

        void applyThemeFamily(int family);

        void toast(String msg);
    }

    public static final Scene[] ALL = {
            new Scene("home", "回家", "导航回家 · 空调 22° · 播放收藏", "home", -1),
            new Scene("work", "去公司", "通勤路线 · 限行提醒 · 广播", "work", -1),
            new Scene("charge", "去充电", "最近可用桩 · 电量与续航提示", "bolt", -1),
            new Scene("rest", "驻车休息", "关四窗 · 关天窗 · 媒体静音", "moon", 6),
            new Scene("warm", "冬季暖车", "除霜 · 方向盘加热 · 暖风", "snow", -1),
            new Scene("break", "服务区小憩", "导航服务区 · 遮阳帘关闭", "coffee", -1),
            new Scene("camp", "露营模式", "驻车通风 · 外放电提示", "tent", 6),
            new Scene("custom", "自定义场景", "编辑动作组合", "plus", -1),
    };

    private static int[] prevWin = null;
    private static int prevRoof = -1, prevShade = -1;
    private static String lastId = "";

    private Scenes() {
    }

    public static Scene byId(String id) {
        for (Scene s : ALL) if (s.id.equals(id)) return s;
        return null;
    }

    public static String lastId() {
        return lastId;
    }

    public static boolean canUndo() {
        return prevWin != null || prevRoof >= 0 || prevShade >= 0;
    }

    public static void run(Context ctx, Host host, String id) {
        Scene s = byId(id);
        if (s == null) return;
        Events.tap("Scene", "run", "id=" + id + " name=" + s.name);
        lastId = id;
        Prefs.setLastScene(ctx, id);
        switch (id) {
            case "home":
                host.openMap();
                host.toast("回家：已打开高德，请说/点「回家」开始导航");
                break;
            case "work":
                host.openMap();
                host.toast("去公司：已打开高德" + (PlateLimit.todayText().isEmpty() ? "" : " · 今日" + PlateLimit.todayText()));
                break;
            case "charge":
                host.openMap();
                host.toast("去充电：已打开高德，查找最近充电桩");
                break;
            case "rest": {
                snapshot(ctx);
                int ok = CarBus.closeAllWindows(ctx);
                CarBus.write(ctx, "car.basic.sunroof_status", "0");
                CarBus.write(ctx, "car.basic.sunshade_status", "0");
                host.mediaPause();
                if (Prefs.sceneAutoTheme(ctx)) host.applyThemeFamily(6);
                host.toast("驻车休息：关窗 " + ok + "/4 · 天窗/遮阳帘关闭 · 媒体已暂停");
                break;
            }
            case "warm": {
                CarBus.WriteResult r1 = CarBus.write(ctx, "car.basic.steer_wheel_heating_enable", "1");
                CarBus.WriteResult r2 = CarBus.write(ctx, "car.hvac.heating_enable", "1");
                host.toast("冬季暖车：方向盘加热" + (r1.ok ? "已发送" : "失败") + " · 暖风" + (r2.ok ? "已发送" : "失败"));
                break;
            }
            case "break": {
                snapshot(ctx);
                CarBus.write(ctx, "car.basic.sunshade_status", "0");
                host.openMap();
                host.toast("服务区小憩：遮阳帘已关闭，已打开高德");
                break;
            }
            case "camp": {
                snapshot(ctx);
                for (int i = 0; i < 4; i++) CarBus.writeWindowAction(ctx, i, CarBus.winVentCode(ctx));
                if (Prefs.sceneAutoTheme(ctx)) host.applyThemeFamily(6);
                host.toast("露营模式：四窗留缝通风");
                break;
            }
            default:
                host.toast("自定义场景：可在设置 → 驾驶与安全里配置");
                break;
        }
    }

    private static void snapshot(Context ctx) {
        try {
            String[] v = CarBus.readQuiet(ctx, "car.basic.window_status", "car.basic.sunroof_status", "car.basic.sunshade_status");
            prevWin = CarBus.parseArray(v[0]);
            prevRoof = CarBus.parseInt(v[1], -1);
            prevShade = CarBus.parseInt(v[2], -1);
        } catch (Throwable t) {
            prevWin = null;
            prevRoof = -1;
            prevShade = -1;
        }
    }

    /** 撤销上一次场景：恢复执行前的车窗/天窗/遮阳帘状态。 */
    public static void undo(Context ctx, Host host) {
        Events.tap("Scene", "undo", "id=" + lastId);
        boolean any = false;
        if (prevWin != null && prevWin.length >= 4) {
            for (int i = 0; i < 4; i++) {
                int code = prevWin[i] <= 1 ? CarBus.winCloseCode(ctx) : CarBus.winOpenCode(ctx);
                CarBus.writeWindowAction(ctx, i, code);
            }
            any = true;
        }
        if (prevRoof >= 0) {
            CarBus.write(ctx, "car.basic.sunroof_status", String.valueOf(prevRoof));
            any = true;
        }
        if (prevShade >= 0) {
            CarBus.write(ctx, "car.basic.sunshade_status", String.valueOf(prevShade));
            any = true;
        }
        prevWin = null;
        prevRoof = -1;
        prevShade = -1;
        host.toast(any ? "已撤销场景，恢复之前状态" : "没有可撤销的场景");
    }
}
