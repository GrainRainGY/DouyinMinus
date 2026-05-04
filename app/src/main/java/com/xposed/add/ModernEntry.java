package com.xposed.add;

import com.xposed.add.hook.SidebarEntryHook;
import com.xposed.add.hook.StartupToastHook;
import com.xposed.add.hook.TextReplaceHook;
import com.xposed.add.hook.CommentBgHook;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

public final class ModernEntry extends XposedModule {

    private static final String TARGET_PKG = "com.ss.android.ugc.aweme";

    public ModernEntry() {
        super();
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        String packageName = readString(
                param,
                new String[]{"getPackageName", "packageName"},
                new String[]{"packageName", "mPackageName"}
        );
        String processName = readString(
                param,
                new String[]{"getProcessName", "processName"},
                new String[]{"processName", "mProcessName"}
        );

        if (!TARGET_PKG.equals(packageName)) return;
        if (processName != null && !TARGET_PKG.equals(processName)) return;

        StartupToastHook.install(this);
        TextReplaceHook.install(this);
        SidebarEntryHook.install(this);
        CommentBgHook.install(this);
    }

    private String readString(Object target, String[] methodNames, String[] fieldNames) {
        for (String name : methodNames) {
            try {
                Method m = target.getClass().getMethod(name);
                Object v = m.invoke(target);
                if (v instanceof String) return (String) v;
            } catch (Throwable ignored) {}
        }
        for (String name : fieldNames) {
            try {
                Field f = target.getClass().getDeclaredField(name);
                f.setAccessible(true);
                Object v = f.get(target);
                if (v instanceof String) return (String) v;
            } catch (Throwable ignored) {}
        }
        return null;
    }
}