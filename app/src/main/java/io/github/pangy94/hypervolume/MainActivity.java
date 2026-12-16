package io.github.pangy94.hypervolume;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.LeadingMarginSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;               
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * MIUIX-style two-page UI for the minimal 2.0.0 feature set: status, ducking percentage and
 * diagnostics. No scenes, no per-app list, no app filter, no volume guard.
 */
public class MainActivity extends Activity {

    private static final int PAGE_HOME = 0;
    private static final int PAGE_SETTINGS = 1;

    private final String[] pageTitles = {"主页", "关于"};
    private final int[] pageIcons = {R.drawable.ic_home, R.drawable.ic_info};

    private FrameLayout content;
    private LinearLayout nav;
    private final View[] pages = new View[2];
    private final LinearLayout[] navItems = new LinearLayout[2];

    private Config cfg;
    private boolean rendering;

    private LinearLayout heroCard;
    private Ui.StatusBadge badge;
    private TextView heroStatus;
    private TextView statLine;
    private TextView homeForeground;
    private TextView homeFactor;
    private TextView rangeValue;
    private Switch masterSwitch;

    private Switch duckSwitch;
    private Switch zeroVoiceSwitch;
    private SeekBar factorBar;
    private TextView factorValue;
    private TextView saveFactor;
    private TextView factorPendingHint;
    private Integer pendingFactor;
    private final TextView[] presetChips = new TextView[3];
    private int lastHapticStep = -1;
    private TextView duckStatus;
    private TextView aboutState;
    private ScrollView aboutScroll;
    private String pendingDiagnostics;
    private LinearLayout supportCard;
    private TextView updateSubtitleView;
    private TextView updateBadgeView;
    private UpdateChecker.Release latestRelease;
    private boolean checkingUpdate;
    private boolean manualUpdateCheck;
    private boolean updateStateRestored;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLog.install(this);
        Ui.syncTheme(this);
        try {
            setContentView(buildUi());
        } catch (Throwable t) {
            CrashLog.record(this, t);
            TextView error = Ui.text(this, "界面加载失败：" + t.getClass().getSimpleName(),
                    14, Ui.TEXT, false);
            error.setPadding(Ui.dp(this, 24), Ui.dp(this, 60), Ui.dp(this, 24), 0);
            setContentView(error);
        }
        Ui.applySystemBars(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        maybeAutoCheck();
    }

    // ------------------------------------------------------------------ shell

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        content = new FrameLayout(this);
        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        pages[0] = createHome();
        pages[1] = createAbout();
        for (View p : pages) {
            p.setVisibility(View.GONE);
            content.addView(p);
        }

        // Compact MIUIX floating capsule: 84dp per tab + 16dp padding, centred (HyperNavBar).
        nav = Ui.row(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
        nav.setBackground(Ui.roundRect(Ui.alpha(Ui.SURFACE, 0xF2), Ui.dp(this, 28),
                Ui.alpha(Ui.STROKE, 0xDD), Ui.dp(this, 1)));
        nav.setElevation(Ui.dp(this, 16));
        for (int i = 0; i < 2; i++) {
            navItems[i] = buildNavItem(i);
            nav.addView(navItems[i], new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(
                Ui.dp(this, 184), Ui.dp(this, 56),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        nlp.bottomMargin = Ui.dp(this, 10);
        root.addView(nav, nlp);

        final int base = Ui.dp(this, 10);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            if (pages[0] != null && pages[0].getPaddingTop() != top) {
                pages[0].setPadding(0, top, 0, 0);
            }
            // About hero is immersive: its gradient draws behind the status bar.
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) nav.getLayoutParams();
            int target = base + bottom;
            if (lp.bottomMargin != target) {
                lp.bottomMargin = target;
                nav.requestLayout();
            }
            return insets;
        });

        switchPage(PAGE_HOME);
        return root;
    }

    private LinearLayout buildNavItem(int index) {
        LinearLayout item = Ui.column(this);
        item.setGravity(Gravity.CENTER);
        item.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        android.widget.ImageView icon = Ui.icon(this, pageIcons[index], Ui.DIM, 20);
        item.addView(icon);
        TextView label = Ui.text(this, pageTitles[index], 10, Ui.DIM, true);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = Ui.dp(this, 2);
        item.addView(label, llp);
        item.setTag(new Object[]{icon, label});
        item.setOnClickListener(v -> switchPage(index));
        return item;
    }

    private ScrollView page() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout col = Ui.column(this);
        int p = Ui.dp(this, 22);
        col.setPadding(p, Ui.dp(this, 26), p, Ui.dp(this, 112));
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.setTag(col);
        return scroll;
    }

    private LinearLayout pageBody(ScrollView scroll) {
        return (LinearLayout) scroll.getTag();
    }

    // ------------------------------------------------------------------ pages

    private View createHome() {
        ScrollView scroll = page();
        LinearLayout col = pageBody(scroll);

        FrameLayout header = new FrameLayout(this);
        LinearLayout titles = Ui.column(this);
        titles.addView(Ui.pageTitle(this, "主页"));
        TextView brand = Ui.text(this, "HyperVolume", 19, Ui.TEXT, true);
        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brandLp.topMargin = Ui.dp(this, 2);
        titles.addView(brand, brandLp);
        header.addView(titles, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageView restart = new ImageView(this);
        restart.setImageResource(R.drawable.ic_restart_scope);
        restart.setColorFilter(Ui.alpha(Ui.TEXT, 0xB0));
        restart.setContentDescription("重启作用域");
        restart.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int touch = Ui.dp(this, 44);
        restart.setPadding(Ui.dp(this, 7), Ui.dp(this, 7),
                Ui.dp(this, 7), Ui.dp(this, 7));
        restart.setBackground(Ui.rippleMask(Ui.ACCENT,
                Ui.roundRect(Ui.SURFACE, touch / 2f, 0, 0)));
        restart.setOnClickListener(v -> showRestartSheet());
        header.addView(restart, new FrameLayout.LayoutParams(touch, touch,
                Gravity.TOP | Gravity.END));
        col.addView(header);
        Ui.gap(this, col, 20);

        heroCard = Ui.tintCard(this, Ui.GOOD);
        LinearLayout top = Ui.row(this);
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, "模块状态", 13, Ui.DIM, false));
        heroStatus = Ui.text(this, "检测中", 26, Ui.GOOD, true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(this, 2);
        texts.addView(heroStatus, hlp);
        TextView chip = Ui.text(this, "libxposed 102", 11, Ui.GOOD, true);
        chip.setPadding(Ui.dp(this, 9), Ui.dp(this, 3), Ui.dp(this, 9), Ui.dp(this, 3));
        chip.setBackground(Ui.roundRect(Ui.alpha(Ui.GOOD, 0x26), Ui.dp(this, 20), 0, 0));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(this, 8);
        texts.addView(chip, clp);
        top.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        badge = Ui.statusBadge(this, 86);
        top.addView(badge);
        heroCard.addView(top);

        statLine = Ui.text(this, "播放中 0 · 已压低 0", 16, Ui.TEXT, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 14);
        heroCard.addView(statLine, slp);
        Ui.addCard(col, heroCard);

        addDuckControls(col);
        return scroll;
    }

    private View createAbout() {
        FrameLayout pageRoot = new FrameLayout(this);
        pageRoot.setBackgroundColor(Ui.BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        aboutScroll = scroll;
        LinearLayout root = Ui.column(this);
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final int heroHeight = Ui.dp(this, 520);
        FrameLayout heroFrame = new FrameLayout(this);
        heroFrame.addView(new HeroGradientView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final LinearLayout heroContent = Ui.column(this);
        heroContent.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        heroContent.addView(logo, new LinearLayout.LayoutParams(
                Ui.dp(this, 118), Ui.dp(this, 118)));
        TextView name = Ui.text(this, "HyperVolume", 34, Ui.TEXT, true);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = Ui.dp(this, 16);
        heroContent.addView(name, nameLp);
        TextView ver = Ui.text(this, Bridge.VERSION_NAME + " · Release", 13, Ui.DIM, false);
        ver.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.topMargin = Ui.dp(this, 5);
        heroContent.addView(ver, verLp);
        heroFrame.addView(heroContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        root.addView(heroFrame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, heroHeight));

        LinearLayout col = Ui.column(this);
        int p = Ui.dp(this, 22);
        col.setPadding(p, Ui.dp(this, 20), p, Ui.dp(this, 112));
        col.addView(Ui.sectionLabel(this, "模块信息"));
        LinearLayout about = Ui.card(this);
        about.addView(Ui.infoRow(this, "模块 API", "libxposed 102"));
        about.addView(Ui.infoRow(this, "设备机型", deviceName()));
        about.addView(Ui.infoRow(this, "Android 版本", Build.VERSION.RELEASE));
        LinearLayout stateRow = Ui.infoRow(this, "模块状态", "未连接");
        aboutState = (TextView) stateRow.getChildAt(1);
        about.addView(stateRow);
        Ui.addCard(col, about);

        col.addView(Ui.sectionLabel(this, "支持"));
        supportCard = Ui.card(this);
        supportCard.addView(createUpdateRow());
        supportCard.addView(link("运行诊断", "播放列表、压低状态与错误", this::showDiagnostics));
        supportCard.addView(link("使用说明", "规则与安装步骤", this::showHelp));
        supportCard.addView(link("检查 LSPosed 作用域", "确认模块只在系统框架生效",
                this::showScopeHelp));
        Ui.addCard(col, supportCard);
        root.addView(col, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> {
            float t = Math.min(1f, sy / (float) heroHeight);
            heroContent.setTranslationY(sy * 0.28f);
            heroContent.setAlpha(Math.max(0f, 1f - t * 1.2f));
        });
        pageRoot.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return pageRoot;
    }

    private void addDuckControls(LinearLayout col) {
        LinearLayout card = Ui.card(this);
        LinearLayout toggle = Ui.row(this);
        LinearLayout toggleTexts = Ui.column(this);
        toggleTexts.addView(Ui.text(this, "后台播放压低", 16, Ui.TEXT, true));
        toggleTexts.addView(Ui.text(this, "其他应用发声时压低正在播放的后台应用",
                12, Ui.DIM, false));
        toggle.addView(toggleTexts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        duckSwitch = Ui.switchView(this, true, (b, checked) -> {
            if (rendering || cfg == null) {
                return;
            }
            cfg.duck.enabled = checked;
            ConfigStore.save(this, cfg);
            render();
        });
        toggle.addView(duckSwitch);
        card.addView(toggle);

        LinearLayout voice = Ui.row(this);
        voice.setPadding(0, Ui.dp(this, 12), 0, 0);
        LinearLayout voiceText = Ui.column(this);
        voiceText.addView(Ui.text(this, "微信语音/播报时后台静音", 15, Ui.TEXT, false));
        voiceText.addView(Ui.text(this, "微信通话、语音播报时其他媒体降到 0", 12, Ui.DIM, false));
        voice.addView(voiceText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        zeroVoiceSwitch = Ui.switchView(this, false, (b, checked) -> {
            if (rendering || cfg == null) {
                return;
            }
            cfg.duck.zeroVoice = checked;
            ConfigStore.save(this, cfg);
            render();
        });
        voice.addView(zeroVoiceSwitch);
        card.addView(voice);

        Ui.gap(this, card, 14);

        LinearLayout factorTop = Ui.row(this);
        factorTop.addView(Ui.text(this, "后台音量压低至", 15, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        factorValue = Ui.text(this, "30%", 16, Ui.ACCENT, true);
        factorValue.setPadding(Ui.dp(this, 12), Ui.dp(this, 5), Ui.dp(this, 12), Ui.dp(this, 5));
        factorValue.setBackground(Ui.roundRect(Ui.alpha(Ui.ACCENT, 0x14), Ui.dp(this, 10), 0, 0));
        factorValue.setOnClickListener(v -> showFactorInput());
        factorTop.addView(factorValue);
        card.addView(factorTop);
        factorBar = Ui.seekBar(this, 75, 25, Ui.ACCENT, new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                factorValue.setText((progress + 5) + "%");
                if (fromUser) {
                    pendingFactor = progress + 5;
                    updatePendingUi();
                    styleChips(pendingFactor);
                    tick(seekBar, progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                // Changes stay pending until the user taps 保存.
            }
        });
        card.addView(factorBar);

        factorPendingHint = Ui.text(this, "修改后需点「保存」才会生效", 11, Ui.WARN, false);
        factorPendingHint.setVisibility(View.GONE);
        LinearLayout.LayoutParams fphLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fphLp.topMargin = Ui.dp(this, 4);
        card.addView(factorPendingHint, fphLp);

        saveFactor = Ui.text(this, "保存修改", 14, Color.WHITE, true);
        saveFactor.setGravity(Gravity.CENTER);
        saveFactor.setBackground(Ui.ripple(Color.WHITE,
                Ui.roundRect(Ui.ACCENT, Ui.dp(this, 14), 0, 0)));
        LinearLayout.LayoutParams sfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        sfLp.topMargin = Ui.dp(this, 10);
        saveFactor.setVisibility(View.GONE);
        saveFactor.setOnClickListener(v -> savePendingFactor());
        card.addView(saveFactor, sfLp);

        LinearLayout presets = Ui.row(this);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(this, 10);
        int[] values = {20, 50, 80};
        for (int i = 0; i < values.length; i++) {
            final int percent = values[i];
            TextView chip = Ui.presetChip(this, percent + "%", false);
            chip.setTag(percent);
            chip.setOnClickListener(v -> setFactor(percent));
            presetChips[i] = chip;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = i == 0 ? 0 : Ui.dp(this, 8);
            presets.addView(chip, lp);
        }
        card.addView(presets, plp);

        LinearLayout range = Ui.row(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(this, 14);
        range.addView(Ui.text(this, "压低范围", 15, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        rangeValue = Ui.text(this, "全部应用", 14, Ui.DIM, false);
        range.addView(rangeValue);
        range.addView(Ui.icon(this, R.drawable.ic_chevron, Ui.FAINT, 16));
        range.setOnClickListener(v -> pickApps());
        card.addView(range, rlp);

        duckStatus = Ui.text(this, "", 12, Ui.DIM, false);
        LinearLayout.LayoutParams dslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dslp.topMargin = Ui.dp(this, 8);
        card.addView(duckStatus, dslp);
        Ui.addCard(col, card);
    }

    private View link(String title, String subtitle, Runnable click) {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 4), Ui.dp(this, 13), Ui.dp(this, 4), Ui.dp(this, 13));
        LinearLayout texts = Ui.column(this);
        texts.addView(Ui.text(this, title, 15, Ui.TEXT, true));
        texts.addView(Ui.text(this, subtitle, 12, Ui.DIM, false));
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.icon(this, R.drawable.ic_chevron, Ui.FAINT, 16));
        row.setOnClickListener(v -> click.run());
        return row;
    }

    private View createUpdateRow() {
        LinearLayout row = Ui.row(this);
        row.setPadding(Ui.dp(this, 4), Ui.dp(this, 13), Ui.dp(this, 4), Ui.dp(this, 13));
        LinearLayout texts = Ui.column(this);
        LinearLayout titleRow = Ui.row(this);
        titleRow.addView(Ui.text(this, "检测版本更新", 15, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        updateBadgeView = Ui.text(this, "有更新", 12, Ui.ACCENT, true);
        updateBadgeView.setPadding(Ui.dp(this, 8), Ui.dp(this, 3),
                Ui.dp(this, 8), Ui.dp(this, 3));
        updateBadgeView.setBackground(Ui.roundRect(
                Ui.alpha(Ui.ACCENT, 0x14), Ui.dp(this, 10), 0, 0));
        updateBadgeView.setVisibility(View.GONE);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.rightMargin = Ui.dp(this, 8);
        titleRow.addView(updateBadgeView, badgeLp);
        texts.addView(titleRow);
        updateSubtitleView = Ui.text(this, "当前版本 " + Bridge.VERSION_NAME + " · 点击检查",
                12, Ui.DIM, false);
        texts.addView(updateSubtitleView);
        row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.icon(this, R.drawable.ic_chevron, Ui.FAINT, 16));
        row.setOnClickListener(v -> onUpdateRowClick());
        return row;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    // ------------------------------------------------------------------ update

    /** Checks GitHub at most once every 6 hours, without blocking the UI. */
    private void maybeAutoCheck() {
        restoreUpdateState();
        if (checkingUpdate) {
            return;
        }
        long last = prefs().getLong("update_checked_at", 0L);
        if (last > 0 && System.currentTimeMillis() - last < 6L * 60L * 60L * 1000L) {
            return;
        }
        checkForUpdate();
    }

    private android.content.SharedPreferences prefs() {
        return getSharedPreferences(Bridge.PREFS, Context.MODE_PRIVATE);
    }

    /** Shows the last known result right away, then refreshes it in the background. */
    private void restoreUpdateState() {
        if (updateStateRestored) {
            return;
        }
        updateStateRestored = true;
        String name = prefs().getString("update_latest_name", null);
        if (name == null || name.isEmpty()) {
            return;
        }
        latestRelease = new UpdateChecker.Release(
                prefs().getInt("update_latest_code", 0), name, "",
                prefs().getString("update_latest_url", ""), "");
        applyUpdateState(latestRelease.isNewerThanCurrent());
    }

    /** Updates the permanent "检测版本更新" row: badge + subtitle when a newer release exists. */
    private void applyUpdateState(boolean newer) {
        if (updateSubtitleView == null || updateBadgeView == null) {
            return;
        }
        if (newer && latestRelease != null) {
            updateBadgeView.setVisibility(View.VISIBLE);
            updateSubtitleView.setText("发现新版本 " + latestRelease.versionName + " · 点击查看");
            return;
        }
        updateBadgeView.setVisibility(View.GONE);
        boolean checked = prefs().getLong("update_checked_at", 0L) > 0L;
        updateSubtitleView.setText("当前版本 " + Bridge.VERSION_NAME
                + (checked ? " · 已是最新" : " · 点击检查"));
    }

    private void onUpdateRowClick() {
        if (latestRelease != null && latestRelease.isNewerThanCurrent()) {
            showUpdateDialog();
            return;
        }
        if (checkingUpdate) {
            manualUpdateCheck = true;
            return;
        }
        manualUpdateCheck = true;
        checkForUpdate();
    }

    private void showUpdateDialog() {
        if (latestRelease == null) {
            return;
        }
        String message = "当前版本：" + Bridge.VERSION_NAME
                + "\n最新版本：" + latestRelease.versionName
                + "\n\n点击按钮前往对应 GitHub 仓库下载新版本。";
        UiDialog.show(this, "发现新版本 " + latestRelease.versionName, message,
                "前往 GitHub 更新", this::openLatestDownload, "稍后");
    }

    private void checkForUpdate() {
        if (checkingUpdate) {
            return;
        }
        checkingUpdate = true;
        if (updateSubtitleView != null
                && !(latestRelease != null && latestRelease.isNewerThanCurrent())) {
            updateSubtitleView.setText("正在检查更新…");
        }
        UpdateChecker.check((release, message) -> {
            checkingUpdate = false;
            boolean manual = manualUpdateCheck;
            manualUpdateCheck = false;
            if (release == null) {
                if (latestRelease != null) {
                    applyUpdateState(latestRelease.isNewerThanCurrent());
                } else {
                    applyUpdateState(false);
                }
                if (manual) {
                    Ui.toast(this, "检查更新失败，请稍后重试");
                }
                return;
            }
            latestRelease = release;
            boolean newer = release.isNewerThanCurrent();
            prefs().edit()
                    .putLong("update_checked_at", System.currentTimeMillis())
                    .putString("update_latest_name", release.versionName)
                    .putInt("update_latest_code", release.versionCode)
                    .putString("update_latest_url", release.pageUrl)
                    .apply();
            applyUpdateState(newer);
            if (manual) {
                if (newer) {
                    showUpdateDialog();
                } else {
                    Ui.toast(this, "已是最新版本");
                }
            }
        });
    }

    private void openLatestDownload() {
        String url = latestRelease == null ? "" : latestRelease.pageUrl;
        openDownloadPage(url);
    }

    /**
     * Opens the release page in a real browser. A bare ACTION_VIEW would let apps that
     * register http(s) filters (short-video clients do) swallow the link, so common
     * browsers are tried by package name first and a chooser is the last resort.
     */
    private void openDownloadPage(String url) {
        if (url == null || url.isEmpty()) {
            url = UpdateChecker.DOWNLOAD_PAGE;
        }
        Intent base = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        String[] browsers = {
                "com.android.chrome",
                "com.android.browser",
                "com.miui.browser",
                "org.mozilla.firefox",
                "com.microsoft.emmx",
                "com.quark.browser",
                "com.UCMobile",
                "com.tencent.mtt",
        };
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            for (String pkg : browsers) {
                Intent candidate = new Intent(base);
                candidate.setPackage(pkg);
                if (candidate.resolveActivity(pm) != null) {
                    startActivity(candidate);
                    return;
                }
            }
            startActivity(Intent.createChooser(base, "打开下载页面"));
        } catch (Throwable t) {
            copyToClipboard(url);
            UiDialog.info(this, "打开链接失败",
                    "已复制下载地址到剪贴板，请用浏览器打开：\n\n" + url);
        }
    }

    private void copyToClipboard(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("HyperVolume", text));
            }
        } catch (Throwable ignored) {
            // clipboard is best effort
        }
    }

    // ------------------------------------------------------------------ state

    private void switchPage(int index) {
        for (int i = 0; i < pages.length; i++) {
            pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            Object[] tag = (Object[]) navItems[i].getTag();
            android.widget.ImageView icon = (android.widget.ImageView) tag[0];
            TextView label = (TextView) tag[1];
            boolean selected = i == index;
            icon.setColorFilter(selected ? Ui.ACCENT : Ui.DIM);
            label.setTextColor(selected ? Ui.ACCENT : Ui.DIM);
            navItems[i].setBackground(selected
                    ? Ui.ripple(Ui.ACCENT, Ui.roundRect(Ui.alpha(Ui.ACCENT, 0x16),
                    Ui.dp(this, 24), 0, 0))
                    : null);
        }
    }

    private void render() {
        if (content == null) {
            return;
        }
        rendering = true;
        cfg = ConfigStore.load(this);
        if (masterSwitch != null) {
            masterSwitch.setChecked(cfg.enabled);
        }
        if (duckSwitch != null) {
            duckSwitch.setChecked(cfg.duck.enabled);
        }
        if (zeroVoiceSwitch != null) {
            zeroVoiceSwitch.setChecked(cfg.duck.zeroVoice);
        }
        if (factorBar != null) {
            int shown = pendingFactor != null ? pendingFactor : cfg.duck.factor;
            factorBar.setProgress(Math.max(0, Math.min(75, shown - 5)));
            factorValue.setText(shown + "%");
            styleChips(shown);
            updatePendingUi();
        }

        String diag = readDiag();
        long ts = parseLong(extract(diag, "ts="), 0L);
        String diagPkg = extract(diag, "pkg=");
        boolean fresh = ts > 0 && System.currentTimeMillis() - ts < 15_000L
                && Bridge.PKG.equals(diagPkg);
        String play = extract(diag, "play=");
        int playing = count(play);
        String duck = extract(diag, "duck=");
        int ducked = 0;
        if (duck != null && duck.startsWith("on:")) {
            String[] parts = duck.split(":");
            ducked = parseInt(parts.length > 1 ? parts[1] : "0", 0);
        }
        String primary = extract(diag, "pri=");

        int stateColor;
        String state;
        boolean ok = false;
        if (!fresh) {
            state = "模块未加载";
            stateColor = Ui.WARN;
        } else if (!cfg.enabled) {
            state = "总开关关闭";
            stateColor = Ui.WARN;
        } else if (!cfg.duck.enabled) {
            state = "压低已关闭";
            stateColor = Ui.WARN;
        } else {
            state = "已生效";
            stateColor = Ui.GOOD;
            ok = true;
        }
        if (heroStatus != null) {
            heroStatus.setText(state);
            heroStatus.setTextColor(stateColor);
        }
        if (heroCard != null) {
            heroCard.setBackground(Ui.roundRect(Ui.alpha(stateColor, Ui.NIGHT ? 0x24 : 0x1A),
                    Ui.dp(this, 26), 0, 0));
        }
        if (badge != null) {
            badge.setState(stateColor, ok);
        }
        if (statLine != null) {
            statLine.setText("播放中 " + playing + " · 已压低 " + ducked);
        }
        if (homeForeground != null) {
            homeForeground.setText(primary == null || primary.equals("-")
                    ? "—" : primary);
        }
        if (rangeValue != null) {
            rangeValue.setText(cfg.onlyApps.isEmpty()
                    ? "全部应用" : cfg.onlyApps.size() + " 个应用");
        }
        if (duckStatus != null) {
            String text;
            if (!cfg.duck.enabled) {
                text = "压低已关闭";
            } else if (ducked > 0) {
                text = "正在压低 " + ducked + " 个应用（后台音量 ×" + cfg.duck.factor + "%）";
            } else if (playing == 1) {
                text = "只有 1 个应用在播放，不压低";
            } else if (playing >= 2) {
                text = "检测到 " + playing + " 个播放器，等待新应用接管";
            } else {
                text = "当前没有播放器";
            }
            duckStatus.setText(text);
        }
        if (aboutState != null) {
            aboutState.setText(state);
        }
        rendering = false;
    }

    private static final int REQ_APPS = 7;
    private static final int REQ_EXPORT_DIAG = 8;

    private void pickApps() {
        if (cfg == null) {
            return;
        }
        Intent intent = new Intent(this, AppPickerActivity.class);
        intent.putStringArrayListExtra(AppPickerActivity.EXTRA_SELECTED,
                new ArrayList<>(cfg.onlyApps));
        startActivityForResult(intent, REQ_APPS);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT_DIAG && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                if (out != null && pendingDiagnostics != null) {
                    out.write(pendingDiagnostics.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    Ui.toast(this, "日志已导出");
                }
            } catch (Throwable t) {
                Ui.toast(this, "导出失败：" + t.getClass().getSimpleName());
            }
            return;
        }
        if (requestCode == REQ_APPS && resultCode == RESULT_OK && data != null) {
            ArrayList<String> picked =
                    data.getStringArrayListExtra(AppPickerActivity.EXTRA_SELECTED);
            if (cfg != null) {
                cfg.onlyApps.clear();
                if (picked != null) {
                    cfg.onlyApps.addAll(picked);
                }
                ConfigStore.save(this, cfg);
                render();
            }
        }
    }

    /** Slider tick: one step per integer percent, only when system haptics are enabled. */
    private void tick(View anchor, int step) {
        if (step == lastHapticStep) {
            return;
        }
        lastHapticStep = step;
        if (!hapticsEnabled()) {
            return;
        }
        anchor.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK);
    }

    private boolean hapticsEnabled() {
        try {
            return Settings.System.getInt(getContentResolver(),
                    Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 1;
        } catch (Throwable t) {
            return true;
        }
    }

    private void setFactor(int percent) {
        if (cfg == null) {
            return;
        }
        int value = Math.max(5, Math.min(80, percent));
        pendingFactor = value;
        if (factorBar != null) {
            factorBar.setProgress(value - 5);
        }
        if (factorValue != null) {
            factorValue.setText(value + "%");
        }
        styleChips(value);
        updatePendingUi();
        View anchor = factorValue != null ? factorValue : getWindow().getDecorView();
        tick(anchor, value);
    }

    private void updatePendingUi() {
        boolean pending = pendingFactor != null;
        if (saveFactor != null) {
            saveFactor.setVisibility(pending ? View.VISIBLE : View.GONE);
        }
        if (factorPendingHint != null) {
            factorPendingHint.setVisibility(pending ? View.VISIBLE : View.GONE);
        }
    }

    private void savePendingFactor() {
        if (cfg == null || pendingFactor == null) {
            return;
        }
        cfg.duck.factor = pendingFactor;
        cfg.nonce++;
        ConfigStore.save(this, cfg);
        pendingFactor = null;
        updatePendingUi();
        Ui.toast(this, "已保存并立即生效");
        View anchor = factorValue != null ? factorValue : getWindow().getDecorView();
        tick(anchor, cfg.duck.factor);
    }

    private void styleChips(int factor) {
        for (TextView chip : presetChips) {
            if (chip == null || !(chip.getTag() instanceof Integer)) {
                continue;
            }
            boolean selected = (Integer) chip.getTag() == factor;
            chip.setTextColor(selected ? Color.WHITE : Ui.TEXT);
            chip.setBackground(Ui.ripple(selected ? Color.WHITE : Ui.ACCENT,
                    Ui.roundRect(selected ? Ui.ACCENT : Ui.SURFACE_2,
                            Ui.dp(this, 12), 0, 0)));
        }
    }

    private void showFactorInput() {
        if (cfg == null) {
            return;
        }
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(pendingFactor != null ? pendingFactor : cfg.duck.factor));
        input.setSelection(input.getText().length());
        input.setTextColor(Ui.TEXT);
        input.setTextSize(18);
        input.setGravity(Gravity.CENTER);
        input.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        input.setBackground(Ui.roundRect(Ui.SURFACE_2, Ui.dp(this, 12), Ui.STROKE, Ui.dp(this, 1)));
        UiDialog.view(this, "后台音量压低至", input, "确定", () -> {
            int value;
            try {
                value = Integer.parseInt(input.getText().toString().trim());
            } catch (Throwable t) {
                Ui.toast(this, "请输入 5–80 的数字");
                return;
            }
            if (value < 5 || value > 80) {
                Ui.toast(this, "范围是 5%–80%");
                return;
            }
            setFactor(value);
        });
    }

    /** Marketing device name (HyperOS keeps it in ro.product.marketname). */
    private String deviceName() {
        String market = prop("ro.product.marketname");
        if (market == null || market.isEmpty()) {
            market = prop("ro.product.odm.marketname");
        }
        if (market == null || market.isEmpty()) {
            market = prop("ro.product.vendor.marketname");
        }
        if (market != null && !market.isEmpty()) {
            return market.replace("Xiaomi", "小米").replace("Redmi", "红米");
        }
        String model = Build.MODEL == null ? "" : Build.MODEL;
        switch (model) {
            case "25098PN5AC":
                return "小米 17 Pro";
            case "25098PN5C":
                return "小米 17";
            default:
                String brand = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER;
                return (brand + " " + model).trim();
        }
    }

    private static String prop(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object value = sp.getMethod("get", String.class).invoke(null, key);
            return value == null ? "" : value.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // ------------------------------------------------------------------ dialogs

    private void showDiagnostics() {
        StringBuilder sb = new StringBuilder();
        sb.append("版本：").append(Bridge.VERSION_NAME).append('\n');
        sb.append("设备：").append(deviceName()).append('\n');
        sb.append("Android：").append(Build.VERSION.RELEASE).append('\n');
        sb.append("诊断：").append(readDiag()).append('\n');
        sb.append("配置：").append(ConfigStore.load(this).toJson());
        String history = readLog();
        if (!history.isEmpty()) {
            sb.append("\n\n最近状态记录：\n").append(history.length() > 9000
                    ? history.substring(history.length() - 9000) : history);
        }
        String crash = CrashLog.last(this);
        if (!crash.isEmpty()) {
            sb.append("\n\n上次崩溃：\n").append(crash.length() > 800
                    ? crash.substring(0, 800) : crash);
        }
        pendingDiagnostics = sb.toString();
        UiDialog.show(this, "运行诊断", sb.toString(), "导出日志",
                this::exportDiagnostics, "关闭");
    }

    private void exportDiagnostics() {
        if (pendingDiagnostics == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE,
                "multivol-diag-" + System.currentTimeMillis() + ".txt");
        startActivityForResult(intent, REQ_EXPORT_DIAG);
    }

    private CharSequence numbered(String[] lines, int start) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < lines.length; i++) {
            int from = sb.length();
            sb.append(String.valueOf(start + i)).append("、").append(lines[i]).append('\n');
            sb.setSpan(new LeadingMarginSpan.Standard(0, Ui.dp(this, 20)),
                    from, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private void showHelp() {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append("规则\n");
        sb.append(numbered(new String[]{
                "同时有多个应用在发声时，最后开始播放的那个应用保持正常音量，"
                        + "其他正在播放的应用被压低。",
                "只有一个应用发声时不压低。",
                "新应用开始播放后约 1.2 秒接管“前台”位置；把前台应用划到桌面不影响判断，"
                        + "只要它还在发声就继续正常播放。",
                "通话中不压低。"}, 1));
        sb.append("\n关于百分比\n");
        sb.append("「后台音量压低至 X%」是后台播放器相对当前音量的增益："
                + "50% 表示把后台声音压到原来的一半，不是把系统媒体音量调成 50%。\n\n安装\n");
        sb.append(numbered(new String[]{
                "安装 APK。",
                "LSPosed 启用模块，作用域只勾「系统框架」。",
                "首次修改作用域后点主页右上角的快捷重启，会重启 Android 系统框架"
                        + "（需 root；类似重启手机，会出现开机动画并需要重新解锁），"
                        + "或手动重启手机；之后更新 APK 会自动热重载。"}, 1));
        UiDialog.show(this, "使用说明", sb, "知道了", null, null);
    }

    private void showScopeHelp() {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(numbered(new String[]{
                "LSPosed → 模块 → 启用「HyperVolume」。",
                "点进模块，作用域只勾「系统框架」。",
                "首次修改后点主页右上角的快捷重启（需 root；会重启 Android 系统框架，"
                        + "类似重启手机），或手动重启手机。",
                "概览页显示「已生效」。"}, 1));
        sb.append("\n仍无效：LSPosed → 日志，搜索 HyperVolume。");
        UiDialog.show(this, "检查 LSPosed 作用域", sb, "知道了", null, null);
    }

    private void showRestartSheet() {
        UiDialog.restartScope(this, this::restartScope);
    }

    private void restartScope() {
        Ui.toast(this, "正在请求 root 权限…");
        new Thread(() -> {
            try {
                String command = "if [ \"$(getprop init.svc.zygote_secondary)\" = \"running\" ]; then"
                        + " setprop ctl.restart zygote_secondary; fi;"
                        + " setprop ctl.restart zygote";
                // Let the shell resolve su at execution time, so root-manager su
                // wrappers work regardless of what Java can see on its PATH.
                Process p = new ProcessBuilder("/system/bin/sh", "-c",
                        "su -c '" + command + "'")
                        .redirectErrorStream(true).start();
                int code = p.waitFor();
                if (code != 0) {
                    android.util.Log.w("HyperVolume", "restart scope failed, exit=" + code);
                    runOnUiThread(() -> Ui.toast(this,
                            "重启作用域失败：请先在 root 管理器中为 HyperVolume"
                                    + "开启「超级用户」权限，或手动重启手机"));
                }
            } catch (Throwable t) {
                android.util.Log.w("HyperVolume", "restart scope failed", t);
                runOnUiThread(() -> Ui.toast(this,
                        "重启作用域失败：请确认已授予 HyperVolume root 权限，或手动重启手机"));
            }
        }, "restart-scope").start();
    }

    // ------------------------------------------------------------------ helpers

    private String readLog() {
        try {
            String raw = Settings.System.getString(getContentResolver(), Bridge.SETTINGS_LOG);
            return raw == null ? "" : raw;
        } catch (Throwable t) {
            return "";
        }
    }

    private String readDiag() {
        try {
            String raw = android.provider.Settings.System.getString(getContentResolver(),
                    Bridge.SETTINGS_DIAG);
            return raw == null ? "" : raw;
        } catch (Throwable t) {
            return "";
        }
    }

    private static String extract(String source, String key) {
        if (source == null) {
            return null;
        }
        int start = source.indexOf(key);
        if (start < 0) {
            return null;
        }
        start += key.length();
        int end = source.indexOf(';', start);
        return end < 0 ? source.substring(start) : source.substring(start, end);
    }

    private static int count(String csv) {
        if (csv == null || csv.isEmpty() || csv.equals("-")) {
            return 0;
        }
        int n = 1;
        for (int i = 0; i < csv.length(); i++) {
            if (csv.charAt(i) == ',') {
                n++;
            }
        }
        return n;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Throwable t) {
            return fallback;
        }
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value.trim());
        } catch (Throwable t) {
            return fallback;
        }
    }
}
