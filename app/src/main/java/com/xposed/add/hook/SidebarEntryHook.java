package com.xposed.add.hook;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.xposed.add.config.SettingsKeys;
import com.xposed.add.ui.InAppSettingsDialog;

import java.lang.reflect.Executable;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

public final class SidebarEntryHook {

    private static final String TAG = "com.xposed.add";
    private static final String TARGET_PKG = "com.ss.android.ugc.aweme";
    private static final String TARGET_TEXT_ID_NAME = "kur";
    private static final String ENTRY_TAG = "xposed_sidebar_entry_tag";

    private static final String MODULE_PKG_FALLBACK = "com.xposed.add";
    private static final String MODULE_ICON_NAME = "ic_module_entry";

    private static final String[] SIDEBAR_ORIGINS = new String[]{
            "观看历史", "离线缓存", "稍后再看", "我的转化记录",
            "抖音创作者中心", "直播广场", "附近团购", "放映厅", "使用管理助手"
    };

    // 这两个 key 用于 UI 恢复“自定义颜色是否选中”和“自定义颜色值”
    private static final String KEY_COMMENT_BG_CUSTOM_COLOR = "comment_bg_custom_color";
    private static final String KEY_COMMENT_BG_USE_CUSTOM = "comment_bg_use_custom";

    private static final AtomicBoolean INSTALLED = new AtomicBoolean(false);

    private SidebarEntryHook() {
    }

    public static void install(XposedModule module) {
        if (!INSTALLED.compareAndSet(false, true)) return;

        try {
            Method setText = TextView.class.getDeclaredMethod("setText", CharSequence.class);
            XposedInterface.HookBuilder builder = module.hook((Executable) setText);
            bindHooker(module, builder);
            module.log(Log.INFO, TAG, "SidebarEntryHook installed");
        } catch (Throwable t) {
            module.log(Log.ERROR, TAG, "SidebarEntryHook install failed", t);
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

            Object thisObj = readThisObject(chain);
            if (!(thisObj instanceof TextView)) return result;

            TextView tv = (TextView) thisObj;
            Context context = tv.getContext();
            if (context == null || !TARGET_PKG.equals(context.getPackageName())) return result;

            int id = tv.getId();
            if (id == View.NO_ID || id == 0) return result;

            String idName;
            try {
                idName = tv.getResources().getResourceEntryName(id);
            } catch (Throwable ignored) {
                return result;
            }

            if (!TARGET_TEXT_ID_NAME.equals(idName)) return result;

            tryInjectEntry(module, tv);
            return result;
        };

        Object hookerProxy = Proxy.newProxyInstance(
                hookerType.getClassLoader(),
                new Class<?>[]{hookerType},
                handler
        );

        bindMethod.setAccessible(true);
        bindMethod.invoke(builder, hookerProxy);
        module.log(Log.INFO, TAG, "SidebarEntryHook bound: " + bindMethod.getName());
    }

    private static void tryInjectEntry(XposedModule module, TextView anchor) {
        try {
            GridLayout grid = findNearestGridLayout(anchor);
            if (grid == null) return;
            if (alreadyInjected(grid)) return;

            View sampleItem = findSampleItem(grid);
            View entry = buildEntryView(module, anchor.getContext(), sampleItem);
            if (entry == null) return;

            entry.setLayoutParams(buildFinalGridLayoutParams(grid, sampleItem));
            grid.addView(entry);
            module.log(Log.INFO, TAG, "Sidebar entry added");
        } catch (Throwable t) {
            module.log(Log.ERROR, TAG, "tryInjectEntry failed", t);
        }
    }

    private static View buildEntryView(XposedModule module, Context context, View sampleItem) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setClickable(true);
        root.setFocusable(true);
        root.setTag(ENTRY_TAG);

        copyBackground(sampleItem, root);
        copyPadding(sampleItem, root);

        ImageView icon = new ImageView(context);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(context, 24), dp(context, 24));
        iconLp.bottomMargin = dp(context, 6);
        icon.setLayoutParams(iconLp);
        applyModuleIcon(module, context, icon);

        TextView text = new TextView(context);
        text.setText("模块设置");
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        text.setGravity(Gravity.CENTER);
        applyTextStyleFromSample(sampleItem, text, context);

        root.addView(icon);
        root.addView(text);

        View.OnTouchListener openTouch = (v, event) -> {
            if (event.getAction() != MotionEvent.ACTION_UP) return true;

            Activity activity = findActivity(context);
            if (activity == null || activity.isFinishing()) {
                Toast.makeText(context, "无法获取页面上下文", Toast.LENGTH_SHORT).show();
                return true;
            }

            String process = "";
            try {
                process = Application.getProcessName();
            } catch (Throwable ignored) {
            }

            if (!TARGET_PKG.equals(process)) {
                Toast.makeText(activity, "请在主进程页面操作", Toast.LENGTH_SHORT).show();
                return true;
            }

            android.content.SharedPreferences sp = activity.getSharedPreferences(
                    SettingsKeys.LOCAL_PREF_NAME, Context.MODE_PRIVATE
            );

            boolean currentToast = sp.getBoolean(SettingsKeys.KEY_STARTUP_TOAST, true);
            boolean currentCommentBgEnabled = sp.getBoolean(SettingsKeys.KEY_COMMENT_BG_ENABLED, true);
            String currentCommentBgColor = sp.getString(
                    SettingsKeys.KEY_COMMENT_BG_COLOR, SettingsKeys.DEFAULT_COMMENT_BG_COLOR
            );
            if (currentCommentBgColor == null || currentCommentBgColor.trim().isEmpty()) {
                currentCommentBgColor = SettingsKeys.DEFAULT_COMMENT_BG_COLOR;
            }

            String currentCustomColor = sp.getString(KEY_COMMENT_BG_CUSTOM_COLOR, currentCommentBgColor);
            if (currentCustomColor == null || currentCustomColor.trim().isEmpty()) {
                currentCustomColor = currentCommentBgColor;
            }

            boolean currentUseCustom = sp.getBoolean(KEY_COMMENT_BG_USE_CUSTOM, false);

            LinkedHashMap<String, String> currentReplacements = readReplacements(activity);

String currentBgMode = sp.getString(SettingsKeys.KEY_COMMENT_BG_MODE, "color");
if (currentBgMode == null || currentBgMode.trim().isEmpty()) {
    currentBgMode = "color";
}

String currentImagePath = sp.getString(SettingsKeys.KEY_COMMENT_BG_IMAGE_PATH, "");
if (currentImagePath == null) {
    currentImagePath = "";
}

InAppSettingsDialog.show(
        activity,
        currentToast,
        currentCommentBgEnabled,
        currentCommentBgColor,
        currentCustomColor,
        currentUseCustom,
        currentBgMode,
        currentImagePath,
        currentReplacements,
        () -> {
            try {
                android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                activity.startActivityForResult(pick, 0xA61D);
            } catch (Throwable e) {
                Toast.makeText(activity, "无法打开选图器", Toast.LENGTH_SHORT).show();
            }
        },
        (toastEnabled, commentBgEnabled, bgMode, commentBgColor, customColor, useCustomColor, commentBgImagePath, replacements) -> {
            android.content.SharedPreferences.Editor editor = sp.edit();

            editor.putBoolean(SettingsKeys.KEY_STARTUP_TOAST, toastEnabled);
            editor.putBoolean(SettingsKeys.KEY_COMMENT_BG_ENABLED, commentBgEnabled);
            editor.putString(SettingsKeys.KEY_COMMENT_BG_MODE, bgMode);

            String finalColor = (commentBgColor == null || commentBgColor.trim().isEmpty())
                    ? SettingsKeys.DEFAULT_COMMENT_BG_COLOR
                    : commentBgColor;
            editor.putString(SettingsKeys.KEY_COMMENT_BG_COLOR, finalColor);

            String finalCustom = (customColor == null || customColor.trim().isEmpty())
                    ? finalColor
                    : customColor;
            editor.putString(KEY_COMMENT_BG_CUSTOM_COLOR, finalCustom);
            editor.putBoolean(KEY_COMMENT_BG_USE_CUSTOM, useCustomColor);

            editor.putString(SettingsKeys.KEY_COMMENT_BG_IMAGE_PATH,
                    commentBgImagePath == null ? "" : commentBgImagePath.trim());

            boolean ok1 = editor.commit();
            boolean ok2 = saveReplacements(activity, replacements);

            Toast.makeText(activity, (ok1 && ok2) ? "保存成功" : "保存失败", Toast.LENGTH_SHORT).show();
        }
);
            return true;
        };

        root.setOnTouchListener(openTouch);
        icon.setOnTouchListener(openTouch);
        text.setOnTouchListener(openTouch);

        return root;
    }

    private static LinkedHashMap<String, String> readReplacements(Context context) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        android.content.SharedPreferences sp = context.getSharedPreferences(
                SettingsKeys.LOCAL_PREF_NAME, Context.MODE_PRIVATE
        );
        for (String origin : SIDEBAR_ORIGINS) {
            out.put(origin, sp.getString(SettingsKeys.KEY_REPLACE_PREFIX + origin, origin));
        }
        return out;
    }

    private static boolean saveReplacements(Context context, LinkedHashMap<String, String> map) {
        android.content.SharedPreferences.Editor editor = context.getSharedPreferences(
                SettingsKeys.LOCAL_PREF_NAME, Context.MODE_PRIVATE
        ).edit();

        for (Map.Entry<String, String> e : map.entrySet()) {
            editor.putString(SettingsKeys.KEY_REPLACE_PREFIX + e.getKey(), e.getValue());
        }
        return editor.commit();
    }

    private static GridLayout findNearestGridLayout(View start) {
        View current = start;
        while (current != null) {
            if (current instanceof GridLayout) return (GridLayout) current;
            ViewParent parent = current.getParent();
            current = (parent instanceof View) ? (View) parent : null;
        }
        return null;
    }

    private static boolean alreadyInjected(GridLayout grid) {
        for (int i = 0; i < grid.getChildCount(); i++) {
            View child = grid.getChildAt(i);
            if (ENTRY_TAG.equals(child.getTag())) return true;
        }
        return false;
    }

    private static View findSampleItem(GridLayout grid) {
        for (int i = 0; i < grid.getChildCount(); i++) {
            View child = grid.getChildAt(i);
            if (child instanceof ViewGroup) return child;
        }
        return null;
    }

    private static ViewGroup.LayoutParams buildFinalGridLayoutParams(GridLayout grid, View sampleItem) {
        int position = grid.getChildCount();
        int columnCount = grid.getColumnCount();
        if (columnCount <= 0) columnCount = 3;

        int row = position / columnCount;
        int col = position % columnCount;

        GridLayout.LayoutParams out = new GridLayout.LayoutParams(
                GridLayout.spec(row),
                GridLayout.spec(col)
        );

        if (sampleItem != null && sampleItem.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams src = (ViewGroup.MarginLayoutParams) sampleItem.getLayoutParams();
            out.width = src.width;
            out.height = src.height;
            out.setMargins(src.leftMargin, src.topMargin, src.rightMargin, src.bottomMargin);
        } else {
            out.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            out.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        }
        return out;
    }

    private static void applyModuleIcon(XposedModule module, Context hostContext, ImageView target) {
        try {
            String apkPath = module.getModuleApplicationInfo().sourceDir;
            AssetManager am = AssetManager.class.getDeclaredConstructor().newInstance();
            Method addAssetPath = AssetManager.class.getMethod("addAssetPath", String.class);
            int cookie = (int) addAssetPath.invoke(am, apkPath);
            if (cookie == 0) throw new RuntimeException("addAssetPath failed");

            Resources hostRes = hostContext.getResources();
            Resources moduleRes = new Resources(am, hostRes.getDisplayMetrics(), hostRes.getConfiguration());

            String modulePkg = module.getModuleApplicationInfo() != null
                    ? module.getModuleApplicationInfo().packageName
                    : MODULE_PKG_FALLBACK;

            int resId = moduleRes.getIdentifier(MODULE_ICON_NAME, "drawable", modulePkg);
            if (resId != 0) {
                target.setImageDrawable(moduleRes.getDrawable(resId, null));
                target.clearColorFilter();
                target.setAlpha(1f);
                return;
            }
        } catch (Throwable ignored) {
        }

        target.setImageResource(android.R.drawable.ic_menu_manage);
    }

    private static void applyTextStyleFromSample(View sampleItem, TextView target, Context context) {
        if (sampleItem == null) return;
        try {
            int textId = context.getResources().getIdentifier(TARGET_TEXT_ID_NAME, "id", TARGET_PKG);
            if (textId == 0) return;
            View v = sampleItem.findViewById(textId);
            if (v instanceof TextView) {
                TextView src = (TextView) v;
                target.setTextColor(src.getTextColors());
                target.setTextSize(TypedValue.COMPLEX_UNIT_PX, src.getTextSize());
                target.setTypeface(src.getTypeface());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void copyBackground(View sample, View target) {
        if (sample == null || target == null) return;
        try {
            Drawable bg = sample.getBackground();
            if (bg == null) return;
            Drawable copy = (bg.getConstantState() != null) ? bg.getConstantState().newDrawable() : bg;
            target.setBackground(copy);
        } catch (Throwable ignored) {
        }
    }

    private static void copyPadding(View sample, View target) {
        if (sample == null || target == null) return;
        try {
            target.setPadding(
                    sample.getPaddingLeft(),
                    sample.getPaddingTop(),
                    sample.getPaddingRight(),
                    sample.getPaddingBottom()
            );
        } catch (Throwable ignored) {
        }
    }

    private static Activity findActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) return (Activity) current;
            current = ((ContextWrapper) current).getBaseContext();
        }
        return null;
    }

    private static int dp(Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()
        );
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