package com.xposed.add.config;

public final class SettingsKeys {
    private SettingsKeys() {}

    public static final String LOCAL_PREF_NAME = "xposed_add_local_settings";

    public static final String KEY_STARTUP_TOAST = "startup_toast_enabled";

    public static final String KEY_COMMENT_BG_ENABLED = "comment_bg_enabled";
    public static final String KEY_COMMENT_BG_COLOR = "comment_bg_color";
    public static final String DEFAULT_COMMENT_BG_COLOR = "#FF2E2E2E";

    public static final String KEY_REPLACE_PREFIX = "replace_";

    // 新增：评论区背景模式 & 图片路径
    public static final String KEY_COMMENT_BG_MODE = "comment_bg_mode"; // color | image
    public static final String KEY_COMMENT_BG_IMAGE_PATH = "comment_bg_image_path";
}