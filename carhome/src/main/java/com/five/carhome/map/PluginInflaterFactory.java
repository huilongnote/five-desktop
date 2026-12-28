package com.five.carhome.map;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;

import com.five.carhome.core.Diag;
import com.five.carhome.core.LogX;

import java.lang.reflect.Constructor;

/**
 * 插件布局的 View 工厂：
 * - 短名（TextView / FrameLayout / TextureView ...）按 android.widget / android.view / android.webkit 用系统类加载
 * - 带包名（含高德自定义 View 与它自带的 androidx/kotlin 视图）用高德独立 ClassLoader 加载
 * 仅处理“创建 View”，不做属性处理，属性解析由 LayoutInflater 正常完成。
 */
public final class PluginInflaterFactory implements LayoutInflater.Factory2 {
    private final ClassLoader pluginLoader;

    public PluginInflaterFactory(ClassLoader pluginLoader) {
        this.pluginLoader = pluginLoader;
    }

    @Override
    public View onCreateView(View parent, String name, Context context, AttributeSet attrs) {
        return create(name, context, attrs);
    }

    @Override
    public View onCreateView(String name, Context context, AttributeSet attrs) {
        return create(name, context, attrs);
    }

    private View create(String name, Context ctx, AttributeSet attrs) {
        if (name == null || name.isEmpty()) return null;
        if ("view".equals(name) || "merge".equals(name) || "include".equals(name)
                || "requestFocus".equals(name) || "tag".equals(name) || "blink".equals(name)) {
            return null;
        }
        try {
            Class<?> clazz;
            if (name.indexOf('.') < 0) {
                clazz = loadFramework(name);
            } else {
                clazz = pluginLoader.loadClass(name);
            }
            if (clazz == null || !View.class.isAssignableFrom(clazz)) return null;
            View v = newInstance(clazz, ctx, attrs);
            if (v == null) {
                LogX.w("Inflater", "no usable constructor for " + name);
            }
            return v;
        } catch (Throwable t) {
            // 返回 null 交给 LayoutInflater 按默认规则重试/报错
            LogX.w("Inflater", "create " + name + " failed: " + Diag.safeText(t));
            return null;
        }
    }

    private static Class<?> loadFramework(String name) {
        String[] prefixes = {"android.widget.", "android.view.", "android.webkit."};
        for (String p : prefixes) {
            try {
                return Class.forName(p + name);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static View newInstance(Class<?> clazz, Context ctx, AttributeSet attrs) {
        try {
            Constructor<?> c = clazz.getConstructor(Context.class, AttributeSet.class);
            return (View) c.newInstance(ctx, attrs);
        } catch (Throwable ignored) {
        }
        try {
            Constructor<?> c = clazz.getConstructor(Context.class);
            return (View) c.newInstance(ctx);
        } catch (Throwable ignored) {
        }
        return null;
    }
}
