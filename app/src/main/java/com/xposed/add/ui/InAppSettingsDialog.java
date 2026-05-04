package com.xposed.add.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public final class InAppSettingsDialog {

    public interface OnSaveListener {
        void onSave(
                boolean startupToastEnabled,
                boolean commentBgEnabled,
                String bgMode,                  // color | image
                String commentBgColor,
                String currentCustomColor,
                boolean useCustomColor,
                String commentBgImagePath,      // 新增：图片路径
                LinkedHashMap<String, String> replacements
        );
    }

    private interface ColorSaveCallback {
        void onColorSaved(String newColor);
    }

    private interface TextSaveCallback {
        void onTextSaved(String text);
    }

    private InAppSettingsDialog() {}

    public static void show(
        Activity activity,
        boolean initialStartupToastEnabled,
        boolean initialCommentBgEnabled,
        String initialCommentBgColor,
        String initialCustomColor,
        boolean initialUseCustomColor,
        String initialBgMode,
        String initialImagePath,
        LinkedHashMap<String, String> initialReplacements,
        Runnable onPickImageClick,
        OnSaveListener listener
) {
    final String[] sidebarItems = new String[]{
            "观看历史", "离线缓存", "稍后再看", "我的转化记录",
            "抖音创作者中心", "直播广场", "附近团购", "放映厅", "使用管理助手"
    };

    final String[] presetColors = new String[]{
            "#FF2E2E2E", "#FFFFFFFF", "#FF000000", "#FFFF4D4F", "#FF52C41A", "#FF1677FF"
    };

    final LinkedHashMap<String, String> working = new LinkedHashMap<>();
    if (initialReplacements != null) working.putAll(initialReplacements);
    for (String s : sidebarItems) if (!working.containsKey(s)) working.put(s, s);

    final String[] selectedColor = new String[]{
            TextUtils.isEmpty(initialCommentBgColor) ? "#FF2E2E2E" : initialCommentBgColor
    };
    final String[] customColor = new String[]{
            TextUtils.isEmpty(initialCustomColor) ? selectedColor[0] : initialCustomColor
    };
    final boolean[] useCustom = new boolean[]{initialUseCustomColor};
    final String[] bgMode = new String[]{TextUtils.isEmpty(initialBgMode) ? "color" : initialBgMode};
    final String[] imagePath = new String[]{initialImagePath == null ? "" : initialImagePath};

    int outerPad = dp(activity, 14);
    int cardPad = dp(activity, 16);

    LinearLayout outer = new LinearLayout(activity);
    outer.setOrientation(LinearLayout.VERTICAL);
    outer.setPadding(outerPad, outerPad, outerPad, outerPad);

    LinearLayout card = new LinearLayout(activity);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(cardPad, cardPad, cardPad, cardPad);
    card.setBackground(buildWhiteCardBg(activity));
    outer.addView(card);

    TextView title = new TextView(activity);
    title.setText("模块设置");
    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
    title.setTextColor(0xFF111111);
    card.addView(title);

    addSpace(activity, card, 12);

    LinearLayout pageContainer = new LinearLayout(activity);
    pageContainer.setOrientation(LinearLayout.VERTICAL);
    card.addView(pageContainer);

    // ===== 一级页 =====
    LinearLayout pageMain = new LinearLayout(activity);
    pageMain.setOrientation(LinearLayout.VERTICAL);

    pageMain.addView(buildCategoryTitle(activity, "开发"));
    addSpace(activity, pageMain, 8);

    LinearLayout rowToast = buildGrayRow(activity);
    TextView toastTitle = buildRowTitle(activity, "启动提示Toast");
    rowToast.addView(toastTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    Switch toastSwitch = new Switch(activity);
    toastSwitch.setChecked(initialStartupToastEnabled);
    rowToast.addView(toastSwitch);
    pageMain.addView(rowToast);

    addSpace(activity, pageMain, 14);

    pageMain.addView(buildCategoryTitle(activity, "评论区"));
    addSpace(activity, pageMain, 8);

    LinearLayout rowComment = buildGrayRow(activity);
    LinearLayout commentTextBox = new LinearLayout(activity);
    commentTextBox.setOrientation(LinearLayout.VERTICAL);
    rowComment.addView(commentTextBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

    TextView commentTitle = buildRowTitle(activity, "评论区背景");
    commentTextBox.addView(commentTitle);

    TextView commentSub = new TextView(activity);
    commentSub.setText(buildCommentSubText(initialCommentBgEnabled, selectedColor[0], useCustom[0], bgMode[0], imagePath[0]));
    commentSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    commentSub.setTextColor(0xFF888888);
    commentTextBox.addView(commentSub);

    rowComment.addView(buildArrow(activity));
    pageMain.addView(rowComment);

    addSpace(activity, pageMain, 14);

    pageMain.addView(buildCategoryTitle(activity, "侧边栏"));
    addSpace(activity, pageMain, 8);

    LinearLayout rowReplace = buildGrayRow(activity);
    TextView replaceTitle = buildRowTitle(activity, "侧边栏文本替换");
    rowReplace.addView(replaceTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    rowReplace.addView(buildArrow(activity));
    pageMain.addView(rowReplace);

    // ===== 二级页：评论区背景 =====
    LinearLayout pageComment = new LinearLayout(activity);
    pageComment.setOrientation(LinearLayout.VERTICAL);
    pageComment.setVisibility(View.GONE);

    LinearLayout rowCommentBack = buildGrayRow(activity);
    TextView commentBack = buildRowTitle(activity, "< 返回");
    commentBack.setTextColor(0xFF1677FF);
    rowCommentBack.addView(commentBack);
    pageComment.addView(rowCommentBack);

    addSpace(activity, pageComment, 10);

    LinearLayout rowCommentEnable = buildGrayRow(activity);
    TextView enableTitle = buildRowTitle(activity, "启用评论区背景");
    rowCommentEnable.addView(enableTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    Switch commentEnableSwitch = new Switch(activity);
    commentEnableSwitch.setChecked(initialCommentBgEnabled);
    rowCommentEnable.addView(commentEnableSwitch);
    pageComment.addView(rowCommentEnable);

    addSpace(activity, pageComment, 10);

    LinearLayout modeCard = buildGrayRow(activity);
    modeCard.setOrientation(LinearLayout.VERTICAL);
    TextView modeTitle = buildRowTitle(activity, "背景模式");
    modeCard.addView(modeTitle);
    addSpace(activity, modeCard, 8);

    RadioGroup modeGroup = new RadioGroup(activity);
    modeGroup.setOrientation(RadioGroup.VERTICAL);

    RadioButton rbColor = new RadioButton(activity);
    rbColor.setText("纯色背景");
    modeGroup.addView(rbColor);

    RadioButton rbImage = new RadioButton(activity);
    rbImage.setText("图片背景");
    modeGroup.addView(rbImage);

    modeCard.addView(modeGroup);
    pageComment.addView(modeCard);

    addSpace(activity, pageComment, 10);

    LinearLayout colorModeContainer = new LinearLayout(activity);
    colorModeContainer.setOrientation(LinearLayout.VERTICAL);
    pageComment.addView(colorModeContainer);

    LinearLayout imageModeContainer = new LinearLayout(activity);
    imageModeContainer.setOrientation(LinearLayout.VERTICAL);
    pageComment.addView(imageModeContainer);

    // 纯色
    List<LinearLayout> presetRows = new ArrayList<>();
    List<String> presetCodes = new ArrayList<>();
    final LinearLayout[] customRowRef = new LinearLayout[1];

    for (String code : presetColors) {
        LinearLayout row = buildGrayRow(activity);

        TextView name = buildRowTitle(activity, code);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View swatch = new View(activity);
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24));
        swatch.setLayoutParams(swLp);
        swatch.setBackground(buildColorSwatch(activity, code));
        row.addView(swatch);

        row.setOnClickListener(v -> {
            useCustom[0] = false;
            selectedColor[0] = code;
            refreshPresetSelection(activity, presetRows, presetCodes, selectedColor[0], false);
            refreshCustomSelection(activity, customRowRef[0], false);
            commentSub.setText(buildCommentSubText(commentEnableSwitch.isChecked(), selectedColor[0], useCustom[0], bgMode[0], imagePath[0]));
        });

        presetRows.add(row);
        presetCodes.add(code);

        colorModeContainer.addView(row);
        addSpace(activity, colorModeContainer, 8);
    }

    LinearLayout customRow = buildGrayRow(activity);
    customRowRef[0] = customRow;

    LinearLayout customLeft = new LinearLayout(activity);
    customLeft.setOrientation(LinearLayout.VERTICAL);
    customRow.addView(customLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

    TextView customTitle = buildRowTitle(activity, "自定义颜色");
    customLeft.addView(customTitle);

    TextView customColorCode = new TextView(activity);
    customColorCode.setText("长按设置 · " + customColor[0]);
    customColorCode.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
    customColorCode.setTextColor(0xFF888888);
    customLeft.addView(customColorCode);

    View customSwatch = new View(activity);
    LinearLayout.LayoutParams customSwLp = new LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24));
    customSwatch.setLayoutParams(customSwLp);
    customSwatch.setBackground(buildColorSwatch(activity, customColor[0]));
    customRow.addView(customSwatch);

    customRow.setOnClickListener(v -> {
        useCustom[0] = true;
        selectedColor[0] = customColor[0];
        refreshPresetSelection(activity, presetRows, presetCodes, selectedColor[0], true);
        refreshCustomSelection(activity, customRow, true);
        commentSub.setText(buildCommentSubText(commentEnableSwitch.isChecked(), selectedColor[0], useCustom[0], bgMode[0], imagePath[0]));
    });

    customRow.setOnLongClickListener(v -> {
        showCustomColorDialog(activity, customColor[0], newColor -> {
            customColor[0] = newColor;
            customColorCode.setText("长按设置 · " + customColor[0]);
            customSwatch.setBackground(buildColorSwatch(activity, customColor[0]));
            useCustom[0] = true;
            selectedColor[0] = customColor[0];
            refreshPresetSelection(activity, presetRows, presetCodes, selectedColor[0], true);
            refreshCustomSelection(activity, customRow, true);
            commentSub.setText(buildCommentSubText(commentEnableSwitch.isChecked(), selectedColor[0], useCustom[0], bgMode[0], imagePath[0]));
        });
        return true;
    });

    colorModeContainer.addView(customRow);

    if (useCustom[0]) selectedColor[0] = customColor[0];
    refreshPresetSelection(activity, presetRows, presetCodes, selectedColor[0], useCustom[0]);
    refreshCustomSelection(activity, customRow, useCustom[0]);

    // 图片（先样式）
    LinearLayout rowImagePick = buildGrayRow(activity);
LinearLayout imageTextBox = new LinearLayout(activity);
imageTextBox.setOrientation(LinearLayout.VERTICAL);
rowImagePick.addView(imageTextBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

TextView imageTitle = buildRowTitle(activity, "自定义图片");
imageTextBox.addView(imageTitle);

TextView imageSub = new TextView(activity);
imageSub.setText(TextUtils.isEmpty(imagePath[0]) ? "点击选择图片" : imagePath[0]);
imageSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
imageSub.setTextColor(0xFF888888);
imageTextBox.addView(imageSub);

rowImagePick.addView(buildArrow(activity));
imageModeContainer.addView(rowImagePick);

// 清除图片行（默认按是否有路径显示/隐藏）
addSpace(activity, imageModeContainer, 8);

LinearLayout rowClearImage = buildGrayRow(activity);
TextView clearTitle = buildRowTitle(activity, "清除图片");
clearTitle.setTextColor(0xFFE53935);
rowClearImage.addView(clearTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

TextView clearSub = new TextView(activity);
clearSub.setText("恢复默认");
clearSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
clearSub.setTextColor(0xFF999999);
rowClearImage.addView(clearSub);

//rowClearImage.setVisibility(TextUtils.isEmpty(imagePath[0]) ? View.GONE : View.VISIBLE);
imageModeContainer.addView(rowClearImage);

// 点选图：先回调系统选图器（外部处理）；这里先提示
rowImagePick.setOnClickListener(v -> {
    if (onPickImageClick != null) {
        onPickImageClick.run();
    } else {
        Toast.makeText(activity, "选图入口未绑定", Toast.LENGTH_SHORT).show();
    }

    // 先做占位反馈：用户点击选图后先显示清除入口（避免“没反应”的感觉）
    // 真正路径显示依赖外部回写 imagePath（下一步在 SidebarEntryHook 接收结果）
    rowClearImage.setVisibility(View.VISIBLE);
    if (TextUtils.isEmpty(imagePath[0])) {
        imageSub.setText("已触发选图，请返回后保存");
    }
});

rowClearImage.setOnClickListener(v -> {
    imagePath[0] = "";
    imageSub.setText("点击选择图片");
    rowClearImage.setVisibility(View.GONE);
    commentSub.setText(buildCommentSubText(
            commentEnableSwitch.isChecked(),
            selectedColor[0],
            useCustom[0],
            bgMode[0],
            imagePath[0]
    ));
});

rowClearImage.setVisibility(TextUtils.isEmpty(imagePath[0]) ? View.GONE : View.VISIBLE);

    // 初始化模式
    if ("image".equals(bgMode[0])) {
        rbImage.setChecked(true);
        colorModeContainer.setVisibility(View.GONE);
        imageModeContainer.setVisibility(View.VISIBLE);
    } else {
        rbColor.setChecked(true);
        colorModeContainer.setVisibility(View.VISIBLE);
        imageModeContainer.setVisibility(View.GONE);
    }

    modeGroup.setOnCheckedChangeListener((group, checkedId) -> {
        if (checkedId == rbColor.getId()) {
            bgMode[0] = "color";
            colorModeContainer.setVisibility(View.VISIBLE);
            imageModeContainer.setVisibility(View.GONE);
        } else {
            bgMode[0] = "image";
            colorModeContainer.setVisibility(View.GONE);
            imageModeContainer.setVisibility(View.VISIBLE);
        }
        commentSub.setText(buildCommentSubText(commentEnableSwitch.isChecked(), selectedColor[0], useCustom[0], bgMode[0], imagePath[0]));
    });

    // ===== 二级页：侧边栏 =====
    LinearLayout pageReplace = new LinearLayout(activity);
    pageReplace.setOrientation(LinearLayout.VERTICAL);
    pageReplace.setVisibility(View.GONE);

    LinearLayout rowReplaceBack = buildGrayRow(activity);
    TextView replaceBack = buildRowTitle(activity, "< 返回");
    replaceBack.setTextColor(0xFF1677FF);
    rowReplaceBack.addView(replaceBack);
    pageReplace.addView(rowReplaceBack);

    addSpace(activity, pageReplace, 10);

    for (String origin : sidebarItems) {
        pageReplace.addView(buildReplaceItem(activity, origin, working));
        addSpace(activity, pageReplace, 8);
    }

    pageContainer.addView(pageMain);
    pageContainer.addView(pageComment);
    pageContainer.addView(pageReplace);

    rowComment.setOnClickListener(v -> v.postDelayed(() -> {
        pageMain.setVisibility(View.GONE);
        pageComment.setVisibility(View.VISIBLE);
        pageReplace.setVisibility(View.GONE);
    }, 80));

    rowReplace.setOnClickListener(v -> v.postDelayed(() -> {
        pageMain.setVisibility(View.GONE);
        pageComment.setVisibility(View.GONE);
        pageReplace.setVisibility(View.VISIBLE);
    }, 80));

    rowCommentBack.setOnClickListener(v -> v.postDelayed(() -> {
        pageComment.setVisibility(View.GONE);
        pageMain.setVisibility(View.VISIBLE);
        pageReplace.setVisibility(View.GONE);
    }, 80));

    rowReplaceBack.setOnClickListener(v -> v.postDelayed(() -> {
        pageReplace.setVisibility(View.GONE);
        pageMain.setVisibility(View.VISIBLE);
        pageComment.setVisibility(View.GONE);
    }, 80));

    commentEnableSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
            commentSub.setText(buildCommentSubText(isChecked, selectedColor[0], useCustom[0], bgMode[0], imagePath[0]))
    );

    addSpace(activity, card, 14);

    LinearLayout btnRow = new LinearLayout(activity);
    btnRow.setOrientation(LinearLayout.HORIZONTAL);
    card.addView(btnRow);

    TextView btnCancel = buildButton(activity, "关闭", 0xFFF2F3F5, 0xFF333333);
    TextView btnSave = buildButton(activity, "保存", 0xFF1677FF, 0xFFFFFFFF);

    LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(activity, 42), 1f);
    LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(activity, 42), 1f);
    lp2.leftMargin = dp(activity, 10);

    btnRow.addView(btnCancel, lp1);
    btnRow.addView(btnSave, lp2);

    ScrollView scroll = new ScrollView(activity);
    scroll.addView(outer);

    AlertDialog dialog = new AlertDialog.Builder(activity)
            .setView(scroll)
            .create();

    btnCancel.setOnClickListener(v -> dialog.dismiss());
    btnSave.setOnClickListener(v -> {
        if (listener != null) {
            listener.onSave(
                    toastSwitch.isChecked(),
                    commentEnableSwitch.isChecked(),
                    bgMode[0],
                    selectedColor[0],
                    customColor[0],
                    useCustom[0],
                    imagePath[0],
                    working
            );
        }
        dialog.dismiss();
    });

    dialog.show();

    if (dialog.getWindow() != null) {
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        dialog.getWindow().setLayout((int) (dm.widthPixels * 0.90f), ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}

    private static TextView buildCategoryTitle(Activity activity, String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(0xFF8A8A8A);
        return tv;
    }

    private static String buildCommentSubText(boolean enabled, String color, boolean useCustom, String mode, String imagePath) {
        if ("image".equals(mode)) {
            String imageState = TextUtils.isEmpty(imagePath) ? "未设置图片" : "已设置图片";
            return (enabled ? "已开启" : "已关闭") + " / 图片背景 / " + imageState;
        }
        String source = useCustom ? "自定义" : "预设";
        return (enabled ? "已开启" : "已关闭") + " / " + source + " / " + color;
    }

    private static View buildReplaceItem(Activity activity, String origin, LinkedHashMap<String, String> working) {
        LinearLayout row = buildGrayRow(activity);

        LinearLayout textBox = new LinearLayout(activity);
        textBox.setOrientation(LinearLayout.VERTICAL);
        row.addView(textBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = buildRowTitle(activity, origin);
        textBox.addView(title);

        TextView sub = new TextView(activity);
        sub.setText("当前: " + safeText(working.get(origin)));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(0xFF888888);
        textBox.addView(sub);

        TextView edit = new TextView(activity);
        edit.setText("编辑");
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        edit.setTextColor(0xFF1677FF);
        row.addView(edit);

        row.setOnClickListener(v -> showTextEditDialog(activity, origin, working, sub));
        return row;
    }

    private static void showTextEditDialog(
            Activity activity,
            String origin,
            LinkedHashMap<String, String> working,
            TextView subView
    ) {
        EditText input = new EditText(activity);
        input.setHint("输入替换文本");
        input.setText(working.get(origin));

        new AlertDialog.Builder(activity)
                .setTitle("编辑：" + origin)
                .setView(input)
                .setNegativeButton("取消", null)
                .setNeutralButton("恢复原文", (d, w) -> {
                    working.put(origin, origin);
                    subView.setText("当前: " + origin);
                })
                .setPositiveButton("确定", (d, w) -> {
                    String value = input.getText() == null ? "" : input.getText().toString().trim();
                    if (TextUtils.isEmpty(value)) value = origin;
                    working.put(origin, value);
                    subView.setText("当前: " + value);
                })
                .show();
    }

    private static void showCustomColorDialog(Activity activity, String initial, ColorSaveCallback callback) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 4));

        EditText input = new EditText(activity);
        input.setHint("如 #FF2E2E2E");
        input.setText(initial);
        box.addView(input);

        View preview = new View(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 28)
        );
        lp.topMargin = dp(activity, 10);
        preview.setLayoutParams(lp);
        preview.setBackground(buildColorSwatch(activity, initial));
        box.addView(preview);

        Runnable refresh = () -> preview.setBackground(buildColorSwatch(activity, input.getText().toString().trim()));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { refresh.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        new AlertDialog.Builder(activity)
                .setTitle("自定义颜色")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String value = input.getText() == null ? "" : input.getText().toString().trim();
                    if (!TextUtils.isEmpty(value) && callback != null) {
                        callback.onColorSaved(value);
                    }
                })
                .show();
    }

    private static void showSimpleTextDialog(
            Activity activity,
            String title,
            String initial,
            String hint,
            TextSaveCallback callback
    ) {
        EditText input = new EditText(activity);
        input.setHint(hint);
        input.setText(initial == null ? "" : initial);

        new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", (d, w) -> {
                    String value = input.getText() == null ? "" : input.getText().toString();
                    if (callback != null) callback.onTextSaved(value);
                })
                .show();
    }

    private static void refreshPresetSelection(
            Activity activity,
            List<LinearLayout> rows,
            List<String> codes,
            String selected,
            boolean useCustom
    ) {
        for (int i = 0; i < rows.size(); i++) {
            LinearLayout row = rows.get(i);
            String code = codes.get(i);
            boolean selectedPreset = !useCustom && code.equalsIgnoreCase(selected);
            row.setBackground(buildGrayRowBg(activity, selectedPreset));
            applyRipple(activity, row);
        }
    }

    private static void refreshCustomSelection(Activity activity, LinearLayout customRow, boolean selected) {
        if (customRow == null) return;
        customRow.setBackground(buildGrayRowBg(activity, selected));
        applyRipple(activity, customRow);
    }

    private static Drawable buildColorSwatch(Activity activity, String colorText) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(dp(activity, 6));
        try {
            gd.setColor(Color.parseColor(colorText));
        } catch (Throwable ignored) {
            gd.setColor(0xFFCCCCCC);
        }
        return gd;
    }

    private static LinearLayout buildGrayRow(Activity activity) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 12), dp(activity, 12), dp(activity, 12), dp(activity, 12));
        row.setBackground(buildGrayRowBg(activity));
        applyRipple(activity, row);
        return row;
    }

    private static TextView buildRowTitle(Activity activity, String text) {
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tv.setTextColor(0xFF222222);
        return tv;
    }

    private static TextView buildArrow(Activity activity) {
        TextView arrow = new TextView(activity);
        arrow.setText(">");
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        arrow.setTextColor(0xFF999999);
        return arrow;
    }

    private static TextView buildButton(Activity activity, String text, int bgColor, int textColor) {
        TextView btn = new TextView(activity);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        btn.setTextColor(textColor);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(activity, 10));
        btn.setBackground(bg);
        applyRipple(activity, btn);
        return btn;
    }

    private static GradientDrawable buildWhiteCardBg(Activity activity) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFFFF);
        bg.setCornerRadius(dp(activity, 18));
        return bg;
    }

    private static GradientDrawable buildGrayRowBg(Activity activity) {
        return buildGrayRowBg(activity, false);
    }

    private static GradientDrawable buildGrayRowBg(Activity activity, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? 0xFFE9ECF2 : 0xFFF7F8FA);
        bg.setCornerRadius(dp(activity, 12));
        return bg;
    }

    private static void addSpace(Activity activity, LinearLayout parent, int dp) {
        View v = new View(activity);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, dp)
        ));
        parent.addView(v);
    }

    private static String safeText(String s) {
        return s == null ? "" : s;
    }

    private static int dp(Activity activity, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()
        );
    }

        private static void applyRipple(Activity activity, View view) {
        view.setClickable(true);
        view.setFocusable(true);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Drawable base = view.getBackground();
            if (base == null) {
                base = new ColorDrawable(Color.TRANSPARENT);
            }
            RippleDrawable ripple = new RippleDrawable(
                    ColorStateList.valueOf(0x22000000),
                    base,
                    null
            );
            view.setBackground(ripple);
        }
    }
}
