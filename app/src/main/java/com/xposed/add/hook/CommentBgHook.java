package com.xposed.add.hook;

import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;

import com.xposed.add.config.SettingsKeys;

import java.lang.reflect.Executable;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

public final class CommentBgHook {

    private static final String TAG = "com.xposed.add";
    private static final String TARGET_PKG = "com.ss.android.ugc.aweme";
    private static final String TARGET_ID_NAME = "jeh";

    // 你可以后续改色值，例如 #FF0000
    private static final int PURE_COLOR = Color.parseColor("#FF2E2E2E");

    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);
    private static final ThreadLocal<Boolean> REENTRANT = ThreadLocal.withInitial(() -> false);
private static final java.util.WeakHashMap<FrameLayout, Drawable> ORIGINAL_BG = new java.util.WeakHashMap<>();

    private CommentBgHook() {}

    public static void install(XposedModule module) {
        if (!INSTALLED.compareAndSet(false, true)) return;

        try {
            Method onAttached = View.class.getDeclaredMethod("onAttachedToWindow");
            XposedInterface.HookBuilder builder = module.hook((Executable) onAttached);
            bindHooker(module, builder);
            module.log(Log.INFO, TAG, "CommentBgHook installed");
        } catch (Throwable t) {
            module.log(Log.ERROR, TAG, "CommentBgHook install failed", t);
        }
    }

    private static void bindHooker(XposedModule module, XposedInterface.HookBuilder builder)
            throws Throwable {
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
            if (!(thisObj instanceof View)) return result;

            View view = (View) thisObj;
            Context context = view.getContext();
            if (context == null || !TARGET_PKG.equals(context.getPackageName())) return result;

            int id = view.getId();
            if (id == View.NO_ID || id == 0) return result;

            String entryName;
            try {
                entryName = view.getResources().getResourceEntryName(id);
            } catch (Throwable ignored) {
                return result;
            }
            if (!TARGET_ID_NAME.equals(entryName)) return result;

            // 关键限制：只改 FrameLayout（你给的背景控件类型）
            if (!(view instanceof FrameLayout)) return result;

            // 二次限制：只改“大背景容器”，过滤“小控件”
            // 背景容器通常包裹内容，至少有子 View
            FrameLayout fl = (FrameLayout) view;

// 只改评论区最底层根控件（跳过覆盖层）
          if (!isBottomMostCommentRoot(fl)) return result;

// 先缓存原始背景（仅用于从纯色模式切回时恢复）
cacheOriginalBackground(fl);

String mode = readBgMode(fl.getContext());
String imagePath = readImagePath(fl.getContext());

// 1) 图片模式
if ("image".equals(mode)) {
    // 未选图：不要清空背景，不要 setBackground(null)，直接不处理 => 保持原始样式
    if (imagePath == null || imagePath.trim().isEmpty()) {
        return result;
    }

    // 已选图：目前你还没接图片渲染，这里也先不改背景（避免误透明）
    return result;
}

// 2) 纯色模式
if (!isCommentBgEnabled(fl.getContext())) {
    // 关闭时恢复原始样式
    restoreOriginalBgWithRetry(fl);
    return result;
}

int color = readCommentBgColor(fl.getContext());
applyColorWithRetry(fl, color);

return result;
        };

        Object hookerProxy = Proxy.newProxyInstance(
                hookerType.getClassLoader(),
                new Class<?>[]{hookerType},
                handler
        );

        bindMethod.setAccessible(true);
        bindMethod.invoke(builder, hookerProxy);
        module.log(Log.INFO, TAG, "CommentBgHook bound: " + bindMethod.getName());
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

    private static boolean isBottomMostCommentRoot(FrameLayout view) {
        // 规则1：如果祖先里还有同 id 的 FrameLayout，当前一定是覆盖/子层，跳过
        View parent = getParentView(view);
        while (parent != null) {
            if (parent instanceof FrameLayout && sameTargetId(parent)) {
                return false;
            }
            parent = getParentView(parent);
        }

        // 规则2：同一父容器下如果有多个同 id，取 childIndex 最小的那个（最底层）
        View directParent = getParentView(view);
        if (directParent instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) directParent;
            int myIndex = vg.indexOfChild(view);
            int minIndex = myIndex;

            for (int i = 0; i < vg.getChildCount(); i++) {
                View sibling = vg.getChildAt(i);
                if (sibling == view) continue;
                if (sibling instanceof FrameLayout && sameTargetId(sibling)) {
                    int idx = vg.indexOfChild(sibling);
                    if (idx < minIndex) minIndex = idx;
                }
            }
            if (myIndex != minIndex) return false;
        }

        return true;
    }

    private static boolean sameTargetId(View view) {
        try {
            int id = view.getId();
            if (id == View.NO_ID || id == 0) return false;
            String name = view.getResources().getResourceEntryName(id);
            return TARGET_ID_NAME.equals(name);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static View getParentView(View view) {
        try {
            ViewParent p = view.getParent();
            return (p instanceof View) ? (View) p : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isCommentBgEnabled(Context context) {
        try {
            SharedPreferences sp = context.getSharedPreferences(
                    SettingsKeys.LOCAL_PREF_NAME, Context.MODE_PRIVATE
            );
            return sp.getBoolean(SettingsKeys.KEY_COMMENT_BG_ENABLED, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static int readCommentBgColor(Context context) {
        try {
            SharedPreferences sp = context.getSharedPreferences(
                    SettingsKeys.LOCAL_PREF_NAME, Context.MODE_PRIVATE
            );
            String color = sp.getString(SettingsKeys.KEY_COMMENT_BG_COLOR, SettingsKeys.DEFAULT_COMMENT_BG_COLOR);
            if (color == null || color.trim().isEmpty()) {
                color = SettingsKeys.DEFAULT_COMMENT_BG_COLOR;
            }
            return Color.parseColor(color);
        } catch (Throwable ignored) {
            return Color.parseColor(SettingsKeys.DEFAULT_COMMENT_BG_COLOR);
        }
    }

    private static String readBgMode(Context context) {
    try {
        android.content.SharedPreferences sp = context.getSharedPreferences(
                com.xposed.add.config.SettingsKeys.LOCAL_PREF_NAME,
                Context.MODE_PRIVATE
        );
        String v = sp.getString(com.xposed.add.config.SettingsKeys.KEY_COMMENT_BG_MODE, "color");
        return (v == null || v.trim().isEmpty()) ? "color" : v;
    } catch (Throwable ignored) {
        return "color";
    }
}

private static void clearBgWithRetry(FrameLayout fl) {
    fl.setBackground(null);
    fl.post(() -> fl.setBackground(null));
    fl.postDelayed(() -> fl.setBackground(null), 60);
    fl.postDelayed(() -> fl.setBackground(null), 150);
    fl.postDelayed(() -> fl.setBackground(null), 300);
}

private static void applyColorWithRetry(FrameLayout fl, int color) {
    fl.setBackground(new android.graphics.drawable.ColorDrawable(color));
    fl.post(() -> fl.setBackground(new android.graphics.drawable.ColorDrawable(color)));
    fl.postDelayed(() -> fl.setBackground(new android.graphics.drawable.ColorDrawable(color)), 60);
    fl.postDelayed(() -> fl.setBackground(new android.graphics.drawable.ColorDrawable(color)), 150);
    fl.postDelayed(() -> fl.setBackground(new android.graphics.drawable.ColorDrawable(color)), 300);
}

private static void cacheOriginalBackground(FrameLayout fl) {
    if (ORIGINAL_BG.containsKey(fl)) return;
    try {
        Drawable bg = fl.getBackground();
        if (bg == null) {
            ORIGINAL_BG.put(fl, null);
            return;
        }
        Drawable copy = (bg.getConstantState() != null)
                ? bg.getConstantState().newDrawable().mutate()
                : bg.mutate();
        ORIGINAL_BG.put(fl, copy);
    } catch (Throwable ignored) {
        ORIGINAL_BG.put(fl, null);
    }
}

private static String readImagePath(Context context) {
    try {
        android.content.SharedPreferences sp = context.getSharedPreferences(
                com.xposed.add.config.SettingsKeys.LOCAL_PREF_NAME,
                Context.MODE_PRIVATE
        );
 String v = sp.getString(com.xposed.add.config.SettingsKeys.KEY_COMMENT_BG_IMAGE_PATH, "");
        return v == null ? "" : v;
    } catch (Throwable ignored) {
        return "";
    }
}

private static void restoreOriginalBgWithRetry(FrameLayout fl) {
    Drawable origin = ORIGINAL_BG.get(fl);

    fl.setBackground(cloneDrawable(origin));
    fl.post(() -> fl.setBackground(cloneDrawable(origin)));
    fl.postDelayed(() -> fl.setBackground(cloneDrawable(origin)), 60);
    fl.postDelayed(() -> fl.setBackground(cloneDrawable(origin)), 150);
    fl.postDelayed(() -> fl.setBackground(cloneDrawable(origin)), 300);
}

private static Drawable cloneDrawable(Drawable drawable) {
    if (drawable == null) return null;
    try {
        return drawable.getConstantState() != null
                ? drawable.getConstantState().newDrawable().mutate()
                : drawable.mutate();
    } catch (Throwable ignored) {
        return drawable;
    }
}
}