package com.xposed.add.hook;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.xposed.add.config.SettingsKeys;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;

public final class StartupToastHook {

    private static final String TAG = "com.xposed.add";
    private static final String TARGET_PKG = "com.ss.android.ugc.aweme";

    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final AtomicBoolean SHOWN = new AtomicBoolean(false);

    private StartupToastHook() {}

    public static void install(XposedModule module) {
        if (!INSTALLED.compareAndSet(false, true)) return;

        String process = "";
        try {
            process = Application.getProcessName();
        } catch (Throwable ignored) {}

        if (!TARGET_PKG.equals(process)) return;

        Thread t = new Thread(() -> {
            for (int i = 0; i < 80 && !SHOWN.get(); i++) {
                try {
                    Application app = currentApplication();
                    if (app == null) {
                        Thread.sleep(300);
                        continue;
                    }

                    boolean enabled = app.getSharedPreferences(
                            SettingsKeys.LOCAL_PREF_NAME,
                            Context.MODE_PRIVATE
                    ).getBoolean(SettingsKeys.KEY_STARTUP_TOAST, true);

                    module.log(Log.INFO, TAG, "startup_toast_enabled=" + enabled);
                    if (!enabled) return;

                    if (SHOWN.compareAndSet(false, true)) {
                        new Handler(Looper.getMainLooper()).post(() ->
                                Toast.makeText(app, "com.xposed.add injected", Toast.LENGTH_SHORT).show()
                        );
                        return;
                    }
                } catch (Throwable e) {
                    module.log(Log.ERROR, TAG, "StartupToastHook error", e);
                    return;
                }
            }
        }, "xposed-startup-toast");

        t.setDaemon(true);
        t.start();
    }

    private static Application currentApplication() {
        try {
            Class<?> clz = Class.forName("android.app.ActivityThread");
            Method m = clz.getMethod("currentApplication");
            Object app = m.invoke(null);
            return (app instanceof Application) ? (Application) app : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}