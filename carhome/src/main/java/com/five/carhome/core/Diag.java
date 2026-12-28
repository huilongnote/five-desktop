package com.five.carhome.core;

import java.util.ArrayList;
import java.util.List;

/**
 * 自检记录：地图加载每一步的结果（✓/✗/…），供桌面设置页「地图自检」与日志排查使用。
 * 同时保存音乐/高德服务状态的简要摘要。
 */
public final class Diag {
    public static final String OK = "ok";
    public static final String FAIL = "fail";
    public static final String WARN = "warn";
    public static final String RUNNING = "running";
    public static final String PENDING = "pending";
    public static final String SKIP = "skip";

    public static final class Step {
        public final String id;
        public final String title;
        public volatile String state = PENDING;
        public volatile String detail = "";
        public volatile long ms = 0;

        Step(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    private static final Object LOCK = new Object();
    private static final List<Step> MAP = new ArrayList<>();
    private static volatile String mediaSummary = "未连接";
    private static volatile String appSummary = "";

    private Diag() {
    }

    public static void resetMap() {
        synchronized (LOCK) {
            MAP.clear();
        }
    }

    public static Step step(String id, String title) {
        synchronized (LOCK) {
            for (Step s : MAP) {
                if (s.id.equals(id)) return s;
            }
            Step s = new Step(id, title);
            MAP.add(s);
            return s;
        }
    }

    public static void set(String id, String title, String state, String detail) {
        Step s = step(id, title);
        s.state = state;
        s.detail = detail == null ? "" : detail;
        String msg = "[" + id + "] " + state + " " + s.detail;
        Events.log("Diag", title + " " + state, s.detail);
        if (FAIL.equals(state)) LogX.e("Diag", title + " -> " + msg);
        else if (WARN.equals(state) || RUNNING.equals(state)) LogX.w("Diag", title + " -> " + msg);
        else LogX.i("Diag", title + " -> " + msg);
    }

    public static void ok(String id, String title, String detail) {
        set(id, title, OK, detail);
    }

    public static void fail(String id, String title, String detail) {
        set(id, title, FAIL, detail);
    }

    public static void warn(String id, String title, String detail) {
        set(id, title, WARN, detail);
    }

    public static void running(String id, String title, String detail) {
        set(id, title, RUNNING, detail);
    }

    public static List<Step> mapSteps() {
        synchronized (LOCK) {
            return new ArrayList<>(MAP);
        }
    }

    public static void setMediaSummary(String s) {
        mediaSummary = s == null ? "" : s;
    }

    public static String mediaSummary() {
        return mediaSummary;
    }

    public static void setAppSummary(String s) {
        appSummary = s == null ? "" : s;
    }

    public static String appSummary() {
        return appSummary;
    }

    public static String safeText(Throwable t) {
        if (t == null) return "null";
        Throwable cur = t;
        int depth = 0;
        while (cur.getCause() != null && cur.getCause() != cur && depth++ < 5) cur = cur.getCause();
        String msg = cur.getMessage();
        String s = cur.getClass().getName() + (msg == null ? "" : ": " + msg);
        if (s.length() > 260) s = s.substring(0, 260) + "…";
        return s;
    }

    public static String stateIcon(String state) {
        if (OK.equals(state)) return "✓";
        if (FAIL.equals(state)) return "✗";
        if (WARN.equals(state)) return "!";
        if (RUNNING.equals(state)) return "…";
        if (SKIP.equals(state)) return "-";
        return "○";
    }
}
