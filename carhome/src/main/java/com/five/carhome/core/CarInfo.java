package com.five.carhome.core;

import android.content.Context;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 车辆信息总览（设置 → 车辆信息）：集中列出 GWM Adapter 能读到的全部车况键，
 * 每项给出格式化后的可读值与原始返回值，供查看与排查。
 */
public final class CarInfo {
    public static final class Item {
        public final String group;
        public final String label;
        public final String key;
        public final String fmt;

        Item(String group, String label, String key, String fmt) {
            this.group = group;
            this.label = label;
            this.key = key;
            this.fmt = fmt;
        }
    }

    public static final Item[] ITEMS = {
            new Item("行驶状态", "挡位", "car.basic.gear_status", "gear"),
            new Item("行驶状态", "车速", "car.basic.ivi_vehicle_speed", "kmh"),
            new Item("行驶状态", "近光灯", "car.basic.low_beam_light_status", "onoff"),
            new Item("行驶状态", "远光灯", "car.basic.high_beam_light_status", "onoff"),
            new Item("行驶状态", "左转向灯", "car.basic.left_turn_light_status", "onoff"),
            new Item("行驶状态", "右转向灯", "car.basic.right_turn_light_status", "onoff"),
            new Item("行驶状态", "手刹", "car.basic.hand_brake_status", "brake"),
            new Item("行驶状态", "EPB 状态", "car.basic.epb_state", "raw"),
            new Item("行驶状态", "车门", "car.basic.door_status", "door"),
            new Item("行驶状态", "后备箱", "car.basic.trunk_status", "trunk"),
            new Item("行驶状态", "门锁状态", "car.basic.door_lock_status", "raw"),
            new Item("行驶状态", "电源模式", "car.basic.power_mode", "raw"),
            new Item("行驶状态", "安全带", "car.basic.seat_belt_warning", "raw"),

            new Item("能耗与续航", "总续航", "car.basic.remain_odometer", "km"),
            new Item("能耗与续航", "燃油续航", "car.ev_info.fuel_mode_remain_odometer", "km"),
            new Item("能耗与续航", "纯电续航", "car.ev_info.electric_mode_remain_odometer", "km"),
            new Item("能耗与续航", "油量", "car.basic.remain_fuel_percentage", "pct"),
            new Item("能耗与续航", "电量", "car.ev_info.cur_battery_power_percentage", "pct"),
            new Item("能耗与续航", "总里程", "car.basic.total_odometer", "km"),
            new Item("能耗与续航", "平均油耗", "car.basic.avg_fuel_hundred_km_consumption", "raw"),
            new Item("能耗与续航", "平均电耗", "car.basic.avg_ev_hundred_km_consumption", "raw"),
            new Item("能耗与续航", "累计行驶时间", "car.basic.accumulated_drivetime", "raw"),

            new Item("轮胎", "前左胎压 / 胎温", "car.basic.tpms_status", "tire0"),
            new Item("轮胎", "前右胎压 / 胎温", "car.basic.tpms_status", "tire1"),
            new Item("轮胎", "后左胎压 / 胎温", "car.basic.tpms_status", "tire2"),
            new Item("轮胎", "后右胎压 / 胎温", "car.basic.tpms_status", "tire3"),
            new Item("轮胎", "胎压报警", "car.basic.tirepress_warning", "raw"),
            new Item("轮胎", "胎温报警", "car.basic.tiretemp_warning", "raw"),
            new Item("轮胎", "胎压单位", "car.basic.tpms_units", "raw"),

            new Item("温度", "车外温度", "car.basic.outside_temp", "temp"),
            new Item("温度", "车内温度", "car.basic.inside_temp", "temp"),
            new Item("温度", "空调温度", "car.hvac.driver_temperature", "raw"),

            new Item("充电", "充电状态", "car.ev_info.charging_state", "charge"),
            new Item("充电", "充电枪", "car.ev_info.charging_gun_conn_state", "gun"),
            new Item("充电", "剩余充电时间", "car.ev_info.charge_remaining_time", "raw"),

            new Item("车身与车窗", "四窗", "car.basic.window_status", "window"),
            new Item("车身与车窗", "天窗", "car.basic.sunroof_status", "sunroof"),
            new Item("车身与车窗", "遮阳帘", "car.basic.sunshade_status", "shade"),
            new Item("车身与车窗", "后视镜折叠", "car.drive.setting.outside_view_mirror_fold_state", "fold"),
            new Item("车身与车窗", "充电口盖", "car.ev.setting.charging_flap_enable", "raw"),
            new Item("车身与车窗", "方向盘加热", "car.basic.steer_wheel_heating_enable", "onoff"),
    };

    private static final Pattern NUM = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    private CarInfo() {
    }

    /** 读取全部键（一次 transact），返回与 ITEMS 等长的原始值数组。 */
    public static String[] readAll(Context ctx) {
        String[] keys = new String[ITEMS.length];
        for (int i = 0; i < ITEMS.length; i++) keys[i] = ITEMS[i].key;
        return CarBus.readQuiet(ctx, keys);
    }

    /** 原始值展示文本。 */
    public static String rawText(String raw) {
        if (raw == null) return "null";
        String s = raw.trim();
        return s.isEmpty() ? "(空)" : s;
    }

    /** 格式化值；读不到返回 "—"。 */
    public static String format(Item it, String raw) {
        String s = raw == null ? null : raw.trim();
        if (s == null || s.isEmpty() || "null".equalsIgnoreCase(s)) return "—";
        Integer v = intVal(s);
        switch (it.fmt) {
            case "gear": {
                if (v == null) return "—";
                String t = DriveState.gearText(v);
                return t.isEmpty() ? "—" : t + " 挡";
            }
            case "kmh":
                return v == null || v < 0 ? "—" : v + " km/h";
            case "onoff":
                if (v == null) return "—";
                return v == 1 ? "开" : (v == 0 ? "关" : "值 " + v);
            case "brake":
                if (v == null) return "—";
                if (v == 0) return "已松开";
                if (v == 1) return "已拉起";
                if (v == 2) return "未知";
                return "—";
            case "door": {
                int[] a = CarBus.parseArray(s);
                if (a == null) return "—";
                String[] names = {"左前门", "右前门", "左后门", "右后门", "引擎盖", "后备箱"};
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < a.length && i < names.length; i++) {
                    if (a[i] == 1) {
                        if (sb.length() > 0) sb.append(" · ");
                        sb.append(names[i]).append(" 开");
                    }
                }
                return sb.length() == 0 ? "全部关闭" : sb.toString();
            }
            case "trunk":
                if (v == null) return "—";
                if (v == 0) return "已关闭";
                if (v == 1) return "已打开";
                return "—";
            case "km":
                return v == null || v < 0 ? "—" : v + " km";
            case "pct":
                return v == null || v < 0 ? "—" : v + " %";
            case "temp":
                if (v == null || v == -1001 || v == 65535 || v < -100 || v > 100) return "—";
                return v + " °C";
            case "tire0":
            case "tire1":
            case "tire2":
            case "tire3": {
                int idx = it.fmt.charAt(4) - '0';
                float[] a = DriveState.tireArray(s);
                if (a == null) return "—";
                float pr = a[idx * 2];
                float tp = a[idx * 2 + 1];
                StringBuilder sb = new StringBuilder();
                if (pr > 0f) sb.append(Math.round(pr)).append(" kPa");
                if (tp > -60f && tp < 120f) {
                    if (sb.length() > 0) sb.append(" · ");
                    sb.append(Math.round(tp)).append(" °C");
                }
                return sb.length() == 0 ? "—" : sb.toString();
            }
            case "charge":
                if (v == null) return "—";
                if (v == 0) return "未充电";
                if (v == 1) return "充电中";
                if (v == 2) return "充电完成";
                return "—";
            case "gun":
                if (v == null || v < 0) return "—";
                return v == 0 ? "未连接" : "已连接";
            case "window": {
                int[] a = CarBus.parseArray(s);
                if (a == null) return "—";
                String[] names = {"左前", "右前", "左后", "右后"};
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < a.length && i < 4; i++) {
                    if (a[i] > 1) {
                        if (sb.length() > 0) sb.append(" · ");
                        sb.append(names[i]).append(" ").append(winText(a[i]));
                    }
                }
                return sb.length() == 0 ? "全部关闭" : sb.toString();
            }
            case "sunroof":
                if (v == null || v < 0) return "—";
                if (v == 200 || v == 0) return "已关闭";
                return "开 " + v + "%";
            case "shade":
                return v == null || v < 0 ? "—" : v + " %";
            case "fold":
                if (v == null) return "—";
                if (v == 0) return "展开";
                if (v == 1) return "折叠";
                return "—";
            default:
                return s;
        }
    }

    private static String winText(int v) {
        if (v <= 1) return "关闭";
        if (v == 2) return "全开";
        if (v == 17) return "留缝";
        if (v == 15) return "半开";
        return "开 " + v + "%";
    }

    private static Integer intVal(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty() || "null".equalsIgnoreCase(t)) return null;
        try {
            return (int) Math.round(Double.parseDouble(t));
        } catch (Throwable ignored) {
        }
        Matcher m = NUM.matcher(t);
        if (m.find()) {
            try {
                return (int) Math.round(Double.parseDouble(m.group()));
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
