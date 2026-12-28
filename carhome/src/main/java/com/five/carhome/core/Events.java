package com.five.carhome.core;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * 交互事件日志（结构化）：每次用户操作 / 车机交互 / 状态变化写一行，
 * 同时进入内存环形缓冲（设置页「交互监视器」实时显示）、独立事件文件（events.log，2MB 轮转）
 * 和 logcat（tag: FiveEvent）。导出日志时整段附上，方便一次定位问题。
 *
 * 行格式：12-25 20:30:01.123 [Home] tap | key=value key=value
 */
public final class Events {
    private static final Object LOCK = new Object();
    private static final int MEM_MAX = 4000;
    private static final long MAX_FILE = 2L * 1024L * 1024L;
    private static final ArrayDeque<String> MEM = new ArrayDeque<>();
    private static final SimpleDateFormat FMT = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
    private static final SimpleDateFormat FULL = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
    private static File eventFile;
    private static File eventDir;
    private static boolean inited = false;

    private Events() {
    }

    public static void init(Context context) {
        synchronized (LOCK) {
            if (inited) return;
            inited = true;
            try {
                File dir = context.getExternalFilesDir("logs");
                if (dir == null || !dir.canWrite()) dir = new File(context.getFilesDir(), "logs");
                if (!dir.exists()) dir.mkdirs();
                eventDir = dir;
                eventFile = new File(dir, "events.log");
                rotateIfNeeded();
            } catch (Throwable t) {
                eventDir = null;
                eventFile = null;
            }
        }
    }

    private static void rotateIfNeeded() {
        try {
            if (eventFile != null && eventFile.exists() && eventFile.length() > MAX_FILE) {
                File old = new File(eventDir, "events.1.log");
                if (old.exists()) old.delete();
                eventFile.renameTo(old);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 记录一条交互事件。detail 可为 null。 */
    public static void log(String module, String action, String detail) {
        String line;
        synchronized (LOCK) {
            line = FMT.format(new Date()) + " [" + module + "] " + action
                    + (detail == null || detail.isEmpty() ? "" : " | " + detail);
            MEM.addLast(line);
            while (MEM.size() > MEM_MAX) MEM.removeFirst();
            if (eventFile != null) {
                try {
                    if (eventFile.length() > MAX_FILE) rotateIfNeeded();
                    FileOutputStream fos = new FileOutputStream(eventFile, true);
                    try {
                        fos.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                    } finally {
                        fos.close();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            Log.i("FiveEvent", line);
        } catch (Throwable ignored) {
        }
    }

    /** 便捷：按钮/点击事件。 */
    public static void tap(String module, String what, String detail) {
        log(module, "tap:" + what, detail);
    }

    /** 便捷：结果/状态事件。 */
    public static void state(String module, String what, String detail) {
        log(module, "state:" + what, detail);
    }

    /** 便捷：失败事件。 */
    public static void fail(String module, String what, String detail) {
        log(module, "FAIL:" + what, detail);
    }

    /** 取最近 max 条（<=0 全部）。 */
    public static String dump(int max) {
        synchronized (LOCK) {
            int size = MEM.size();
            int skip = max > 0 ? Math.max(0, size - max) : 0;
            StringBuilder sb = new StringBuilder();
            int i = 0;
            for (String s : MEM) {
                if (i++ < skip) continue;
                sb.append(s).append('\n');
            }
            return sb.toString();
        }
    }

    public static String dump() {
        return dump(0);
    }

    /** 导出用全文：优先磁盘（含轮转文件），退回内存。 */
    public static String exportText() {
        synchronized (LOCK) {
            try {
                if (eventFile != null) {
                    StringBuilder sb = new StringBuilder();
                    File old = eventDir != null ? new File(eventDir, "events.1.log") : null;
                    if (old != null && old.exists() && old.length() > 0) appendFile(sb, old);
                    if (eventFile.exists() && eventFile.length() > 0) appendFile(sb, eventFile);
                    if (sb.length() > 0) return sb.toString();
                }
            } catch (Throwable ignored) {
            }
            return dump();
        }
    }

    private static void appendFile(StringBuilder sb, File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) {
                sb.append(new String(buf, 0, n, StandardCharsets.UTF_8));
            }
        } finally {
            try {
                fis.close();
            } catch (Throwable ignored) {
            }
        }
    }

    public static int size() {
        synchronized (LOCK) {
            return MEM.size();
        }
    }

    public static String path() {
        synchronized (LOCK) {
            return eventFile == null ? "(事件文件未初始化)" : eventFile.getAbsolutePath();
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            MEM.clear();
            try {
                if (eventFile != null && eventFile.exists()) new FileOutputStream(eventFile, false).close();
                File old = eventDir != null ? new File(eventDir, "events.1.log") : null;
                if (old != null && old.exists()) old.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    public static String now() {
        return FULL.format(new Date());
    }
}
