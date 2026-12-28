package com.five.carhome;

import android.app.Application;
import android.os.Build;
import android.util.DisplayMetrics;

import com.five.carhome.core.Diag;
import com.five.carhome.core.Events;
import com.five.carhome.core.LogX;
import com.five.carhome.core.Ui;

/** 应用入口：初始化文件日志、设计稿缩放比例，并记录设备信息（供自检/日志排查）。 */
public final class HomeApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        LogX.init(this);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = Math.max(dm.widthPixels, dm.heightPixels);
        int h = Math.min(dm.widthPixels, dm.heightPixels);
        Ui.setScale(w / 1920f);
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) ? Build.SUPPORTED_ABIS[0] : "?";
        String info = "device=" + Build.MANUFACTURER + " " + Build.MODEL
                + " | android=" + Build.VERSION.RELEASE + " (sdk " + Build.VERSION.SDK_INT + ")"
                + " | abi=" + abi
                + " | screen=" + w + "x" + h + " density=" + dm.density + " scale=" + Ui.scale();
        Diag.setAppSummary(info);
        LogX.i("App", "five 桌面启动 " + info);
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    LogX.e("Crash", "uncaught in " + t.getName(), e);
                    Events.log("Crash", "uncaught", t.getName() + " " + Diag.safeText(e));
                } catch (Throwable ignored) {
                }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }
}
