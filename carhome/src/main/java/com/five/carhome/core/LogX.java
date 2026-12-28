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
 * 轻量文件日志：同时写 logcat、内存环形缓冲（供设置页查看/复制/分享）和磁盘文件（供 adb 拉取）。
 * 任何异常都不向外抛，日志本身绝不影响桌面运行。
 */
public final class LogX {
    public static final String LOGCAT_TAG = "FiveHome";
    private static final Object LOCK = new Object();
    private static final int MEM_MAX = 800;
    private static final long MAX_FILE = 1024L * 1024L; // 1MB 轮转
    private static final ArrayDeque<String> MEM = new ArrayDeque<>();
    private static final SimpleDateFormat FMT = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
    private static File logDir;
    private static File logFile;
    private static boolean inited = false;

    private LogX() {
    }

    public static void init(Context context) {
        synchronized (LOCK) {
            if (inited) return;
            inited = true;
            try {
                File dir = context.getExternalFilesDir("logs");
                if (dir == null) dir = new File(context.getFilesDir(), "logs");
                if (!dir.exists()) dir.mkdirs();
                if (!dir.canWrite()) {
                    dir = new File(context.getFilesDir(), "logs");
                    if (!dir.exists()) dir.mkdirs();
                }
                logDir = dir;
                logFile = new File(dir, "desktop.log");
                rotateIfNeeded();
            } catch (Throwable t) {
                logDir = null;
                logFile = null;
            }
            try {
                Events.init(context);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void rotateIfNeeded() {
        try {
            if (logFile != null && logFile.exists() && logFile.length() > MAX_FILE) {
                File old = new File(logDir, "desktop.1.log");
                if (old.exists()) old.delete();
                logFile.renameTo(old);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void i(String tag, String msg) {
        write('I', tag, msg, null);
    }

    public static void d(String tag, String msg) {
        write('D', tag, msg, null);
    }

    public static void w(String tag, String msg) {
        write('W', tag, msg, null);
    }

    public static void e(String tag, String msg) {
        write('E', tag, msg, null);
    }

    public static void e(String tag, String msg, Throwable t) {
        write('E', tag, msg, t);
    }

    private static void write(char level, String tag, String msg, Throwable t) {
        String time;
        String line;
        synchronized (LOCK) {
            time = FMT.format(new Date());
            StringBuilder sb = new StringBuilder();
            sb.append(time).append(' ').append(level).append('/').append(tag).append(": ").append(msg == null ? "" : msg);
            if (t != null) {
                sb.append(" | ").append(t.getClass().getSimpleName()).append(": ").append(t.getMessage());
            }
            line = sb.toString();
            MEM.addLast(line);
            while (MEM.size() > MEM_MAX) MEM.removeFirst();
            if (logFile != null) {
                try {
                    if (logFile.length() > MAX_FILE) rotateIfNeeded();
                    FileOutputStream fos = new FileOutputStream(logFile, true);
                    try {
                        fos.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                        if (t != null) {
                            String st = Log.getStackTraceString(t);
                            fos.write((st + "\n").getBytes(StandardCharsets.UTF_8));
                        }
                    } finally {
                        fos.close();
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            switch (level) {
                case 'E':
                    Log.e(LOGCAT_TAG, "[" + tag + "] " + msg, t);
                    break;
                case 'W':
                    Log.w(LOGCAT_TAG, "[" + tag + "] " + msg);
                    break;
                case 'D':
                    Log.d(LOGCAT_TAG, "[" + tag + "] " + msg);
                    break;
                default:
                    Log.i(LOGCAT_TAG, "[" + tag + "] " + msg);
                    break;
            }
        } catch (Throwable ignored) {
        }
    }

    /** 取最近 maxLines 行（maxLines <= 0 表示全部）。 */
    public static String dump(int maxLines) {
        synchronized (LOCK) {
            int size = MEM.size();
            int skip = maxLines > 0 ? Math.max(0, size - maxLines) : 0;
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

    /**
     * 导出用全文：优先读取磁盘日志（含轮转前的 desktop.1.log），磁盘不可用时退回内存缓冲。
     * 任何异常都不向外抛。
     */
    public static String exportText() {
        synchronized (LOCK) {
            try {
                if (logFile != null) {
                    StringBuilder sb = new StringBuilder();
                    File old = logDir != null ? new File(logDir, "desktop.1.log") : null;
                    if (old != null && old.exists() && old.length() > 0) appendFile(sb, old);
                    if (logFile.exists() && logFile.length() > 0) appendFile(sb, logFile);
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

    public static String logPath() {
        synchronized (LOCK) {
            if (logFile == null) return "(日志文件未初始化)";
            return logFile.getAbsolutePath();
        }
    }

    public static void clear() {
        synchronized (LOCK) {
            MEM.clear();
            try {
                if (logFile != null && logFile.exists()) {
                    // 清空而非删除，保持文件路径可写
                    new FileOutputStream(logFile, false).close();
                }
                File old = logDir != null ? new File(logDir, "desktop.1.log") : null;
                if (old != null && old.exists()) old.delete();
            } catch (Throwable ignored) {
            }
        }
    }
}
