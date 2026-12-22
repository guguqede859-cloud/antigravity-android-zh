package com.antigravity.zh.engine;

import java.util.Objects;

/**
 * Immutable configuration for the translation engine, hooks, and overlay.
 */
public final class TranslationConfig {
    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_TRANSLATE_ALL = "translate_all_english";
    public static final String KEY_KEEP_OPTIONS_EN = "keep_option_names_english";
    public static final String KEY_CONTENT_SHIELD = "content_shield";
    public static final String KEY_CAPTURE_UNTRANSLATED = "capture_untranslated";
    public static final String KEY_HOOK_RESOURCES = "hook_resources";
    public static final String KEY_HOOK_VIEWS = "hook_views";
    public static final String KEY_HOOK_COMPOSE = "hook_compose_layout";
    public static final String KEY_HOOK_NOTIFICATIONS = "hook_notifications";
    public static final String KEY_HOOK_WEBVIEW = "hook_webview";
    public static final String KEY_OVERLAY_ENABLED = "overlay_enabled";
    public static final String KEY_OVERLAY_STYLE = "overlay_style";
    public static final String KEY_OVERLAY_OPACITY = "overlay_opacity";
    public static final String KEY_CUSTOM_RULES_TEXT = "custom_rules_text";

    public static final int OVERLAY_STYLE_COVER = 0;
    public static final int OVERLAY_STYLE_PILL = 1;

    private static final TranslationConfig DEFAULTS = new Builder().build();

    public final boolean enabled;
    public final boolean translateAllEnglish;
    public final boolean keepOptionNamesEnglish;
    public final boolean contentShieldEnabled;
    public final boolean captureUntranslated;
    public final boolean hookResources;
    public final boolean hookViews;
    public final boolean hookComposeLayout;
    public final boolean hookNotifications;
    public final boolean hookWebView;
    public final boolean overlayEnabled;
    public final int overlayStyle;
    public final int overlayOpacity;

    private TranslationConfig(Builder b) {
        this.enabled = b.enabled;
        this.translateAllEnglish = b.translateAllEnglish;
        this.keepOptionNamesEnglish = b.keepOptionNamesEnglish;
        this.contentShieldEnabled = b.contentShieldEnabled;
        this.captureUntranslated = b.captureUntranslated;
        this.hookResources = b.hookResources;
        this.hookViews = b.hookViews;
        this.hookComposeLayout = b.hookComposeLayout;
        this.hookNotifications = b.hookNotifications;
        this.hookWebView = b.hookWebView;
        this.overlayEnabled = b.overlayEnabled;
        this.overlayStyle = clamp(b.overlayStyle, OVERLAY_STYLE_COVER, OVERLAY_STYLE_PILL);
        this.overlayOpacity = clamp(b.overlayOpacity, 0, 100);
    }

    public static TranslationConfig defaults() {
        return DEFAULTS;
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TranslationConfig)) {
            return false;
        }
        TranslationConfig that = (TranslationConfig) o;
        return enabled == that.enabled
                && translateAllEnglish == that.translateAllEnglish
                && keepOptionNamesEnglish == that.keepOptionNamesEnglish
                && contentShieldEnabled == that.contentShieldEnabled
                && captureUntranslated == that.captureUntranslated
                && hookResources == that.hookResources
                && hookViews == that.hookViews
                && hookComposeLayout == that.hookComposeLayout
                && hookNotifications == that.hookNotifications
                && hookWebView == that.hookWebView
                && overlayEnabled == that.overlayEnabled
                && overlayStyle == that.overlayStyle
                && overlayOpacity == that.overlayOpacity;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                enabled,
                translateAllEnglish,
                keepOptionNamesEnglish,
                contentShieldEnabled,
                captureUntranslated,
                hookResources,
                hookViews,
                hookComposeLayout,
                hookNotifications,
                hookWebView,
                overlayEnabled,
                overlayStyle,
                overlayOpacity
        );
    }

    @Override
    public String toString() {
        return "TranslationConfig{"
                + "enabled=" + enabled
                + ", translateAllEnglish=" + translateAllEnglish
                + ", keepOptionNamesEnglish=" + keepOptionNamesEnglish
                + ", contentShieldEnabled=" + contentShieldEnabled
                + ", captureUntranslated=" + captureUntranslated
                + ", hookResources=" + hookResources
                + ", hookViews=" + hookViews
                + ", hookComposeLayout=" + hookComposeLayout
                + ", hookNotifications=" + hookNotifications
                + ", hookWebView=" + hookWebView
                + ", overlayEnabled=" + overlayEnabled
                + ", overlayStyle=" + overlayStyle
                + ", overlayOpacity=" + overlayOpacity
                + '}';
    }

    public static final class Builder {
        private boolean enabled = true;
        private boolean translateAllEnglish = true;
        private boolean keepOptionNamesEnglish = false;
        private boolean contentShieldEnabled = true;
        private boolean captureUntranslated = false;
        private boolean hookResources = true;
        private boolean hookViews = true;
        private boolean hookComposeLayout = true;
        private boolean hookNotifications = true;
        private boolean hookWebView = false;
        private boolean overlayEnabled = false;
        private int overlayStyle = OVERLAY_STYLE_COVER;
        private int overlayOpacity = 94;

        public Builder() {
        }

        public Builder(TranslationConfig base) {
            if (base != null) {
                this.enabled = base.enabled;
                this.translateAllEnglish = base.translateAllEnglish;
                this.keepOptionNamesEnglish = base.keepOptionNamesEnglish;
                this.contentShieldEnabled = base.contentShieldEnabled;
                this.captureUntranslated = base.captureUntranslated;
                this.hookResources = base.hookResources;
                this.hookViews = base.hookViews;
                this.hookComposeLayout = base.hookComposeLayout;
                this.hookNotifications = base.hookNotifications;
                this.hookWebView = base.hookWebView;
                this.overlayEnabled = base.overlayEnabled;
                this.overlayStyle = base.overlayStyle;
                this.overlayOpacity = base.overlayOpacity;
            }
        }

        public Builder enabled(boolean v) {
            this.enabled = v;
            return this;
        }

        public Builder translateAllEnglish(boolean v) {
            this.translateAllEnglish = v;
            return this;
        }

        public Builder keepOptionNamesEnglish(boolean v) {
            this.keepOptionNamesEnglish = v;
            return this;
        }

        public Builder contentShieldEnabled(boolean v) {
            this.contentShieldEnabled = v;
            return this;
        }

        public Builder captureUntranslated(boolean v) {
            this.captureUntranslated = v;
            return this;
        }

        public Builder hookResources(boolean v) {
            this.hookResources = v;
            return this;
        }

        public Builder hookViews(boolean v) {
            this.hookViews = v;
            return this;
        }

        public Builder hookComposeLayout(boolean v) {
            this.hookComposeLayout = v;
            return this;
        }

        public Builder hookNotifications(boolean v) {
            this.hookNotifications = v;
            return this;
        }

        public Builder hookWebView(boolean v) {
            this.hookWebView = v;
            return this;
        }

        public Builder overlayEnabled(boolean v) {
            this.overlayEnabled = v;
            return this;
        }

        public Builder overlayStyle(int v) {
            this.overlayStyle = v;
            return this;
        }

        public Builder overlayOpacity(int v) {
            this.overlayOpacity = v;
            return this;
        }

        public TranslationConfig build() {
            return new TranslationConfig(this);
        }
    }
}
