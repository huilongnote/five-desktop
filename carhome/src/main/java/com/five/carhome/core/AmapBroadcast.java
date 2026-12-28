package com.five.carhome.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 高德车机版（AmapAuto）标准广播协议接入（F3）：
 * 监听 AUTONAVI_STANDARD_BROADCAST_SEND，解析
 *   10001 引导信息（转向图标/距离/路名/ETA/车速/限速）
 *   13012 车道线 JSON（EXTRA_DRIVE_WAY）
 *   60073 红绿灯倒计时（trafficLightStatus / redLightCountDownSeconds / lightsData）
 *   10019 地图状态（EXTRA_STATE）
 *   10017 大灯状态、10073/10018 ACC ON/OFF
 * 任何一项拿不到数据就整条隐藏（valid=false），不显示假数据。
 */
public final class AmapBroadcast {
    public static final String ACTION_SEND = "AUTONAVI_STANDARD_BROADCAST_SEND";
    public static final String ACTION_RECV = "AUTONAVI_STANDARD_BROADCAST_RECV";

    public interface Listener {
        void onNavChanged();
        void onLaneChanged();
        void onLightChanged();
        void onMapState(int state);
        void onHeadlight(boolean on);
        void onAcc(boolean on);
    }

    public static final class Lane {
        public int number;
        public int icon;
        public boolean recommend;
    }

    public static final class NavState {
        public boolean valid;
        public int icon;
        public int segDis;
        public String segDisText = "";
        public String road = "";
        public int remainDis;
        public int remainTimeSec;
        public String remainDisText = "";
        public String remainTimeText = "";
        public String etaText = "";
        public int speed = -1;
        public int limit = -1;
        public String dest = "";
        public int type = -1;
        public long at;
    }

    public static final class LightState {
        public boolean valid;
        public int status = -1; // 1 红 4 绿 -1 无灯
        public int countdown = -1;
        public long at;
    }

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final NavState NAV = new NavState();
    private static final LightState LIGHT = new LightState();
    private static final List<Lane> LANES = new ArrayList<>();
    private static boolean laneValid = false;
    private static long laneAt = 0;
    private static int mapState = -1;
    private static boolean accOn = false;
    private static boolean headlightOn = false;
    private static boolean registered = false;
    private static Context appCtx;
    private static Listener listener;
    private static BroadcastReceiver receiver;

    private AmapBroadcast() {
    }

    public static NavState nav() {
        return NAV;
    }

    public static LightState light() {
        return LIGHT;
    }

    public static List<Lane> lanes() {
        return LANES;
    }

    public static boolean laneValid() {
        return laneValid && SystemClock.elapsedRealtime() - laneAt < 15000;
    }

    public static int mapState() {
        return mapState;
    }

    public static boolean accOn() {
        return accOn;
    }

    public static boolean headlightOn() {
        return headlightOn;
    }

    public static boolean navValid() {
        return NAV.valid && SystemClock.elapsedRealtime() - NAV.at < 20000;
    }

    public static boolean lightValid() {
        return LIGHT.valid && SystemClock.elapsedRealtime() - LIGHT.at < 10000;
    }

    public static void setListener(Listener l) {
        listener = l;
    }

    public static synchronized void start(Context c) {
        if (registered) return;
        appCtx = c.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                try {
                    handle(intent);
                } catch (Throwable t) {
                    LogX.w("Amap", "handle broadcast failed: " + Diag.safeText(t));
                }
            }
        };
        IntentFilter f = new IntentFilter(ACTION_SEND);
        try {
            appCtx.registerReceiver(receiver, f);
            registered = true;
            Events.log("Nav", "broadcast", "registered " + ACTION_SEND);
        } catch (Throwable t) {
            LogX.w("Amap", "registerReceiver failed: " + Diag.safeText(t));
        }
    }

    public static synchronized void stop() {
        if (!registered || appCtx == null) return;
        try {
            appCtx.unregisterReceiver(receiver);
        } catch (Throwable ignored) {
        }
        registered = false;
    }

    private static int i(Intent it, String key, int def) {
        try {
            if (it.hasExtra(key)) {
                Object o = it.getExtras().get(key);
                if (o instanceof Number) return ((Number) o).intValue();
                if (o instanceof String) return Integer.parseInt(((String) o).trim());
            }
        } catch (Throwable ignored) {
        }
        return def;
    }

    private static String s(Intent it, String key) {
        try {
            String v = it.getStringExtra(key);
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    private static void handle(Intent it) {
        if (it == null) return;
        int type = i(it, "KEY_TYPE", -1);
        if (type < 0) return;
        long now = SystemClock.elapsedRealtime();
        switch (type) {
            case 10001: {
                NavState n = NAV;
                n.icon = i(it, "NEW_ICON", i(it, "ICON", n.icon));
                n.segDis = i(it, "SEG_REMAIN_DIS", n.segDis);
                n.segDisText = s(it, "SEG_REMAIN_DIS_AUTO");
                String next = s(it, "NEXT_ROAD_NAME");
                String cur = s(it, "CUR_ROAD_NAME");
                n.road = next.isEmpty() ? cur : next;
                n.remainDis = i(it, "ROUTE_REMAIN_DIS", n.remainDis);
                n.remainTimeSec = i(it, "ROUTE_REMAIN_TIME", n.remainTimeSec);
                n.remainDisText = s(it, "ROUTE_REMAIN_DIS_AUTO");
                n.remainTimeText = s(it, "ROUTE_REMAIN_TIME_AUTO");
                String eta = s(it, "ETA_TEXT");
                if (!eta.isEmpty()) n.etaText = eta;
                n.speed = i(it, "CUR_SPEED", n.speed);
                n.limit = i(it, "LIMITED_SPEED", n.limit);
                String dest = s(it, "endPOIName");
                if (!dest.isEmpty()) n.dest = dest;
                n.type = i(it, "TYPE", n.type);
                n.at = now;
                n.valid = true;
                if (listener != null) listener.onNavChanged();
                break;
            }
            case 13012: {
                String json = s(it, "EXTRA_DRIVE_WAY");
                parseLanes(json);
                laneAt = now;
                if (listener != null) listener.onLaneChanged();
                break;
            }
            case 60073: {
                LightState l = LIGHT;
                l.status = i(it, "trafficLightStatus", l.status);
                l.countdown = i(it, "redLightCountDownSeconds", i(it, "trafficLightCountDownSeconds", l.countdown));
                l.at = now;
                l.valid = l.status != -1 && l.countdown >= 0;
                if (listener != null) listener.onLightChanged();
                break;
            }
            case 10019: {
                int st = i(it, "EXTRA_STATE", -1);
                if (st >= 0) {
                    mapState = st;
                    if (listener != null) listener.onMapState(st);
                }
                break;
            }
            case 10017: {
                int hl = i(it, "EXTRA_HEADLIGHT_STATE", -1);
                if (hl >= 0) {
                    headlightOn = hl == 0;
                    if (listener != null) listener.onHeadlight(headlightOn);
                }
                break;
            }
            case 10073: {
                accOn = true;
                if (listener != null) listener.onAcc(true);
                break;
            }
            case 10018: {
                accOn = false;
                if (listener != null) listener.onAcc(false);
                break;
            }
            default:
                break;
        }
    }

    private static void parseLanes(String json) {
        LANES.clear();
        laneValid = false;
        if (json == null || json.isEmpty()) return;
        try {
            JSONObject o = new JSONObject(json);
            int enabled = o.optInt("drive_way_enabled", 0);
            JSONArray arr = o.optJSONArray("drive_way_info");
            if (enabled == 0 || arr == null) return;
            for (int k = 0; k < arr.length(); k++) {
                JSONObject it = arr.optJSONObject(k);
                if (it == null) continue;
                Lane l = new Lane();
                l.number = it.optInt("drive_way_number", k);
                l.icon = it.optInt("drive_way_lane_Back_icon", 0);
                l.recommend = it.optInt("drive_way_lane_Back_icon", 0) > 0;
                LANES.add(l);
            }
            laneValid = !LANES.isEmpty();
        } catch (Throwable t) {
            LogX.w("Amap", "parseLanes failed: " + Diag.safeText(t));
        }
    }

    /** 供诊断页显示：广播在线状态。 */
    public static String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append("10001 ").append(navValid() ? "在线" : "无");
        sb.append(" · 13012 ").append(laneValid() ? "在线" : "无");
        sb.append(" · 60073 ").append(lightValid() ? "在线" : "无");
        return sb.toString();
    }
}
