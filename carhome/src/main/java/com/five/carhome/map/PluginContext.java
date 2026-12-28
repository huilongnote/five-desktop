package com.five.carhome.map;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.pm.ApplicationInfo;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.view.LayoutInflater;

import androidx.core.view.LayoutInflaterCompat;

/**
 * 伪装成高德自己的 Context 交给高德插件 View：
 * - Resources / Assets / Theme 来自高德 APK（它的 R.layout / R.dimen / R.drawable 才能解析）
 * - ClassLoader 返回高德 APK 的独立加载器（inflate 出来的自定义 View 从高德 dex 加载）
 * - LayoutInflater 是 clone 到本 Context 的 inflater + 插件 Factory2
 * - 其余（bindService / sendBroadcast / startActivity / ContentResolver ...）全部委托宿主 Activity
 */
public final class PluginContext extends ContextWrapper {
    private final String pluginPkg;
    private final ApplicationInfo pluginAppInfo;
    private final Resources res;
    private final Resources.Theme theme;
    private final ClassLoader pluginLoader;
    private final LayoutInflater inflater;
    private final Context appContext;

    public PluginContext(Context host, String pluginPkg, ApplicationInfo pluginAppInfo,
                         Resources res, ClassLoader pluginLoader) {
        super(host);
        this.pluginPkg = pluginPkg;
        this.pluginAppInfo = pluginAppInfo;
        this.res = res;
        this.pluginLoader = pluginLoader;
        Context app = host.getApplicationContext();
        this.appContext = app != null ? app : host;
        this.theme = res.newTheme();
        LayoutInflater inf = LayoutInflater.from(host).cloneInContext(this);
        LayoutInflaterCompat.setFactory2(inf, new PluginInflaterFactory(pluginLoader));
        this.inflater = inf;
    }

    @Override
    public Resources getResources() {
        return res;
    }

    @Override
    public AssetManager getAssets() {
        return res.getAssets();
    }

    @Override
    public Resources.Theme getTheme() {
        return theme;
    }

    @Override
    public ClassLoader getClassLoader() {
        return pluginLoader;
    }

    @Override
    public String getPackageName() {
        return pluginPkg;
    }

    @Override
    public ApplicationInfo getApplicationInfo() {
        return pluginAppInfo;
    }

    /**
     * 返回宿主 Application：高德 WidgetServiceManager 用 WeakReference 持有这个 Context 来 bindService/重连，
     * 返回 PluginContext 自身会随旧视图一起被回收（重连时 context == null），返回宿主 Application 才能跨重载存活。
     */
    @Override
    public Context getApplicationContext() {
        return appContext;
    }

    @Override
    public Object getSystemService(String name) {
        if (LAYOUT_INFLATER_SERVICE.equals(name)) {
            return inflater;
        }
        return getBaseContext().getSystemService(name);
    }
}
