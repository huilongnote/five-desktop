package com.five.carhome.core;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 车辆状态轮询（F1 行驶状态感知 / F2 大灯 / P06 车辆状态）：
 * 每 2 秒静默读一次 GWM Adapter 的挡位、车速、大灯、续航、电量、胎压、里程、温度、车门等键；
 * 读不到就保持 -1 / 空，界面不显示假数据。原始值变化时写一行日志（供导出排查）。
 */
public final class DriveState {
    public interface Listener {
        void onChanged();
    }

    public static final class State {
        public boolean connected;
        public int speed = -1;
        public int gear = -1;
        public String gearText = "";
        public boolean driving;
        public boolean headlight;
        public int rangeKm = -1;
        public int fuelRangeKm = -1;
        public int evRangeKm = -1;
        public int fuelPct = -1;
        public int batteryPct = -1;
        public String tireRaw = null;
        public int outsideTemp = -999;
        public int insideTemp = -999;
        public int totalOdometer = -1;
        public String doorRaw = null;
        public int trunk = -1;
        public int handBrake = -1;
        public int charging = -1;
        public int chargeGun = -1;
        public long at;
    }

    private static final String K_GEAR = "car.basic.gear_status";
    private static final String K_SPEED = "car.basic.ivi_vehicle_speed";
    private static final String K_LOW = "car.basic.low_beam_light_status";
    private static final String K_HIGH = "car.basic.high_beam_light_status";
    private static final String K_RANGE = "car.basic.remain_odometer";
    private static final String K_FUEL_RANGE = "car.ev_info.fuel_mode_remain_odometer";
    private static final String K_EV_RANGE = "car.ev_info.electric_mode_remain_odometer";
    private static final String K_FUEL = "car.basic.remain_fuel_percentage";
    private static final String K_BATT = "car.ev_info.cur_battery_power_percentage";
    private static final String K_TIRE = "car.basic.tpms_status";
    private static final String K_TEMP = "car.basic.outside_temp";
    private static final String K_INSIDE = "car.basic.inside_temp";
    private static final String K_ODO = "car.basic.total_odometer";
    private static final String K_DOOR = "car.basic.door_status";
    private static final String K_TRUNK = "car.basic.trunk_status";
    private static final String K_HANDBRAKE = "car.basic.hand_brake_status";
    private static final String K_CHARGE = "car.ev_info.charging_state";
    private static final String K_GUN = "car.ev_info.charging_gun_conn_state";
    private static final String[] KEYS = {K_GEAR, K_SPEED, K_LOW, K_HIGH, K_RANGE, K_FUEL_RANGE, K_EV_RANGE,
            K_FUEL, K_BATT, K_TIRE, K_TEMP, K_INSIDE, K_ODO, K_DOOR, K_TRUNK, K_HANDBRAKE, K_CHARGE, K_GUN};

    private static final Pattern NUM = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    private static final State S = new State();
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static boolean running = false;
    private static Context appCtx;
    private static Listener listener;
    private static Thread worker;
    private static String lastRaw = "";

    private DriveState() {
    }

    public static State get() {
        return S;
    }

    public static void setListener(Listener l) {
        listener = l;
    }

    public static synchronized void start(Context c) {
        appCtx = c.getApplicationContext();
        if (running) return;
        running = true;
        H.postDelayed(poll, 400);
    }

    public static synchronized void stop() {
        running = false;
        H.removeCallbacks(poll);
    }

    private static final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            final Context ctx = appCtx;
            if (ctx == null) return;
            if (worker == null || !worker.isAlive()) {
                worker = new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            final String[] v = CarBus.readQuiet(ctx, KEYS);
                            H.post(new Runnable() {
                                @Override
                                public void run() {
                                    apply(v);
                                }
                            });
                        } catch (Throwable t) {
                            LogX.w("Drive", "poll failed: " + Diag.safeText(t));
                        }
                    }
                }, "five-drive");
                worker.start();
            }
            H.postDelayed(this, 2000);
        }
    };

    private static void apply(String[] v) {
        if (v == null || v.length < KEYS.length) return;
        StringBuilder rb = new StringBuilder();
        for (int i = 0; i < KEYS.length; i++) {
            rb.append(KEYS[i]).append('=').append(v[i] == null ? "null" : v[i]).append("; ");
        }
        String raw = rb.toString();
        if (!raw.equals(lastRaw)) {
            lastRaw = raw;
            LogX.i("Drive", "raw " + raw);
        }
        boolean changed = false;
        boolean connected = v[0] != null || v[1] != null || v[2] != null;
        if (S.connected != connected) {
            S.connected = connected;
            changed = true;
        }
        int gear = CarBus.parseInt(v[0], -1);
        if (gear != S.gear) {
            S.gear = gear;
            S.gearText = gearText(gear);
            changed = true;
        }
        int speed = CarBus.parseInt(v[1], -1);
        if (speed != S.speed) {
            S.speed = speed;
            changed = true;
        }
        boolean light = CarBus.parseInt(v[2], 0) == 1 || CarBus.parseInt(v[3], 0) == 1;
        if (light != S.headlight) {
            S.headlight = light;
            changed = true;
        }
        int range = num(v[4], -1);
        if (range != S.rangeKm) {
            S.rangeKm = range;
            changed = true;
        }
        int fuelRange = num(v[5], -1);
        if (fuelRange != S.fuelRangeKm) {
            S.fuelRangeKm = fuelRange;
            changed = true;
        }
        int evRange = num(v[6], -1);
        if (evRange != S.evRangeKm) {
            S.evRangeKm = evRange;
            changed = true;
        }
        int fuel = num(v[7], -1);
        if (fuel != S.fuelPct) {
            S.fuelPct = fuel;
            changed = true;
        }
        int batt = num(v[8], -1);
        if (batt != S.batteryPct) {
            S.batteryPct = batt;
            changed = true;
        }
        if (v[9] != null && !v[9].equals(S.tireRaw)) {
            S.tireRaw = v[9];
            changed = true;
        }
        int temp = temp(v[10]);
        if (temp != S.outsideTemp) {
            S.outsideTemp = temp;
            changed = true;
        }
        int inside = temp(v[11]);
        if (inside != S.insideTemp) {
            S.insideTemp = inside;
            changed = true;
        }
        int odo = num(v[12], -1);
        if (odo != S.totalOdometer) {
            S.totalOdometer = odo;
            changed = true;
        }
        if (v[13] != null && !v[13].equals(S.doorRaw)) {
            S.doorRaw = v[13];
            changed = true;
        }
        int trunk = num(v[14], -1);
        if (trunk != S.trunk) {
            S.trunk = trunk;
            changed = true;
        }
        int handBrake = num(v[15], -1);
        if (handBrake != S.handBrake) {
            S.handBrake = handBrake;
            changed = true;
        }
        int charging = num(v[16], -1);
        if (charging != S.charging) {
            S.charging = charging;
            changed = true;
        }
        int gun = num(v[17], -1);
        if (gun != S.chargeGun) {
            S.chargeGun = gun;
            changed = true;
        }
        boolean driving = computeDriving();
        if (driving != S.driving) {
            S.driving = driving;
            changed = true;
            Events.log("Drive", "driving", "driving=" + driving + " gear=" + S.gear + " speed=" + S.speed);
        }
        S.at = System.currentTimeMillis();
        if (changed && listener != null) listener.onChanged();
    }

    /** 解析数字（支持 "-1"、"52"、"52.0"、"[52]" 等）；负数视为不可用返回 def。 */
    private static int num(String s, int def) {
        if (s == null) return def;
        String t = s.trim();
        if (t.isEmpty() || "null".equalsIgnoreCase(t)) return def;
        try {
            int v = (int) Math.round(Double.parseDouble(t));
            return v < 0 ? def : v;
        } catch (Throwable ignored) {
        }
        try {
            Matcher m = NUM.matcher(t);
            if (m.find()) {
                int v = (int) Math.round(Double.parseDouble(m.group()));
                return v < 0 ? def : v;
            }
        } catch (Throwable ignored) {
        }
        return def;
    }

    /** 温度：-1001 / 65535 为不可用；-1°C 是合法温度。 */
    private static int temp(String s) {
        if (s == null) return -999;
        String t = s.trim();
        if (t.isEmpty() || "null".equalsIgnoreCase(t)) return -999;
        try {
            int v = (int) Math.round(Double.parseDouble(t));
            if (v == -1001 || v == 65535 || v < -100 || v > 100) return -999;
            return v;
        } catch (Throwable ignored) {
        }
        try {
            Matcher m = NUM.matcher(t);
            if (m.find()) {
                int v = (int) Math.round(Double.parseDouble(m.group()));
                if (v == -1001 || v == 65535 || v < -100 || v > 100) return -999;
                return v;
            }
        } catch (Throwable ignored) {
        }
        return -999;
    }

    /** 胎压/胎温数组：[前左压,前左温, 前右压,前右温, 后左压,后左温, 后右压,后右温]；不可用返回 null。 */
    public static float[] tireArray(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.startsWith("[")) s = s.substring(1);
        if (s.endsWith("]")) s = s.substring(0, s.length() - 1);
        String[] parts = s.split(",");
        if (parts.length < 8) return null;
        float[] out = new float[8];
        for (int i = 0; i < 8; i++) {
            try {
                out[i] = Float.parseFloat(parts[i].trim());
            } catch (Throwable t) {
                out[i] = -1f;
            }
        }
        return out;
    }

    /** 胎压（kPa），不可用返回 -1。idx: 0 前左 / 1 前右 / 2 后左 / 3 后右。 */
    public static float tirePressure(int idx) {
        float[] a = tireArray(S.tireRaw);
        if (a == null) return -1f;
        float v = a[idx * 2];
        return v <= 0f ? -1f : v;
    }

    /** 胎温（°C），不可用返回 -1001。 */
    public static float tireTemp(int idx) {
        float[] a = tireArray(S.tireRaw);
        if (a == null) return -1001f;
        float v = a[idx * 2 + 1];
        if (v <= -1000f || v < -60f || v > 120f) return -1001f;
        return v;
    }

    /** 车门数组：[左前,右前,左后,右后,引擎盖,后备箱]；0 关 1 开，不可用返回 null。 */
    public static int[] doorArray() {
        if (S.doorRaw == null) return null;
        String s = S.doorRaw.trim();
        if (s.startsWith("[")) s = s.substring(1);
        if (s.endsWith("]")) s = s.substring(0, s.length() - 1);
        String[] parts = s.split(",");
        if (parts.length < 4) return null;
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].trim());
            } catch (Throwable t) {
                out[i] = -1;
            }
        }
        return out;
    }

    /** 最近一次原始读取值（供导出排查）。 */
    public static String rawSummary() {
        return lastRaw;
    }

    /** 挡位值 → 文本（GWM_TGS_LEVER 经 tgsFuelCodeTable 映射：3=P、2=D、5=R、0=N、21=D）。 */
    public static String gearText(int gear) {
        switch (gear) {
            case 3: return "P";
            case 2: return "D";
            case 5: return "R";
            case 0: return "N";
            case 21: return "D";
            default: return "";
        }
    }

    private static boolean computeDriving() {
        if (appCtx != null && Prefs.manualDriving(appCtx)) return true;
        if (S.speed > 3) return true;
        return S.gear == 2 || S.gear == 5 || S.gear == 21;
    }

    /** 行车锁是否生效（设置里可关）。 */
    public static boolean locked() {
        return appCtx != null && Prefs.drivingLock(appCtx) && S.driving;
    }

    public static String gearPill() {
        if (!S.gearText.isEmpty()) {
            if ("P".equals(S.gearText)) return "P 挡 · 驻车";
            if ("D".equals(S.gearText)) return "D 挡 · 行驶";
            if ("R".equals(S.gearText)) return "R 挡 · 倒车";
            return S.gearText + " 挡";
        }
        if (S.speed >= 0) return "车速 " + S.speed + " km/h";
        return "状态未知";
    }
}
