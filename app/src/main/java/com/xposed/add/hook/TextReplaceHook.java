package com.xposed.add.hook;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.view.View;
import android.widget.TextView;

import com.xposed.add.config.SettingsKeys;

import java.lang.reflect.Executable;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

public final class TextReplaceHook {

    private static final String TAG = "com.xposed.add";
    private static final String TARGET_PKG = "com.ss.android.ugc.aweme";
    private static final String TARGET_ID_NAME = "kur";

    private static final Set<String> ORIGINS = new HashSet<>(Arrays.asList(
            "观看历史", "离线缓存", "稍后再看", "我的转化记录",
            "抖音创作者中心", "直播广场", "附近团购", "放映厅", "使用管理助手"
    ));

    private static volatile boolean installed = false;
    private static final ThreadLocal<Boolean> REENTRANT = ThreadLocal.withInitial(() -> false);

    private TextReplaceHook() {}

    public static void install(XposedModule module) {
        if (installed) return;
        installed = true;

        try {
            Method setText = TextView.class.getDeclaredMethod("setText", CharSequence.class);
            XposedInterface.HookBuilder builder = module.hook((Executable) setText);
            bindHooker(module, builder);
            module.log(Log.INFO, TAG, "TextReplaceHook installed");
        } catch (Throwable t) {
            module.log(Log.ERROR, TAG, "TextReplaceHook install failed", t);
        }
    }

    private static void bindHooker(XposedModule module, XposedInterface.HookBuilder builder) throws Throwable {
        Method bindMethod = null;
        Class<?> hookerType = null;

        for (Method m : builder.getClass().getMethods()) {
            Class<?>[] pts = m.getParameterTypes();
            if (pts.length != 1 || !pts[0].isInterface()) continue;

            for (Method im : pts[0].getMethods()) {
                if ("intercept".equals(im.getName()) && im.getParameterCount() == 1) {
                    bindMethod = m;
                    hookerType = pts[0];
                    break;
                }
            }
            if (bindMethod != null) break;
        }

        if (bindMethod == null || hookerType == null) {
            throw new NoSuchMethodException("No HookBuilder method accepts Hooker-like interface");
        }

        InvocationHandler handler = (proxy, method, args) -> {
            if (!"intercept".equals(method.getName()) || args == null || args.length != 1) {
                return null;
            }

            Object chain = args[0];
            Object result = callProceed(chain);

            if (Boolean.TRUE.equals(REENTRANT.get())) return result;

            Object thisObj = readThisObject(chain);
            if (!(thisObj instanceof TextView)) return result;

            TextView tv = (TextView) thisObj;
            Context context = tv.getContext();
            if (context == null || !TARGET_PKG.equals(context.getPackageName())) return result;

            int id = tv.getId();
            if (id == View.NO_ID || id == 0) return result;

            String entryName;
            try {
                entryName = tv.getResources().getResourceEntryName(id);
            } catch (Throwable ignored) {
                return result;
            }

            if (!TARGET_ID_NAME.equals(entryName)) return result;

            CharSequence current = tv.getText();
            if (current == null) return result;

            String original = current.toString();
            if (!ORIGINS.contains(original)) return result;

            String replacement = readReplacement(context, original);
            if (replacement == null || replacement.equals(original)) return result;

            REENTRANT.set(true);
            try {
                tv.setText(replacement);
                module.log(Log.INFO, TAG, "Text replaced: " + original + " -> " + replacement);
            } finally {
                REENTRANT.set(false);
            }

            return result;
        };

        Object hookerProxy = Proxy.newProxyInstance(
                hookerType.getClassLoader(),
                new Class<?>[]{hookerType},
                handler
        );

        bindMethod.setAccessible(true);
        bindMethod.invoke(builder, hookerProxy);
        module.log(Log.INFO, TAG, "HookBuilder bound: " + bindMethod.getName());
    }

    private static String readReplacement(Context context, String original) {
        try {
            SharedPreferences sp = context.getSharedPreferences(
                    SettingsKeys.LOCAL_PREF_NAME, Context.MODE_PRIVATE
            );
            String v = sp.getString(SettingsKeys.KEY_REPLACE_PREFIX + original, original);
            if (v == null || v.trim().isEmpty()) return original;
            return v;
        } catch (Throwable ignored) {
            return original;
        }
    }

    private static Object callProceed(Object chain) throws Throwable {
        Method proceed = chain.getClass().getMethod("proceed");
        proceed.setAccessible(true);
        return proceed.invoke(chain);
    }

    private static Object readThisObject(Object chain) {
        try {
            Method m = chain.getClass().getMethod("getThisObject");
            return m.invoke(chain);
        } catch (Throwable ignored) {
            return null;
        }
    }
}