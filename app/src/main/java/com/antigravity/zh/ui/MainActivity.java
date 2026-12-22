package com.antigravity.zh.ui;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.AccessibilityManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.antigravity.zh.common.CaptureStore;
import com.antigravity.zh.common.ModuleConstants;
import com.antigravity.zh.common.ModuleStatus;
import com.antigravity.zh.common.PrefsHelper;
import com.antigravity.zh.engine.DictionaryData;
import com.antigravity.zh.engine.TranslationConfig;
import com.antigravity.zh.engine.TranslationEngine;
import com.antigravity.zh.engine.TranslationResult;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Android SDK manager UI for Antigravity Android ZH.
 * Provides four tabs: Dashboard &amp; Settings (总览), Custom Dictionary Editor (词库),
 * Live Translation Tester (测试), and Diagnostic Capture Inspector (抓词).
 */
public final class MainActivity extends Activity {
    private static final String STATE_ACTIVE_TAB = "active_tab";
    private static final int TAB_DASHBOARD = 0;
    private static final int TAB_DICTIONARY = 1;
    private static final int TAB_TESTER = 2;
    private static final int TAB_CAPTURE = 3;

    private static final int OPACITY_MIN = 60;
    private static final int OPACITY_MAX = 100;
    private static final int MAX_RENDERED_CAPTURES = 200;

    private static final String[] QUICK_TEST_PRESETS = new String[]{
            "Needs you",
            "Request Review",
            "Turbo",
            "Connected · Direct",
            "3 files changed",
            "Continue as Alex",
            "Settings > Permissions",
            "const fn = getUserQuota();"
    };

    private static final String SAMPLE_CUSTOM_RULES =
            "# 自定义汉化词库示例（# 开头为注释）\n"
                    + "# 语法：English = 中文   （优先级高于内置词库）\n"
                    + "# 语法：English          （仅写英文，强制保留原文不翻译）\n"
                    + "Needs you = 需要你处理\n"
                    + "Remote Agents = 远程智能体\n"
                    + "Turbo\n";

    private SharedPreferences prefs;
    private TranslationEngine engine;
    private TranslationConfig currentConfig;
    private Palette palette;
    private boolean isDark;
    private boolean isBindingUi;
    private boolean isTrackingOpacity;
    private int activeTab = TAB_DASHBOARD;

    // Tab chrome
    private final TextView[] tabButtons = new TextView[4];
    private final View[] tabPanels = new View[4];

    // Dashboard status views
    private TextView lsposedBadge;
    private TextView lsposedDetail;
    private TextView a11yBadge;
    private TextView a11yDetail;
    private TextView targetBadge;
    private TextView targetDetail;
    private TextView launchTargetBtn;
    private TextView statWindowsVal;
    private TextView statMobileVal;
    private TextView statDynamicVal;
    private TextView statCoreVal;
    private TextView statCustomVal;
    private TextView corpusMetaText;

    // Dashboard setting controls
    private Switch swEnabled;
    private Switch swTranslateAll;
    private Switch swKeepOptionsEn;
    private Switch swContentShield;
    private Switch swHookResources;
    private Switch swHookViews;
    private Switch swHookCompose;
    private Switch swHookNotifications;
    private Switch swHookWebView;
    private Switch swOverlayEnabled;
    private TextView btnStyleCover;
    private TextView btnStylePill;
    private TextView tvOpacityValue;
    private SeekBar seekOverlayOpacity;

    // Dictionary editor views
    private EditText etCustomRules;
    private TextView tvCustomRuleCount;

    // Live tester views
    private EditText etTestInput;
    private TextView tvTestTierBadge;
    private TextView tvTestLatencyBadge;
    private TextView tvTestOutput;
    private TextView tvTestExplain;

    // Capture inspector views
    private Switch swCaptureUntranslated;
    private TextView tvCaptureSummary;
    private LinearLayout captureListContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            activeTab = savedInstanceState.getInt(STATE_ACTIVE_TAB, TAB_DASHBOARD);
        }

        int nightFlags = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        isDark = nightFlags == Configuration.UI_MODE_NIGHT_YES;
        palette = isDark ? Palette.dark() : Palette.light();
        configureSystemBars();

        prefs = PrefsHelper.getModulePrefs(this);
        engine = EngineHolder.get(this);
        currentConfig = PrefsHelper.loadConfig(prefs);

        View root = buildRootLayout();
        setContentView(root);

        bindConfigToUi();
        loadCustomRulesIntoEditor();
        refreshDashboardStatus();
        refreshCaptureList();
        selectTab(activeTab);

        // Pre-populate tester with an informative default example on first open
        if (etTestInput != null && TextUtils.isEmpty(etTestInput.getText())) {
            etTestInput.setText("Connected · Direct");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        currentConfig = PrefsHelper.loadConfig(prefs);
        bindConfigToUi();
        refreshDashboardStatus();
        refreshCaptureList();
        runLiveTest();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_ACTIVE_TAB, activeTab);
    }

    @SuppressWarnings("deprecation")
    private void configureSystemBars() {
        Window window = getWindow();
        if (window == null) {
            return;
        }
        window.setStatusBarColor(palette.bg);
        window.setNavigationBarColor(palette.bg);
        View decor = window.getDecorView();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(isDark ? 0 : mask, mask);
            }
        } else if (decor != null) {
            int flags = decor.getSystemUiVisibility();
            if (!isDark) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    private View buildRootLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(palette.bg);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top header + segmented tab bar
        LinearLayout topChrome = new LinearLayout(this);
        topChrome.setOrientation(LinearLayout.VERTICAL);
        topChrome.setBackgroundColor(palette.bg);
        topChrome.setPadding(dp(16), dp(14), dp(16), dp(10));

        // Header title row
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("Antigravity 汉化助手");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(21f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(tvTitle);

        TextView tvVersion = createPillBadge("v" + ModuleConstants.VERSION_NAME,
                palette.primaryContainer, palette.onPrimaryContainer);
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.leftMargin = dp(8);
        titleRow.addView(tvVersion, verLp);

        topChrome.addView(titleRow);

        TextView tvSub = new TextView(this);
        tvSub.setText("Google Antigravity 安卓双模汉化 · LSPosed + 免 Root 无障碍");
        tvSub.setTextColor(palette.textMuted);
        tvSub.setTextSize(12f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(3);
        subLp.bottomMargin = dp(12);
        topChrome.addView(tvSub, subLp);

        // 4-tab segmented pill bar
        LinearLayout tabTrack = new LinearLayout(this);
        tabTrack.setOrientation(LinearLayout.HORIZONTAL);
        tabTrack.setBackground(rounded(palette.surfaceVariant, 14, palette.border, 1));
        tabTrack.setPadding(dp(4), dp(4), dp(4), dp(4));

        String[] labels = new String[]{"总览", "词库", "测试", "抓词"};
        for (int i = 0; i < 4; i++) {
            final int index = i;
            TextView tab = new TextView(this);
            tab.setText(labels[i]);
            tab.setGravity(Gravity.CENTER);
            tab.setTextSize(13.5f);
            tab.setPadding(dp(4), dp(9), dp(4), dp(9));
            tab.setSingleLine(true);
            tab.setOnClickListener(v -> selectTab(index));
            LinearLayout.LayoutParams tabLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tabTrack.addView(tab, tabLp);
            tabButtons[i] = tab;
        }
        topChrome.addView(tabTrack);
        root.addView(topChrome, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Tab content frame
        FrameLayout contentFrame = new FrameLayout(this);
        tabPanels[TAB_DASHBOARD] = buildDashboardTab();
        tabPanels[TAB_DICTIONARY] = buildDictionaryTab();
        tabPanels[TAB_TESTER] = buildTesterTab();
        tabPanels[TAB_CAPTURE] = buildCaptureTab();
        for (View panel : tabPanels) {
            contentFrame.addView(panel, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(contentFrame, frameLp);

        // Edge-to-edge system bar & IME insets handling (Android 10 - Android 15+)
        final int baseTopPad = dp(14);
        final int baseSidePad = dp(16);
        final int baseBottomPad = dp(10);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int bottomInset;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets sysBars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                topInset = sysBars.top;
                bottomInset = Math.max(sysBars.bottom, ime.bottom);
            } else {
                topInset = insets.getSystemWindowInsetTop();
                bottomInset = insets.getSystemWindowInsetBottom();
            }
            topChrome.setPadding(baseSidePad, baseTopPad + topInset, baseSidePad, baseBottomPad);
            contentFrame.setPadding(0, 0, 0, bottomInset);
            return insets;
        });

        return root;
    }

    private void selectTab(int index) {
        if (index < 0 || index >= tabPanels.length) {
            index = TAB_DASHBOARD;
        }
        activeTab = index;
        for (int i = 0; i < tabPanels.length; i++) {
            boolean selected = (i == index);
            tabPanels[i].setVisibility(selected ? View.VISIBLE : View.GONE);
            TextView btn = tabButtons[i];
            if (selected) {
                btn.setBackground(rounded(palette.surface, 10, palette.border, 1));
                btn.setTextColor(palette.primary);
                btn.setTypeface(Typeface.DEFAULT_BOLD);
            } else {
                btn.setBackground(null);
                btn.setTextColor(palette.textSecondary);
                btn.setTypeface(Typeface.DEFAULT);
            }
        }
        if (index == TAB_DASHBOARD) {
            refreshDashboardStatus();
        } else if (index == TAB_TESTER) {
            runLiveTest();
        } else if (index == TAB_CAPTURE) {
            refreshCaptureList();
        }
    }

    // =========================================================================
    // Tab 1: Dashboard & Settings (总览)
    // =========================================================================

    private View buildDashboardTab() {
        ScrollView scroll = createTabScrollView();
        LinearLayout content = createTabLinearLayout();
        scroll.addView(content);

        // 1. Status Hero Card
        LinearLayout heroCard = createCard();
        addCardHeader(heroCard, "运行状态与词库概览", "实时检测框架状态、目标应用与本地离线词库");

        // Row A: LSPosed status
        StatusRowRefs lsRow = createStatusItemBlock(heroCard, "LSPosed 模块状态", false);
        lsposedBadge = lsRow.badge;
        lsposedDetail = lsRow.detail;

        addDivider(heroCard);

        // Row B: Accessibility Service status + 1-tap open settings
        StatusRowRefs a11yRow = createStatusItemBlock(heroCard, "免 Root 无障碍服务", true);
        a11yBadge = a11yRow.badge;
        a11yDetail = a11yRow.detail;
        a11yRow.actionBtn.setText("开启设置");
        a11yRow.actionBtn.setOnClickListener(v -> openAccessibilitySettings());

        addDivider(heroCard);

        // Row C: Target App detection + Launch button
        StatusRowRefs targetRow = createStatusItemBlock(heroCard, "Google Antigravity 客户端", true);
        targetBadge = targetRow.badge;
        targetDetail = targetRow.detail;
        launchTargetBtn = targetRow.actionBtn;
        launchTargetBtn.setText("启动应用");
        launchTargetBtn.setOnClickListener(v -> launchTargetApp());

        // Dictionary stats box
        LinearLayout statsPanel = new LinearLayout(this);
        statsPanel.setOrientation(LinearLayout.VERTICAL);
        statsPanel.setBackground(rounded(palette.surfaceVariant, 12, palette.border, 1));
        statsPanel.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsLp.topMargin = dp(12);

        LinearLayout statRow1 = new LinearLayout(this);
        statRow1.setOrientation(LinearLayout.HORIZONTAL);
        statWindowsVal = addStatMetric(statRow1, "Windows 词条");
        statMobileVal = addStatMetric(statRow1, "移动端词条");
        statDynamicVal = addStatMetric(statRow1, "动态规则");
        statsPanel.addView(statRow1);

        LinearLayout statRow2 = new LinearLayout(this);
        statRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams row2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row2Lp.topMargin = dp(8);
        statCoreVal = addStatMetric(statRow2, "核心词表");
        statCustomVal = addStatMetric(statRow2, "自定义词条");
        // Empty 3rd slot to keep 3-column alignment clean
        View spacer = new View(this);
        statRow2.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        statsPanel.addView(statRow2, row2Lp);

        corpusMetaText = new TextView(this);
        corpusMetaText.setTextColor(palette.textMuted);
        corpusMetaText.setTextSize(11.5f);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(8);
        statsPanel.addView(corpusMetaText, metaLp);

        heroCard.addView(statsPanel, statsLp);
        content.addView(heroCard);

        // 2. Core Switches Card
        LinearLayout coreCard = createCard();
        addCardHeader(coreCard, "核心汉化设置", "所有开关修改后立即保存并热重载引擎");

        swEnabled = addSwitchRow(coreCard, "启用汉化总开关",
                "控制 LSPosed 钩子与无障碍浮层的全局汉化开关",
                val -> updateConfigAndNotify(currentConfig.toBuilder().enabled(val).build()));
        addDivider(coreCard);

        swTranslateAll = addSwitchRow(coreCard, "翻译全部英文",
                "开启复合短语分段与核心词组翻译，最大化汉化覆盖率（默认开启）",
                val -> updateConfigAndNotify(currentConfig.toBuilder().translateAllEnglish(val).build()));
        addDivider(coreCard);

        swKeepOptionsEn = addSwitchRow(coreCard, "保留英文专业选项名",
                "保留 Turbo / Request Review 等模式与操作选项的原始英文名（默认关闭）",
                val -> updateConfigAndNotify(currentConfig.toBuilder().keepOptionNamesEnglish(val).build()));
        addDivider(coreCard);

        swContentShield = addSwitchRow(coreCard, "代码与对话防误译护盾",
                "自动跳过代码块、文件路径、URL、JSON 与聊天正文内容（默认开启）",
                val -> updateConfigAndNotify(currentConfig.toBuilder().contentShieldEnabled(val).build()));

        content.addView(coreCard);

        // 3. LSPosed 5-Layer Hook Switches Card
        LinearLayout hookCard = createCard();
        addCardHeader(hookCard, "LSPosed 五层深度 Hook", "建议保持前四项开启；调整 Hook 层后重启 Antigravity 生效");

        swHookResources = addSwitchRow(hookCard, "1. 资源层 Hook (Resources)",
                "拦截字符串资源、复数与格式化模板（性能损耗最低）",
                val -> updateConfigAndNotify(currentConfig.toBuilder().hookResources(val).build()));
        addDivider(hookCard);

        swHookViews = addSwitchRow(hookCard, "2. 视图层 Hook (Views)",
                "拦截 TextView、Button、MenuItem、Dialog 与 Toast 文本",
                val -> updateConfigAndNotify(currentConfig.toBuilder().hookViews(val).build()));
        addDivider(hookCard);

        swHookCompose = addSwitchRow(hookCard, "3. Compose 排版层 Hook",
                "拦截 Jetpack Compose AnnotatedString 与文本布局节点",
                val -> updateConfigAndNotify(currentConfig.toBuilder().hookComposeLayout(val).build()));
        addDivider(hookCard);

        swHookNotifications = addSwitchRow(hookCard, "4. 通知层 Hook (Notifications)",
                "实时汉化系统通知栏的远程任务状态标题、正文与操作按钮",
                val -> updateConfigAndNotify(currentConfig.toBuilder().hookNotifications(val).build()));
        addDivider(hookCard);

        swHookWebView = addSwitchRow(hookCard, "5. WebView 注入 Hook（实验性）",
                "向内嵌 WebView 页面注入本地前端 DOM 汉化脚本（默认关闭）",
                val -> updateConfigAndNotify(currentConfig.toBuilder().hookWebView(val).build()));

        content.addView(hookCard);

        // 4. Non-Root Accessibility Overlay Card
        LinearLayout overlayCard = createCard();
        addCardHeader(overlayCard, "免 Root 无障碍浮层模式", "无需 Root / LSPosed；仅叠加显示译文，不修改目标应用");

        swOverlayEnabled = addSwitchRow(overlayCard, "启用无障碍中文浮层",
                "开启系统无障碍服务后，在 Antigravity 界面自动叠加中文译文",
                val -> updateConfigAndNotify(currentConfig.toBuilder().overlayEnabled(val).build()));
        addDivider(overlayCard);

        // Overlay Style Selector
        TextView tvStyleLabel = new TextView(this);
        tvStyleLabel.setText("浮层显示样式");
        tvStyleLabel.setTextColor(palette.textPrimary);
        tvStyleLabel.setTextSize(14f);
        tvStyleLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams styleLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        styleLabelLp.topMargin = dp(4);
        styleLabelLp.bottomMargin = dp(8);
        overlayCard.addView(tvStyleLabel, styleLabelLp);

        LinearLayout styleSelector = new LinearLayout(this);
        styleSelector.setOrientation(LinearLayout.HORIZONTAL);
        styleSelector.setBackground(rounded(palette.surfaceVariant, 12, palette.border, 1));
        styleSelector.setPadding(dp(4), dp(4), dp(4), dp(4));

        btnStyleCover = new TextView(this);
        btnStyleCover.setText("覆盖贴合");
        btnStyleCover.setGravity(Gravity.CENTER);
        btnStyleCover.setTextSize(13.5f);
        btnStyleCover.setPadding(dp(8), dp(9), dp(8), dp(9));
        btnStyleCover.setOnClickListener(v -> updateConfigAndNotify(
                currentConfig.toBuilder().overlayStyle(TranslationConfig.OVERLAY_STYLE_COVER).build()));

        btnStylePill = new TextView(this);
        btnStylePill.setText("紧凑胶囊");
        btnStylePill.setGravity(Gravity.CENTER);
        btnStylePill.setTextSize(13.5f);
        btnStylePill.setPadding(dp(8), dp(9), dp(8), dp(9));
        btnStylePill.setOnClickListener(v -> updateConfigAndNotify(
                currentConfig.toBuilder().overlayStyle(TranslationConfig.OVERLAY_STYLE_PILL).build()));

        styleSelector.addView(btnStyleCover, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        styleSelector.addView(btnStylePill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        overlayCard.addView(styleSelector);

        // Opacity SeekBar (60% - 100%)
        LinearLayout opacityRow = new LinearLayout(this);
        opacityRow.setOrientation(LinearLayout.HORIZONTAL);
        opacityRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams opacityRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        opacityRowLp.topMargin = dp(14);

        TextView tvOpacityTitle = new TextView(this);
        tvOpacityTitle.setText("浮层背景不透明度");
        tvOpacityTitle.setTextColor(palette.textPrimary);
        tvOpacityTitle.setTextSize(14f);
        tvOpacityTitle.setTypeface(Typeface.DEFAULT_BOLD);
        opacityRow.addView(tvOpacityTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvOpacityValue = createPillBadge("94%", palette.primaryContainer, palette.onPrimaryContainer);
        opacityRow.addView(tvOpacityValue);
        overlayCard.addView(opacityRow, opacityRowLp);

        seekOverlayOpacity = new SeekBar(this);
        seekOverlayOpacity.setMax(OPACITY_MAX - OPACITY_MIN);
        LinearLayout.LayoutParams seekLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        seekLp.topMargin = dp(6);
        seekLp.bottomMargin = dp(12);
        seekOverlayOpacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int opacity = OPACITY_MIN + progress;
                tvOpacityValue.setText(opacity + "%");
                if (fromUser && !isBindingUi && !isTrackingOpacity) {
                    updateConfigAndNotify(currentConfig.toBuilder().overlayOpacity(opacity).build());
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isTrackingOpacity = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isTrackingOpacity = false;
                if (!isBindingUi) {
                    int opacity = OPACITY_MIN + seekBar.getProgress();
                    updateConfigAndNotify(currentConfig.toBuilder().overlayOpacity(opacity).build());
                }
            }
        });
        overlayCard.addView(seekOverlayOpacity, seekLp);

        TextView btnA11ySettings = createActionButton("前往系统无障碍设置", true);
        btnA11ySettings.setOnClickListener(v -> openAccessibilitySettings());
        overlayCard.addView(btnA11ySettings);

        content.addView(overlayCard);
        return scroll;
    }

    // =========================================================================
    // Tab 2: Custom Dictionary Editor (词库)
    // =========================================================================

    private View buildDictionaryTab() {
        ScrollView scroll = createTabScrollView();
        LinearLayout content = createTabLinearLayout();
        scroll.addView(content);

        // Syntax guide card
        LinearLayout guideCard = createCard();
        addCardHeader(guideCard, "自定义词库语法说明", "自定义规则优先级最高，可覆盖内置词库或锁定英文原文");

        TextView tvGuide = new TextView(this);
        tvGuide.setText(
                "• English = 中文　　定义自定义精准译文\n"
                        + "• English　　　　　仅写英文（无等号），强制保留原文不翻译\n"
                        + "• # 注释说明　　　 以 # 开头的行自动忽略");
        tvGuide.setTextColor(palette.textSecondary);
        tvGuide.setTextSize(13f);
        tvGuide.setLineSpacing(dp(4), 1f);
        tvGuide.setBackground(rounded(palette.surfaceVariant, 10, palette.border, 1));
        tvGuide.setPadding(dp(12), dp(10), dp(12), dp(10));
        guideCard.addView(tvGuide);
        content.addView(guideCard);

        // Editor card
        LinearLayout editorCard = createCard();

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(10);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("规则编辑器");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        headerRow.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvCustomRuleCount = createPillBadge("0 条规则", palette.primaryContainer, palette.onPrimaryContainer);
        headerRow.addView(tvCustomRuleCount);
        editorCard.addView(headerRow, hdrLp);

        etCustomRules = new EditText(this);
        etCustomRules.setTypeface(Typeface.MONOSPACE);
        etCustomRules.setTextSize(13f);
        etCustomRules.setTextColor(palette.textPrimary);
        etCustomRules.setHintTextColor(palette.textMuted);
        etCustomRules.setHint("# 每行一条，例如：\nNeeds you = 需要你处理\nTurbo");
        etCustomRules.setGravity(Gravity.TOP | Gravity.START);
        etCustomRules.setMinLines(10);
        etCustomRules.setMaxLines(18);
        etCustomRules.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        etCustomRules.setBackground(rounded(palette.surfaceVariant, 12, palette.border, 1));
        etCustomRules.setPadding(dp(12), dp(12), dp(12), dp(12));
        etCustomRules.setLineSpacing(dp(3), 1f);
        etCustomRules.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateCustomRuleCountBadge(s != null ? s.toString() : "");
            }
        });
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editLp.bottomMargin = dp(12);
        editorCard.addView(etCustomRules, editLp);

        // Action row 1
        LinearLayout btnRow1 = new LinearLayout(this);
        btnRow1.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnSave = createActionButton("保存并生效", true);
        btnSave.setOnClickListener(v -> saveCustomRulesFromEditor());
        TextView btnSample = createActionButton("插入示例", false);
        btnSample.setOnClickListener(v -> insertSampleRules());
        addEqualButtons(btnRow1, btnSave, btnSample);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.bottomMargin = dp(8);
        editorCard.addView(btnRow1, r1Lp);

        // Action row 2
        LinearLayout btnRow2 = new LinearLayout(this);
        btnRow2.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnImport = createActionButton("从剪贴板导入", false);
        btnImport.setOnClickListener(v -> importCustomRulesFromClipboard());
        TextView btnExport = createActionButton("复制导出", false);
        btnExport.setOnClickListener(v -> copyCustomRulesToClipboard());
        addEqualButtons(btnRow2, btnImport, btnExport);
        editorCard.addView(btnRow2);

        content.addView(editorCard);
        return scroll;
    }

    // =========================================================================
    // Tab 3: Live Translation Tester (测试)
    // =========================================================================

    private View buildTesterTab() {
        ScrollView scroll = createTabScrollView();
        LinearLayout content = createTabLinearLayout();
        scroll.addView(content);

        // Input card
        LinearLayout inputCard = createCard();
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(10);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("实时翻译测试台");
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        headerRow.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnClearCache = createSmallPillButton("清缓存重测");
        btnClearCache.setOnClickListener(v -> {
            engine.clearCache();
            runLiveTest();
            showToast("已清空引擎缓存并重新测速");
        });
        headerRow.addView(btnClearCache);
        inputCard.addView(headerRow, hdrLp);

        // Input box + clear button row
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);

        etTestInput = new EditText(this);
        etTestInput.setHint("输入任意英文文本，实时查看翻译与耗时...");
        etTestInput.setTextColor(palette.textPrimary);
        etTestInput.setHintTextColor(palette.textMuted);
        etTestInput.setTextSize(14.5f);
        etTestInput.setBackground(rounded(palette.surfaceVariant, 12, palette.border, 1));
        etTestInput.setPadding(dp(12), dp(11), dp(12), dp(11));
        etTestInput.setMaxLines(4);
        etTestInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                runLiveTest();
            }
        });
        inputRow.addView(etTestInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView btnClear = createSmallPillButton("清空");
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clearLp.leftMargin = dp(8);
        btnClear.setOnClickListener(v -> etTestInput.setText(""));
        inputRow.addView(btnClear, clearLp);
        inputCard.addView(inputRow);

        // Preset buttons
        TextView tvPresetTitle = new TextView(this);
        tvPresetTitle.setText("快捷测试用例（点击填入）");
        tvPresetTitle.setTextColor(palette.textMuted);
        tvPresetTitle.setTextSize(12f);
        LinearLayout.LayoutParams ptLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptLp.topMargin = dp(12);
        ptLp.bottomMargin = dp(8);
        inputCard.addView(tvPresetTitle, ptLp);

        // Render preset chips cleanly in pairs (2 per row) so text never clips
        for (int i = 0; i < QUICK_TEST_PRESETS.length; i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = dp(6);

            TextView chip1 = createPresetChip(QUICK_TEST_PRESETS[i]);
            LinearLayout.LayoutParams c1Lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            c1Lp.rightMargin = dp(6);
            row.addView(chip1, c1Lp);

            if (i + 1 < QUICK_TEST_PRESETS.length) {
                TextView chip2 = createPresetChip(QUICK_TEST_PRESETS[i + 1]);
                row.addView(chip2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            }
            inputCard.addView(row, rowLp);
        }

        content.addView(inputCard);

        // Live output card
        LinearLayout outputCard = createCard();
        LinearLayout outHeader = new LinearLayout(this);
        outHeader.setOrientation(LinearLayout.HORIZONTAL);
        outHeader.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams outHdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        outHdrLp.bottomMargin = dp(10);

        TextView tvOutLabel = new TextView(this);
        tvOutLabel.setText("翻译结果");
        tvOutLabel.setTextColor(palette.textPrimary);
        tvOutLabel.setTextSize(15.5f);
        tvOutLabel.setTypeface(Typeface.DEFAULT_BOLD);
        outHeader.addView(tvOutLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvTestTierBadge = createPillBadge("NONE", palette.surfaceVariant, palette.textSecondary);
        outHeader.addView(tvTestTierBadge);

        tvTestLatencyBadge = createPillBadge("0.0 μs", palette.primaryContainer, palette.onPrimaryContainer);
        LinearLayout.LayoutParams latLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        latLp.leftMargin = dp(6);
        outHeader.addView(tvTestLatencyBadge, latLp);
        outputCard.addView(outHeader, outHdrLp);

        tvTestOutput = new TextView(this);
        tvTestOutput.setTextColor(palette.textPrimary);
        tvTestOutput.setTextSize(17f);
        tvTestOutput.setTypeface(Typeface.DEFAULT_BOLD);
        tvTestOutput.setTextIsSelectable(true);
        tvTestOutput.setBackground(rounded(palette.surfaceVariant, 12, palette.border, 1));
        tvTestOutput.setPadding(dp(14), dp(14), dp(14), dp(14));
        tvTestOutput.setMinHeight(dp(56));
        outputCard.addView(tvTestOutput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tvTestExplain = new TextView(this);
        tvTestExplain.setTextColor(palette.textSecondary);
        tvTestExplain.setTextSize(12.5f);
        LinearLayout.LayoutParams expLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        expLp.topMargin = dp(10);
        outputCard.addView(tvTestExplain, expLp);

        content.addView(outputCard);
        return scroll;
    }

    private TextView createPresetChip(final String text) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextColor(palette.textPrimary);
        chip.setTextSize(12.5f);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(rounded(palette.surfaceVariant, 10, palette.border, 1));
        chip.setPadding(dp(10), dp(8), dp(10), dp(8));
        chip.setOnClickListener(v -> {
            etTestInput.setText(text);
            etTestInput.setSelection(text.length());
        });
        return chip;
    }

    private void runLiveTest() {
        if (etTestInput == null || tvTestOutput == null) {
            return;
        }
        String input = etTestInput.getText() != null ? etTestInput.getText().toString() : "";
        if (input.isEmpty()) {
            tvTestOutput.setText("（等待输入英文文本）");
            tvTestOutput.setTextColor(palette.textMuted);
            applyTierBadge(TranslationResult.SOURCE_NONE);
            tvTestLatencyBadge.setText("0.0 μs");
            tvTestExplain.setText("提示：点选上方快捷样例，可验证移动端词库、动态规则、分段翻译与代码防误译护盾。");
            return;
        }

        TranslationResult result = engine.translateDetailed(input);
        tvTestOutput.setText(result.text != null ? result.text : input);
        tvTestOutput.setTextColor(result.translated ? palette.textPrimary : palette.textSecondary);
        applyTierBadge(result.source);

        double micros = result.elapsedNanos / 1000.0;
        tvTestLatencyBadge.setText(String.format(Locale.US, "%.1f μs", micros));
        tvTestExplain.setText(describeSourceTier(result));
    }

    private void applyTierBadge(String source) {
        String s = source != null ? source : TranslationResult.SOURCE_NONE;
        tvTestTierBadge.setText(s);
        int bg;
        int fg;
        switch (s) {
            case TranslationResult.SOURCE_CUSTOM:
            case TranslationResult.SOURCE_MOBILE:
            case TranslationResult.SOURCE_EXACT:
                bg = palette.successContainer;
                fg = palette.success;
                break;
            case TranslationResult.SOURCE_DYNAMIC:
            case TranslationResult.SOURCE_SEGMENT:
            case TranslationResult.SOURCE_CORE_WORDS:
            case TranslationResult.SOURCE_CACHE:
                bg = palette.primaryContainer;
                fg = palette.onPrimaryContainer;
                break;
            case TranslationResult.SOURCE_SHIELDED:
                bg = palette.warningContainer;
                fg = palette.warning;
                break;
            default:
                bg = palette.surfaceVariant;
                fg = palette.textSecondary;
                break;
        }
        tvTestTierBadge.setBackground(rounded(bg, 999, Color.TRANSPARENT, 0));
        tvTestTierBadge.setTextColor(fg);
    }

    private String describeSourceTier(TranslationResult result) {
        String src = result.source != null ? result.source : TranslationResult.SOURCE_NONE;
        switch (src) {
            case TranslationResult.SOURCE_CUSTOM:
                return result.translated ? "命中层级：用户自定义词库（最高优先级）" : "命中层级：用户自定义“保留原文”规则";
            case TranslationResult.SOURCE_MOBILE:
                return "命中层级：安卓移动端专属词库（mobile-zh-CN）";
            case TranslationResult.SOURCE_EXACT:
                return "命中层级：Windows 社区精准词库（windows-base-zh-CN）";
            case TranslationResult.SOURCE_DYNAMIC:
                return "命中层级：动态正则模板规则（dynamic-rules）";
            case TranslationResult.SOURCE_SEGMENT:
                return "命中层级：复合短语分段翻译（全量英文模式）";
            case TranslationResult.SOURCE_CORE_WORDS:
                return "命中层级：核心词汇组合翻译（core-words）";
            case TranslationResult.SOURCE_CACHE:
                return "命中层级：LRU 热缓存命中（点击「清缓存重测」可测冷启动耗时）";
            case TranslationResult.SOURCE_SHIELDED:
                return "命中层级：防误译护盾已拦截保护（疑似代码、路径、标识符或非界面内容）";
            default:
                return result.translated ? "已翻译" : "未命中词库（保持原文输出）";
        }
    }

    // =========================================================================
    // Tab 4: Diagnostic Capture Inspector (抓词)
    // =========================================================================

    private View buildCaptureTab() {
        ScrollView scroll = createTabScrollView();
        LinearLayout content = createTabLinearLayout();
        scroll.addView(content);

        // Toggle & actions card
        LinearLayout controlCard = createCard();
        addCardHeader(controlCard, "未汉化词条诊断抓词", "记录运行过程中未命中的短英文界面词条，一键补充至自定义词库");

        swCaptureUntranslated = addSwitchRow(controlCard, "开启未汉化词条抓词",
                "仅本地记录短界面标签，便于补充翻译；日常使用建议按需开启",
                val -> updateConfigAndNotify(currentConfig.toBuilder().captureUntranslated(val).build()));
        addDivider(controlCard);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnRefresh = createActionButton("刷新列表", true);
        btnRefresh.setOnClickListener(v -> {
            refreshCaptureList();
            showToast("已刷新抓词列表");
        });
        TextView btnImportLog = createActionButton("从剪贴板导入日志", false);
        btnImportLog.setOnClickListener(v -> importCaptureFromClipboard());
        addEqualButtons(row1, btnRefresh, btnImportLog);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.topMargin = dp(4);
        r1Lp.bottomMargin = dp(8);
        controlCard.addView(row1, r1Lp);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnCopyTpl = createActionButton("复制词库模板", false);
        btnCopyTpl.setOnClickListener(v -> copyCaptureTemplate());
        TextView btnClearAll = createDangerButton("清空");
        btnClearAll.setOnClickListener(v -> confirmClearCaptures());
        addEqualButtons(row2, btnCopyTpl, btnClearAll);
        controlCard.addView(row2);

        tvCaptureSummary = new TextView(this);
        tvCaptureSummary.setTextColor(palette.textMuted);
        tvCaptureSummary.setTextSize(12f);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sumLp.topMargin = dp(10);
        controlCard.addView(tvCaptureSummary, sumLp);

        content.addView(controlCard);

        // Captured items container
        captureListContainer = new LinearLayout(this);
        captureListContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(captureListContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return scroll;
    }

    private void refreshCaptureList() {
        CaptureStore store = EngineHolder.getCaptureStore(this);
        List<CaptureStore.Entry> entries = store.getEntries();
        int total = entries.size();

        // Update tab title with live count badge if > 0
        if (tabButtons[TAB_CAPTURE] != null) {
            tabButtons[TAB_CAPTURE].setText(total > 0 ? ("抓词(" + total + ")") : "抓词");
        }
        if (tvCaptureSummary == null || captureListContainer == null) {
            return;
        }

        if (total == 0) {
            tvCaptureSummary.setText("暂无已捕获词条");
        } else if (total > MAX_RENDERED_CAPTURES) {
            tvCaptureSummary.setText("共捕获 " + total + " 条未汉化词条（当前显示最近 " + MAX_RENDERED_CAPTURES + " 条记录）");
        } else {
            tvCaptureSummary.setText("共捕获 " + total + " 条未汉化词条（按最近出现时间与命中次数排序）");
        }

        captureListContainer.removeAllViews();
        if (entries.isEmpty()) {
            LinearLayout emptyCard = createCard();
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText("尚未捕获到未汉化词条。\n\n使用方式：\n1. 打开上方「开启未汉化词条抓词」开关；\n2. 正常打开并浏览 Google Antigravity 客户端；\n3. 返回此页面点击「刷新列表」，或直接从剪贴板导入抓词日志。");
            tvEmpty.setTextColor(palette.textSecondary);
            tvEmpty.setTextSize(13f);
            tvEmpty.setLineSpacing(dp(4), 1f);
            emptyCard.addView(tvEmpty);
            captureListContainer.addView(emptyCard);
            return;
        }

        Map<String, String> customMap = DictionaryData.parseCustomRules(PrefsHelper.loadCustomRulesText(prefs));
        int renderCount = Math.min(entries.size(), MAX_RENDERED_CAPTURES);
        for (int i = 0; i < renderCount; i++) {
            CaptureStore.Entry entry = entries.get(i);
            captureListContainer.addView(buildCaptureEntryCard(entry, customMap));
        }
    }

    private View buildCaptureEntryCard(final CaptureStore.Entry entry, Map<String, String> customMap) {
        LinearLayout card = createCard();
        card.setPadding(dp(14), dp(12), dp(14), dp(12));

        // Top tags row
        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);

        String layer = !TextUtils.isEmpty(entry.layer) ? entry.layer : "HOOK";
        TextView layerBadge = createLayerBadge(layer);
        metaRow.addView(layerBadge);

        TextView countBadge = createPillBadge("×" + entry.count, palette.surfaceVariant, palette.textSecondary);
        LinearLayout.LayoutParams cntLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cntLp.leftMargin = dp(6);
        metaRow.addView(countBadge, cntLp);

        boolean hasCustom = customMap.containsKey(entry.text);
        if (hasCustom) {
            String mapped = customMap.get(entry.text);
            String label = (mapped == null || mapped.isEmpty()) ? "已保留原文" : "已添加译文";
            TextView doneBadge = createPillBadge(label, palette.successContainer, palette.success);
            LinearLayout.LayoutParams doneLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            doneLp.leftMargin = dp(6);
            metaRow.addView(doneBadge, doneLp);
        }

        View flexSpacer = new View(this);
        metaRow.addView(flexSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView btnAdd = createSmallPillButton(hasCustom ? "修改译文" : "添加译文");
        btnAdd.setOnClickListener(v -> showAddTranslationDialog(entry.text, customMap.get(entry.text)));
        metaRow.addView(btnAdd);

        card.addView(metaRow);

        // Original English text
        TextView tvOriginal = new TextView(this);
        tvOriginal.setText(entry.text);
        tvOriginal.setTextColor(palette.textPrimary);
        tvOriginal.setTextSize(14.5f);
        tvOriginal.setTypeface(Typeface.DEFAULT_BOLD);
        tvOriginal.setTextIsSelectable(true);
        LinearLayout.LayoutParams txtLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        txtLp.topMargin = dp(8);
        card.addView(tvOriginal, txtLp);

        if (hasCustom) {
            String mapped = customMap.get(entry.text);
            TextView tvMapped = new TextView(this);
            tvMapped.setText(TextUtils.isEmpty(mapped) ? "→ 强制保留英文原文" : ("→ " + mapped));
            tvMapped.setTextColor(palette.success);
            tvMapped.setTextSize(12.5f);
            LinearLayout.LayoutParams mapLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mapLp.topMargin = dp(4);
            card.addView(tvMapped, mapLp);
        }

        return card;
    }

    private TextView createLayerBadge(String layer) {
        String upper = layer.toUpperCase(Locale.US);
        int bg;
        int fg;
        if (upper.startsWith("RES")) {
            bg = palette.successContainer;
            fg = palette.success;
        } else if (upper.startsWith("A11Y") || upper.startsWith("OVERLAY")) {
            bg = palette.warningContainer;
            fg = palette.warning;
        } else {
            bg = palette.primaryContainer;
            fg = palette.onPrimaryContainer;
        }
        return createPillBadge(upper, bg, fg);
    }

    private void showAddTranslationDialog(final String originalText, String existingTranslation) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));

        TextView tvSource = new TextView(this);
        tvSource.setText("英文原文：" + originalText);
        tvSource.setTextColor(palette.textPrimary);
        tvSource.setTextSize(14f);
        tvSource.setTypeface(Typeface.DEFAULT_BOLD);
        tvSource.setTextIsSelectable(true);
        box.addView(tvSource);

        final EditText input = new EditText(this);
        input.setHint("输入对应的中文译文...");
        input.setTextColor(palette.textPrimary);
        input.setHintTextColor(palette.textMuted);
        input.setSingleLine(true);
        if (!TextUtils.isEmpty(existingTranslation)) {
            input.setText(existingTranslation);
            input.setSelection(existingTranslation.length());
        }
        LinearLayout.LayoutParams inLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp.topMargin = dp(12);
        box.addView(input, inLp);

        new AlertDialog.Builder(this)
                .setTitle("添加自定义译文")
                .setView(box)
                .setPositiveButton("保存并生效", (dialog, which) -> {
                    String zh = input.getText() != null ? input.getText().toString().trim() : "";
                    if (zh.isEmpty()) {
                        showToast("请输入中文译文，或点击「保留原文」");
                        return;
                    }
                    appendOrUpdateCustomRule(originalText, zh);
                })
                .setNeutralButton("保留原文", (dialog, which) -> appendOrUpdateCustomRule(originalText, null))
                .setNegativeButton("取消", null)
                .show();
    }

    private void appendOrUpdateCustomRule(String english, String chineseOrNull) {
        String existing = PrefsHelper.loadCustomRulesText(prefs);
        if (existing == null) {
            existing = "";
        }
        String cleanEn = english.replace('\r', ' ').replace('\n', ' ').trim();
        String newLine = (chineseOrNull == null || chineseOrNull.trim().isEmpty())
                ? cleanEn
                : (cleanEn + " = " + chineseOrNull.replace('\r', ' ').replace('\n', ' ').trim());

        StringBuilder updated = new StringBuilder();
        String[] lines = existing.split("\r?\n", -1);
        boolean replaced = false;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                int eq = trimmed.indexOf('=');
                String key = (eq >= 0 ? trimmed.substring(0, eq) : trimmed).trim();
                if (key.equals(cleanEn)) {
                    if (!replaced) {
                        if (updated.length() > 0) {
                            updated.append('\n');
                        }
                        updated.append(newLine);
                        replaced = true;
                    }
                    continue;
                }
            }
            if (!(i == lines.length - 1 && line.isEmpty() && updated.length() == 0)) {
                if (updated.length() > 0) {
                    updated.append('\n');
                }
                updated.append(line);
            }
        }
        if (!replaced) {
            if (updated.length() > 0 && updated.charAt(updated.length() - 1) != '\n') {
                updated.append('\n');
            }
            updated.append(newLine);
        }

        String finalRules = updated.toString().trim() + "\n";
        PrefsHelper.saveCustomRulesText(prefs, finalRules);
        EngineHolder.reloadConfig(this);
        broadcastConfigChanged();

        if (etCustomRules != null) {
            etCustomRules.setText(finalRules);
        }
        refreshDashboardStatus();
        refreshCaptureList();
        runLiveTest();
        showToast("已写入自定义词库并实时生效");
    }

    // =========================================================================
    // Config Binding, Status Refresh & Actions
    // =========================================================================

    private void bindConfigToUi() {
        if (currentConfig == null) {
            currentConfig = TranslationConfig.defaults();
        }
        isBindingUi = true;
        try {
            setSwitchChecked(swEnabled, currentConfig.enabled);
            setSwitchChecked(swTranslateAll, currentConfig.translateAllEnglish);
            setSwitchChecked(swKeepOptionsEn, currentConfig.keepOptionNamesEnglish);
            setSwitchChecked(swContentShield, currentConfig.contentShieldEnabled);
            setSwitchChecked(swHookResources, currentConfig.hookResources);
            setSwitchChecked(swHookViews, currentConfig.hookViews);
            setSwitchChecked(swHookCompose, currentConfig.hookComposeLayout);
            setSwitchChecked(swHookNotifications, currentConfig.hookNotifications);
            setSwitchChecked(swHookWebView, currentConfig.hookWebView);
            setSwitchChecked(swOverlayEnabled, currentConfig.overlayEnabled);
            setSwitchChecked(swCaptureUntranslated, currentConfig.captureUntranslated);

            updateOverlayStyleButtons(currentConfig.overlayStyle);

            int clampedOpacity = Math.max(OPACITY_MIN, Math.min(OPACITY_MAX, currentConfig.overlayOpacity));
            if (seekOverlayOpacity != null) {
                seekOverlayOpacity.setProgress(clampedOpacity - OPACITY_MIN);
            }
            if (tvOpacityValue != null) {
                tvOpacityValue.setText(clampedOpacity + "%");
            }
        } finally {
            isBindingUi = false;
        }
    }

    private void updateOverlayStyleButtons(int style) {
        if (btnStyleCover == null || btnStylePill == null) {
            return;
        }
        boolean isCover = (style == TranslationConfig.OVERLAY_STYLE_COVER);
        applySegmentedStyle(btnStyleCover, isCover);
        applySegmentedStyle(btnStylePill, !isCover);
    }

    private void applySegmentedStyle(TextView view, boolean active) {
        if (active) {
            view.setBackground(rounded(palette.surface, 9, palette.border, 1));
            view.setTextColor(palette.primary);
            view.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            view.setBackground(null);
            view.setTextColor(palette.textSecondary);
            view.setTypeface(Typeface.DEFAULT);
        }
    }

    private void updateConfigAndNotify(TranslationConfig newConfig) {
        currentConfig = newConfig;
        PrefsHelper.saveConfig(prefs, newConfig);
        EngineHolder.reloadConfig(this);
        broadcastConfigChanged();
        bindConfigToUi();
        refreshDashboardStatus();
        runLiveTest();
    }

    private void broadcastConfigChanged() {
        Intent intent = new Intent(ModuleConstants.ACTION_CONFIG_CHANGED);
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
    }

    private void refreshDashboardStatus() {
        // 1. LSPosed status
        boolean lsActive = ModuleStatus.isLSPosedActive();
        int apiVer = ModuleStatus.getXposedApiVersion();
        if (lsposedBadge != null) {
            if (lsActive) {
                setBadgeStyle(lsposedBadge, "已激活" + (apiVer > 0 ? " (API " + apiVer + ")" : ""),
                        palette.successContainer, palette.success);
                lsposedDetail.setText("模块已由 LSPosed 成功加载，支持五层无损深度中文汉化。");
            } else {
                setBadgeStyle(lsposedBadge, "未激活", palette.warningContainer, palette.warning);
                lsposedDetail.setText("若使用 Root 模式，请在 LSPosed 中启用本模块并勾选 Antigravity 后重启目标应用。");
            }
        }

        // 2. Accessibility Service status
        boolean a11yEnabled = isAccessibilityServiceEnabled();
        if (a11yBadge != null) {
            if (a11yEnabled) {
                setBadgeStyle(a11yBadge, "运行中", palette.successContainer, palette.success);
                a11yDetail.setText(currentConfig.overlayEnabled
                        ? "无障碍服务与浮层开关均已就绪，打开 Antigravity 即可实时中文浮层翻译。"
                        : "无障碍服务已授权，开启下方「启用无障碍中文浮层」开关即可生效。");
            } else {
                setBadgeStyle(a11yBadge, "未开启", palette.surfaceVariant, palette.textSecondary);
                a11yDetail.setText("免 Root 用户请点击右侧按钮前往系统无障碍设置，开启「Antigravity 汉化浮层服务」。");
            }
        }

        // 3. Target App detection
        if (targetBadge != null) {
            PackageInfo targetInfo = findTargetPackageInfo();
            if (targetInfo != null) {
                String ver = !TextUtils.isEmpty(targetInfo.versionName)
                        ? ("v" + targetInfo.versionName)
                        : ("#" + targetInfo.getLongVersionCode());
                setBadgeStyle(targetBadge, "已安装 " + ver, palette.successContainer, palette.success);
                targetDetail.setText("包名：" + ModuleConstants.TARGET_PACKAGE);
                launchTargetBtn.setEnabled(true);
                launchTargetBtn.setAlpha(1f);
            } else {
                setBadgeStyle(targetBadge, "未安装", palette.dangerContainer, palette.danger);
                targetDetail.setText("未检测到 " + ModuleConstants.TARGET_PACKAGE + "，安装后即可自动匹配汉化。");
                launchTargetBtn.setEnabled(false);
                launchTargetBtn.setAlpha(0.5f);
            }
        }

        // 4. Dictionary counts & corpus meta
        DictionaryData data = engine.getDictionaryData();
        int customCount = DictionaryData.parseCustomRules(PrefsHelper.loadCustomRulesText(prefs)).size();
        if (statWindowsVal != null) {
            statWindowsVal.setText(String.valueOf(data.getWindowsCount()));
            statMobileVal.setText(String.valueOf(data.getMobileCount()));
            statDynamicVal.setText(String.valueOf(data.getDynamicRuleCount()));
            statCoreVal.setText(String.valueOf(data.getCoreWordCount()));
            statCustomVal.setText(String.valueOf(customCount));
            corpusMetaText.setText(EngineHolder.getCorpusMetaSummary(this));
        }
    }

    private boolean isAccessibilityServiceEnabled() {
        try {
            AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
            if (am != null) {
                List<AccessibilityServiceInfo> services = am.getEnabledAccessibilityServiceList(
                        AccessibilityServiceInfo.FEEDBACK_ALL_MASK);
                if (services != null) {
                    for (AccessibilityServiceInfo info : services) {
                        if (info != null && info.getId() != null
                                && info.getId().contains(getPackageName())
                                && info.getId().contains("AntigravityAccessibilityService")) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            int enabled = Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0);
            if (enabled != 1) {
                return false;
            }
            String settingValue = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(settingValue)) {
                return false;
            }
            String pkg = getPackageName();
            String shortName = pkg + "/.overlay.AntigravityAccessibilityService";
            String fullName = pkg + "/com.antigravity.zh.overlay.AntigravityAccessibilityService";
            for (String item : settingValue.split(":")) {
                if (shortName.equalsIgnoreCase(item) || fullName.equalsIgnoreCase(item)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private PackageInfo findTargetPackageInfo() {
        try {
            return getPackageManager().getPackageInfo(ModuleConstants.TARGET_PACKAGE, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private void openAccessibilitySettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Throwable t) {
            showToast("无法打开系统无障碍设置，请手动在系统设置中开启");
        }
    }

    private void launchTargetApp() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(ModuleConstants.TARGET_PACKAGE);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            } else {
                showToast("未检测到可启动的 Google Antigravity 应用");
            }
        } catch (Throwable t) {
            showToast("启动 Google Antigravity 失败");
        }
    }

    // =========================================================================
    // Custom Dictionary & Clipboard Operations
    // =========================================================================

    private void loadCustomRulesIntoEditor() {
        if (etCustomRules == null) {
            return;
        }
        String saved = PrefsHelper.loadCustomRulesText(prefs);
        if (saved == null) {
            saved = "";
        }
        etCustomRules.setText(saved);
        updateCustomRuleCountBadge(saved);
    }

    private void updateCustomRuleCountBadge(String text) {
        if (tvCustomRuleCount == null) {
            return;
        }
        int count = DictionaryData.parseCustomRules(text).size();
        tvCustomRuleCount.setText(count + " 条有效规则");
    }

    private void saveCustomRulesFromEditor() {
        String text = etCustomRules.getText() != null ? etCustomRules.getText().toString() : "";
        PrefsHelper.saveCustomRulesText(prefs, text);
        EngineHolder.reloadConfig(this);
        broadcastConfigChanged();
        int count = DictionaryData.parseCustomRules(text).size();
        refreshDashboardStatus();
        refreshCaptureList();
        runLiveTest();
        showToast("已保存 " + count + " 条自定义规则并实时生效");
    }

    private void insertSampleRules() {
        String current = etCustomRules.getText() != null ? etCustomRules.getText().toString() : "";
        if (current.trim().isEmpty()) {
            etCustomRules.setText(SAMPLE_CUSTOM_RULES);
        } else {
            String merged = current.endsWith("\n") ? (current + "\n" + SAMPLE_CUSTOM_RULES)
                    : (current + "\n\n" + SAMPLE_CUSTOM_RULES);
            etCustomRules.setText(merged);
        }
        etCustomRules.setSelection(etCustomRules.getText().length());
        showToast("已插入示例规则，点击「保存并生效」即可应用");
    }

    private void importCustomRulesFromClipboard() {
        String clip = readClipboardText();
        if (TextUtils.isEmpty(clip)) {
            showToast("剪贴板为空，无可导入文本");
            return;
        }
        String current = etCustomRules.getText() != null ? etCustomRules.getText().toString() : "";
        String merged = current.trim().isEmpty()
                ? clip.trim() + "\n"
                : current.trim() + "\n\n" + clip.trim() + "\n";
        etCustomRules.setText(merged);
        etCustomRules.setSelection(etCustomRules.getText().length());
        int count = DictionaryData.parseCustomRules(clip).size();
        showToast("已从剪贴板导入内容（识别 " + count + " 条规则），请点击「保存并生效」");
    }

    private void copyCustomRulesToClipboard() {
        String text = etCustomRules.getText() != null ? etCustomRules.getText().toString() : "";
        if (text.trim().isEmpty()) {
            showToast("当前自定义词库为空");
            return;
        }
        writeClipboardText("Antigravity Custom Dictionary", text);
        showToast("已复制自定义词库到剪贴板");
    }

    private void importCaptureFromClipboard() {
        String clip = readClipboardText();
        if (TextUtils.isEmpty(clip)) {
            showToast("剪贴板为空，请先复制抓词日志或英文词条列表");
            return;
        }
        int added = EngineHolder.getCaptureStore(this).importFromText(clip);
        refreshCaptureList();
        showToast(added > 0 ? ("成功导入 " + added + " 条抓词记录") : "未在剪贴板中识别到有效英文词条");
    }

    private void copyCaptureTemplate() {
        CaptureStore store = EngineHolder.getCaptureStore(this);
        if (store.size() == 0) {
            showToast("当前抓词列表为空");
            return;
        }
        String tpl = store.exportAsCustomRulesTemplate();
        writeClipboardText("Antigravity Untranslated Template", tpl);
        showToast("已复制 " + store.size() + " 条词库模板到剪贴板");
    }

    private void confirmClearCaptures() {
        CaptureStore store = EngineHolder.getCaptureStore(this);
        if (store.size() == 0) {
            showToast("抓词列表已经是空的");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("清空抓词记录")
                .setMessage("确定要清空当前已捕获的 " + store.size() + " 条未汉化词条吗？（不会影响已保存的自定义词库）")
                .setPositiveButton("确定清空", (dialog, which) -> {
                    store.clear();
                    refreshCaptureList();
                    showToast("已清空抓词列表");
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private String readClipboardText() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                return null;
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return null;
            }
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            return text != null ? text.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private void writeClipboardText(String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
            }
        } catch (Throwable ignored) {
        }
    }

    // =========================================================================
    // Pure Android UI Component Builders
    // =========================================================================

    private ScrollView createTabScrollView() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        return sv;
    }

    private LinearLayout createTabLinearLayout() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        ll.setPadding(dp(16), dp(4), dp(16), dp(24));
        return ll;
    }

    private LinearLayout createCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(palette.surface, 16, palette.border, 1));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        if (!isDark) {
            card.setElevation(dp(1));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private void addCardHeader(LinearLayout card, String title, String subtitle) {
        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(15.5f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(tvTitle);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView tvSub = new TextView(this);
            tvSub.setText(subtitle);
            tvSub.setTextColor(palette.textMuted);
            tvSub.setTextSize(12f);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(2);
            subLp.bottomMargin = dp(12);
            card.addView(tvSub, subLp);
        }
    }

    private static final class StatusRowRefs {
        final TextView badge;
        final TextView detail;
        final TextView actionBtn;

        StatusRowRefs(TextView badge, TextView detail, TextView actionBtn) {
            this.badge = badge;
            this.detail = detail;
            this.actionBtn = actionBtn;
        }
    }

    private StatusRowRefs createStatusItemBlock(LinearLayout parent, String title, boolean withActionButton) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(4), 0, dp(4));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        topRow.addView(tvTitle);

        TextView badge = createPillBadge("检测中", palette.surfaceVariant, palette.textSecondary);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.leftMargin = dp(8);
        topRow.addView(badge, bLp);

        View spacer = new View(this);
        topRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView actionBtn = null;
        if (withActionButton) {
            actionBtn = createSmallPillButton("操作");
            topRow.addView(actionBtn);
        }

        block.addView(topRow);

        TextView detail = new TextView(this);
        detail.setTextColor(palette.textSecondary);
        detail.setTextSize(12f);
        detail.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = dp(4);
        block.addView(detail, dLp);

        parent.addView(block);
        return new StatusRowRefs(badge, detail, actionBtn);
    }

    private TextView addStatMetric(LinearLayout row, String label) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        TextView val = new TextView(this);
        val.setText("0");
        val.setTextColor(palette.primary);
        val.setTextSize(17f);
        val.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(val);

        TextView lbl = new TextView(this);
        lbl.setText(label);
        lbl.setTextColor(palette.textMuted);
        lbl.setTextSize(11.5f);
        col.addView(lbl);

        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return val;
    }

    private interface BoolCallback {
        void onChanged(boolean value);
    }

    private Switch addSwitchRow(LinearLayout card, String title, String subtitle, final BoolCallback callback) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, dp(6));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(palette.textPrimary);
        tvTitle.setTextSize(14.5f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tvTitle);

        if (!TextUtils.isEmpty(subtitle)) {
            TextView tvSub = new TextView(this);
            tvSub.setText(subtitle);
            tvSub.setTextColor(palette.textSecondary);
            tvSub.setTextSize(12f);
            tvSub.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(2);
            textCol.addView(tvSub, subLp);
        }

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.rightMargin = dp(12);
        row.addView(textCol, textLp);

        final Switch sw = new Switch(this);
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!isBindingUi) {
                callback.onChanged(isChecked);
            }
        });
        row.addView(sw);

        row.setOnClickListener(v -> sw.toggle());
        card.addView(row);
        return sw;
    }

    private void addDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(palette.divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        parent.addView(divider, lp);
    }

    private TextView createPillBadge(String text, int bgColor, int textColor) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        setBadgeStyle(tv, text, bgColor, textColor);
        return tv;
    }

    private void setBadgeStyle(TextView tv, String text, int bgColor, int textColor) {
        tv.setText(text);
        tv.setTextColor(textColor);
        tv.setBackground(rounded(bgColor, 999, Color.TRANSPARENT, 0));
    }

    private TextView createSmallPillButton(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(palette.onPrimaryContainer);
        tv.setTextSize(12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setBackground(rounded(palette.primaryContainer, 10, Color.TRANSPARENT, 0));
        tv.setPadding(dp(11), dp(6), dp(11), dp(6));
        return tv;
    }

    private TextView createActionButton(String text, boolean primary) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(13.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setPadding(dp(12), dp(11), dp(12), dp(11));
        if (primary) {
            btn.setTextColor(Color.WHITE);
            btn.setBackground(rounded(palette.primary, 12, Color.TRANSPARENT, 0));
        } else {
            btn.setTextColor(palette.onPrimaryContainer);
            btn.setBackground(rounded(palette.primaryContainer, 12, palette.border, 1));
        }
        return btn;
    }

    private TextView createDangerButton(String text) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(13.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(palette.danger);
        btn.setBackground(rounded(palette.dangerContainer, 12, Color.TRANSPARENT, 0));
        btn.setPadding(dp(12), dp(11), dp(12), dp(11));
        return btn;
    }

    private void addEqualButtons(LinearLayout row, View left, View right) {
        LinearLayout.LayoutParams lpLeft = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpLeft.rightMargin = dp(8);
        LinearLayout.LayoutParams lpRight = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(left, lpLeft);
        row.addView(right, lpRight);
    }

    private void setSwitchChecked(Switch sw, boolean checked) {
        if (sw != null && sw.isChecked() != checked) {
            sw.setChecked(checked);
        }
    }

    private GradientDrawable rounded(int fillColor, int radiusDp, int strokeColor, int strokeWidthDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(dp(radiusDp));
        if (strokeWidthDp > 0 && strokeColor != Color.TRANSPARENT) {
            d.setStroke(dp(strokeWidthDp), strokeColor);
        }
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private static final class Palette {
        final int bg;
        final int surface;
        final int surfaceVariant;
        final int border;
        final int divider;
        final int primary;
        final int primaryContainer;
        final int onPrimaryContainer;
        final int success;
        final int successContainer;
        final int warning;
        final int warningContainer;
        final int danger;
        final int dangerContainer;
        final int textPrimary;
        final int textSecondary;
        final int textMuted;

        private Palette(
                int bg, int surface, int surfaceVariant, int border, int divider,
                int primary, int primaryContainer, int onPrimaryContainer,
                int success, int successContainer, int warning, int warningContainer,
                int danger, int dangerContainer,
                int textPrimary, int textSecondary, int textMuted) {
            this.bg = bg;
            this.surface = surface;
            this.surfaceVariant = surfaceVariant;
            this.border = border;
            this.divider = divider;
            this.primary = primary;
            this.primaryContainer = primaryContainer;
            this.onPrimaryContainer = onPrimaryContainer;
            this.success = success;
            this.successContainer = successContainer;
            this.warning = warning;
            this.warningContainer = warningContainer;
            this.danger = danger;
            this.dangerContainer = dangerContainer;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.textMuted = textMuted;
        }

        static Palette light() {
            return new Palette(
                    Color.parseColor("#F3F6FB"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#EDF1FA"),
                    Color.parseColor("#DCE3F0"),
                    Color.parseColor("#E6ECF5"),
                    Color.parseColor("#3B5BDB"),
                    Color.parseColor("#E7EEFF"),
                    Color.parseColor("#243E9B"),
                    Color.parseColor("#15803D"),
                    Color.parseColor("#DCFCE7"),
                    Color.parseColor("#B45309"),
                    Color.parseColor("#FEF3C7"),
                    Color.parseColor("#B91C1C"),
                    Color.parseColor("#FEE2E2"),
                    Color.parseColor("#0F172A"),
                    Color.parseColor("#475569"),
                    Color.parseColor("#64748B")
            );
        }

        static Palette dark() {
            return new Palette(
                    Color.parseColor("#0D1117"),
                    Color.parseColor("#161C28"),
                    Color.parseColor("#1E2638"),
                    Color.parseColor("#28334A"),
                    Color.parseColor("#232E42"),
                    Color.parseColor("#6B8AFF"),
                    Color.parseColor("#1D2C56"),
                    Color.parseColor("#C6D6FF"),
                    Color.parseColor("#4ADE80"),
                    Color.parseColor("#123322"),
                    Color.parseColor("#FBBF24"),
                    Color.parseColor("#382810"),
                    Color.parseColor("#F87171"),
                    Color.parseColor("#3D1A1E"),
                    Color.parseColor("#F1F5F9"),
                    Color.parseColor("#94A3B8"),
                    Color.parseColor("#64748B")
            );
        }
    }
}
