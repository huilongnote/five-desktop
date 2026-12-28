package com.five.carhome.core;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 一键全量导出：设备信息 / 布局配置 / 事件记录 / 自检结果 / 运行日志打包成单个文本文件。 */
public final class Exporter {
    public interface Callback {
        void onDone(String msg);
    }

    private Exporter() {
    }

    public static String fileName() {
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        return "five-desktop-log-" + stamp + ".txt";
    }

    public static String buildText(Context c) {
        StringBuilder sb = new StringBuilder();
        sb.append("===== five 桌面全量诊断导出（一次导全）=====\n");
        sb.append("导出时间: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date())).append('\n');
        sb.append("应用版本: v").append(versionName(c)).append(" (").append(c.getPackageName()).append(")\n");
        String sum = Diag.appSummary();
        if (sum != null && !sum.isEmpty()) sb.append(sum).append('\n');
        sb.append("界面布局: ").append(Prefs.uiLayoutName(Prefs.uiLayout(c)))
                .append(" | 主题: ").append(Theme.familyName(Prefs.themeFamily(c)))
                .append(" / ").append(themeModeName(Prefs.themeMode(c)))
                .append(" | 安全区额外 top=").append(Prefs.safeTop(c)).append(" bottom=").append(Prefs.safeBottom(c)).append('\n');
        sb.append("系统桌面风格: ").append(SystemHome.describe(c)).append('\n');
        sb.append("高德广播: ").append(AmapBroadcast.summary()).append('\n');
        sb.append("车辆状态: ").append(DriveState.gearPill()).append(" | 车速=").append(DriveState.get().speed)
                .append(" | 大灯=").append(DriveState.get().headlight).append('\n');
        sb.append("车辆状态原始值: ").append(DriveState.rawSummary()).append('\n');
        try {
            String cfg = Settings.System.getString(c.getContentResolver(), "adapter_servers_config");
            sb.append("adapter_servers_config: ").append(cfg == null ? "(null)" : cfg).append('\n');
        } catch (Throwable t) {
            sb.append("adapter_servers_config: 读取失败 ").append(Diag.safeText(t)).append('\n');
        }
        sb.append("媒体摘要: ").append(Diag.mediaSummary()).append('\n');
        sb.append("日志文件: ").append(LogX.logPath()).append('\n');
        sb.append("事件文件: ").append(Events.path()).append('\n');

        sb.append("\n========== 一、交互事件（共 ").append(Events.size()).append(" 条内存缓存；文件全量如下）==========\n");
        String ev = Events.exportText();
        sb.append(ev == null ? "" : ev);

        sb.append("\n========== 二、地图自检步骤 ==========\n");
        List<Diag.Step> steps = Diag.mapSteps();
        if (steps != null) {
            for (Diag.Step st : steps) {
                sb.append(Diag.stateIcon(st.state)).append(' ').append(st.id).append(" | ").append(st.title)
                        .append(" | ").append(st.state).append(" | ").append(st.detail == null ? "" : st.detail).append('\n');
            }
        }

        sb.append("\n========== 三、最近一次车控探针结果（CarProbe）==========\n");
        String probe = CarProbe.lastText();
        if (probe == null || probe.isEmpty()) probe = Prefs.carProbeText(c);
        sb.append(probe == null || probe.isEmpty() ? "(无)" : probe).append('\n');

        sb.append("\n========== 四、完整运行日志（desktop.log，含轮转文件）==========\n");
        String body = LogX.exportText();
        sb.append(body == null ? "" : body);
        return sb.toString();
    }

    public static void start(Activity a, int req) {
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TITLE, fileName());
            a.startActivityForResult(i, req);
            Events.tap("Export", "picker", fileName());
        } catch (Throwable t) {
            LogX.w("Export", "document picker unavailable: " + Diag.safeText(t));
            fallback(a);
        }
    }

    public static void onResult(final Activity a, int resultCode, Intent data, final Callback cb) {
        Uri uri = (resultCode == Activity.RESULT_OK && data != null) ? data.getData() : null;
        if (uri == null) {
            if (cb != null) cb.onDone("已取消导出");
            return;
        }
        final Uri outUri = uri;
        final String text = buildText(a);
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                OutputStream os = null;
                try {
                    os = a.getContentResolver().openOutputStream(outUri, "w");
                    if (os == null) throw new IllegalStateException("openOutputStream returned null");
                    os.write(text.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } catch (Throwable t) {
                    err = Diag.safeText(t);
                } finally {
                    if (os != null) {
                        try {
                            os.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                final String e = err;
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        if (e == null) {
                            Events.log("Export", "ok", "bytes=" + text.length() + " uri=" + outUri);
                            if (cb != null) cb.onDone("全部信息已导出到所选位置");
                        } else {
                            Events.log("Export", "fail", e);
                            if (cb != null) cb.onDone("导出失败：" + e);
                        }
                    }
                });
            }
        }, "five-export").start();
    }

    public static void fallback(Activity a) {
        try {
            File dir = a.getExternalFilesDir("export");
            if (dir == null) dir = new File(a.getFilesDir(), "export");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, fileName());
            byte[] bytes = buildText(a).getBytes(StandardCharsets.UTF_8);
            FileOutputStream fos = new FileOutputStream(f);
            try {
                fos.write(bytes);
                fos.flush();
            } finally {
                fos.close();
            }
            Events.log("Export", "okFallback", "path=" + f.getAbsolutePath() + " bytes=" + bytes.length);
        } catch (Throwable t) {
            LogX.e("Export", "fallback failed", t);
        }
    }

    private static String versionName(Context c) {
        try {
            android.content.pm.PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "?" : pi.versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private static String themeModeName(int mode) {
        if (mode == 1) return "夜间";
        if (mode == 2) return "日间";
        return "跟随系统";
    }
}
