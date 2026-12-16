package io.github.pangy94.hypervolume;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Small programmatic design system: palette, cards, chips, rows, navigation. */
public final class Ui {

    // Palette is (re)assigned by syncTheme() from the current night-mode configuration.
    public static boolean NIGHT = true;
    public static int BG;
    public static int SURFACE;
    public static int SURFACE_2;
    public static int STROKE;
    public static int TEXT;
    public static int DIM;
    public static int FAINT;
    public static int ACCENT;
    public static int ACCENT_2;
    public static int GOOD;
    public static int WARN;
    public static int BAD;
    // Frosted-glass palette used by the floating nav bar and the collapsing header.
    public static int GLASS_TOP;
    public static int GLASS_BOTTOM;
    public static int GLASS_RIM;
    public static int GLASS_GLOSS;
    public static int GLASS_HAIRLINE;
    public static int[] STREAM_COLORS = new int[6];

    public static final float RADIUS_CARD = 20f;
    public static final float RADIUS_INNER = 14f;

    static {
        applyPalette(true);
    }

    private Ui() {
    }

    /** Reads the system night mode and swaps the palette before any view is built. */
    public static void syncTheme(Context c) {
        int mode = c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        boolean night = mode == Configuration.UI_MODE_NIGHT_YES;
        NIGHT = night;
        applyPalette(night);
    }

    private static void applyPalette(boolean night) {
        if (night) {
            BG = Color.parseColor("#0B0C0F");
            SURFACE = Color.parseColor("#17181D");
            SURFACE_2 = Color.parseColor("#212329");
            STROKE = Color.parseColor("#26282F");
            TEXT = Color.parseColor("#F3F4F8");
            DIM = Color.parseColor("#9AA0AC");
            FAINT = Color.parseColor("#63687A");
            ACCENT = Color.parseColor("#5B8CFF");
            ACCENT_2 = Color.parseColor("#8A6BFF");
            GOOD = Color.parseColor("#3DDC84");
            WARN = Color.parseColor("#F5B942");
            BAD = Color.parseColor("#FF6B81");
            // Smoke-dark glass: mostly opaque in the middle, a bright rim and a soft top sheen.
            GLASS_TOP = Color.parseColor("#E01C1E25");
            GLASS_BOTTOM = Color.parseColor("#F0111216");
            GLASS_RIM = Color.parseColor("#3DFFFFFF");
            GLASS_GLOSS = Color.parseColor("#1FFFFFFF");
            GLASS_HAIRLINE = Color.parseColor("#26FFFFFF");
            STREAM_COLORS = new int[]{
                    Color.parseColor("#5B8CFF"),
                    Color.parseColor("#F472B6"),
                    Color.parseColor("#37D39B"),
                    Color.parseColor("#F5B942"),
                    Color.parseColor("#22D3EE"),
                    Color.parseColor("#A78BFA"),
            };
        } else {
            BG = Color.parseColor("#F1F2F4");
            SURFACE = Color.parseColor("#FFFFFF");
            SURFACE_2 = Color.parseColor("#F3F4F6");
            STROKE = Color.parseColor("#ECEDF0");
            TEXT = Color.parseColor("#17181C");
            DIM = Color.parseColor("#7C818D");
            FAINT = Color.parseColor("#A7ACB6");
            ACCENT = Color.parseColor("#2F7CF6");
            ACCENT_2 = Color.parseColor("#6A5CFF");
            GOOD = Color.parseColor("#3ECF5A");
            WARN = Color.parseColor("#E8A13A");
            BAD = Color.parseColor("#E5484D");
            // Milk-white glass: light enough to keep text crisp, transparent enough to see the page.
            GLASS_TOP = Color.parseColor("#D9FFFFFF");
            GLASS_BOTTOM = Color.parseColor("#F0F4F5F8");
            GLASS_RIM = Color.parseColor("#22000000");
            GLASS_GLOSS = Color.parseColor("#99FFFFFF");
            GLASS_HAIRLINE = Color.parseColor("#14000000");
            STREAM_COLORS = new int[]{
                    Color.parseColor("#2F7CF6"),
                    Color.parseColor("#D94E9B"),
                    Color.parseColor("#12B76A"),
                    Color.parseColor("#D98A00"),
                    Color.parseColor("#0E9DB8"),
                    Color.parseColor("#7C5CE0"),
            };
        }
    }

    /** Transparent system bars; the activity draws edge to edge and pads by inset itself. */
    public static void applySystemBars(Activity activity) {
        try {
            Window window = activity.getWindow();
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
            // Must run after setContentView(): PhoneWindow#getInsetsController() dereferences
            // the DecorView and throws when it has not been installed yet.
            View decor = window.peekDecorView();
            if (decor == null) {
                return;
            }
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(NIGHT ? 0 : light, light);
            }
        } catch (Throwable ignored) {
            // cosmetic only: never let bar styling break the activity
        }
    }

    // ------------------------------------------------------------------ basics

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static int alpha(int color, int a) {
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static GradientDrawable roundRect(int fill, float radiusPx, int strokeColor,
                                             float strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokeColor != 0) {
            d.setStroke(Math.max(1, Math.round(strokePx)), strokeColor);
        }
        return d;
    }

    public static Drawable ripple(int rippleColor, Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(alpha(rippleColor, 0x33)), content, null);
    }

    /** Ripple bounded by a rounded mask, so nav items light up as pills instead of rectangles. */
    public static Drawable rippleMask(int rippleColor, Drawable mask) {
        return new RippleDrawable(ColorStateList.valueOf(alpha(rippleColor, 0x26)), null, mask);
    }

    /** Large page heading, MIUIX-style (30sp, bold, tight). */
    public static TextView pageTitle(Context c, String s) {
        return text(c, s, 30, TEXT, true);
    }

    public static TextView pageSubtitle(Context c, String s) {
        return text(c, s, 14, DIM, false);
    }

    /** Small caps-ish grouping label that sits above a card (settings-section style). */
    public static TextView sectionLabel(Context c, String s) {
        TextView tv = text(c, s, 12, FAINT, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(c, 6);
        lp.topMargin = dp(c, 4);
        lp.bottomMargin = dp(c, 8);
        tv.setLayoutParams(lp);
        tv.setLetterSpacing(0.04f);
        return tv;
    }

    /** Text-only info row: bold label on top, gray value below (MIUIX settings style). */
    public static LinearLayout infoRow(Context c, String label, String value) {
        LinearLayout col = column(c);
        col.setPadding(dp(c, 4), dp(c, 12), dp(c, 4), dp(c, 12));
        col.addView(text(c, label, 16, TEXT, true));
        TextView v = text(c, value == null ? "" : value, 14, DIM, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 5);
        col.addView(v, lp);
        return col;
    }

    /** Compact key/value row: label left, value right on the same baseline. */
    public static LinearLayout listRow(Context c, String label, String value) {
        LinearLayout row = row(c);
        row.setPadding(dp(c, 20), dp(c, 14), dp(c, 20), dp(c, 14));
        row.addView(text(c, label, 15, TEXT, false));
        TextView v = text(c, value == null ? "" : value, 13, DIM, false);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setGravity(Gravity.END);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(c, 12);
        row.addView(v, lp);
        return row;
    }

    /** Thin ring with a check mark (or exclamation) used by the status hero card. */
    public static final class StatusBadge extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int color = GOOD;
        private boolean ok = true;

        StatusBadge(Context c) {
            super(c);
        }

        public void setState(int color, boolean ok) {
            this.color = color;
            this.ok = ok;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float pad = dp(getContext(), 6);
            float r = Math.min(w, h) / 2f - pad;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(getContext(), 5));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(color);
            canvas.drawCircle(w / 2f, h / 2f, r, paint);

            Path path = new Path();
            if (ok) {
                path.moveTo(w * 0.32f, h * 0.52f);
                path.lineTo(w * 0.45f, h * 0.66f);
                path.lineTo(w * 0.70f, h * 0.36f);
            } else {
                path.moveTo(w * 0.5f, h * 0.30f);
                path.lineTo(w * 0.5f, h * 0.58f);
                path.moveTo(w * 0.5f, h * 0.70f);
                path.lineTo(w * 0.5f, h * 0.71f);
            }
            paint.setStrokeWidth(dp(getContext(), 7));
            canvas.drawPath(path, paint);
        }
    }

    public static StatusBadge statusBadge(Context c, float sizeDp) {
        StatusBadge badge = new StatusBadge(c);
        badge.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return badge;
    }

    /** Round checkbox used by the floating restart card. */
    public static final class CheckCircle extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path checkPath = new Path();
        private boolean checked = true;

        CheckCircle(Context c) {
            super(c);
        }

        public void setChecked(boolean value) {
            if (checked != value) {
                checked = value;
                invalidate();
            }
        }

        public boolean isChecked() {
            return checked;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float r = Math.min(w, h) / 2f;
            paint.setStyle(Paint.Style.FILL);
            if (checked) {
                paint.setColor(ACCENT);
                canvas.drawCircle(w / 2f, h / 2f, r, paint);
                paint.setColor(Color.WHITE);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(w * 0.13f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                checkPath.reset();
                checkPath.moveTo(w * 0.30f, h * 0.52f);
                checkPath.lineTo(w * 0.44f, h * 0.66f);
                checkPath.lineTo(w * 0.72f, h * 0.36f);
                canvas.drawPath(checkPath, paint);
            } else {
                paint.setColor(SURFACE_2);
                canvas.drawCircle(w / 2f, h / 2f, r, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, dp(getContext(), 1.2f)));
                paint.setColor(STROKE);
                canvas.drawCircle(w / 2f, h / 2f, r - paint.getStrokeWidth() / 2f, paint);
            }
        }
    }

    public static CheckCircle checkCircle(Context c, float sizeDp) {
        CheckCircle check = new CheckCircle(c);
        check.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return check;
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) {
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static ImageView icon(Context c, int res, int tint, float sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        int s = dp(c, sizeDp);
        iv.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return iv;
    }

    // ------------------------------------------------------------------ containers

    public static LinearLayout column(Context c) {
        LinearLayout ll = new LinearLayout(c);
        ll.setOrientation(LinearLayout.VERTICAL);
        return ll;
    }

    public static LinearLayout row(Context c) {
        LinearLayout ll = new LinearLayout(c);
        ll.setOrientation(LinearLayout.HORIZONTAL);
        ll.setGravity(Gravity.CENTER_VERTICAL);
        return ll;
    }

    public static LinearLayout card(Context c) {
        LinearLayout ll = column(c);
        ll.setBackground(roundRect(SURFACE, dp(c, RADIUS_CARD), 0, 0));
        int p = dp(c, 18);
        ll.setPadding(p, dp(c, 16), p, dp(c, 16));
        return ll;
    }

    /** Card whose rows manage their own horizontal padding (settings-list style). */
    public static LinearLayout listCard(Context c) {
        LinearLayout ll = column(c);
        ll.setBackground(roundRect(SURFACE, dp(c, RADIUS_CARD), 0, 0));
        ll.setPadding(0, dp(c, 4), 0, dp(c, 4));
        return ll;
    }

    /** Softly tinted status card, used for the "module active" hero panel. */
    public static LinearLayout tintCard(Context c, int color) {
        LinearLayout ll = column(c);
        ll.setBackground(roundRect(alpha(color, NIGHT ? 0x24 : 0x1A),
                dp(c, RADIUS_CARD), 0, 0));
        int p = dp(c, 18);
        ll.setPadding(p, dp(c, 16), p, dp(c, 16));
        return ll;
    }

    public static void addCard(LinearLayout root, View card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(card.getContext(), 12);
        root.addView(card, lp);
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(alpha(STROKE, 0xFF));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.7f)));
        lp.leftMargin = dp(c, 18);
        lp.rightMargin = dp(c, 18);
        v.setLayoutParams(lp);
        return v;
    }

    public static void gap(Context c, LinearLayout root, float dpHeight) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dpHeight)));
        root.addView(v);
    }

    // ------------------------------------------------------------------ widgets

    public static Switch switchView(Context c, boolean checked,
                                    android.widget.CompoundButton.OnCheckedChangeListener l) {
        Switch sw = new Switch(c);
        sw.setChecked(checked);
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{},
        };
        sw.setTrackTintList(new ColorStateList(states,
                new int[]{alpha(ACCENT, 0x80), STROKE}));
        sw.setThumbTintList(new ColorStateList(states,
                new int[]{ACCENT, Color.parseColor("#6E7488")}));
        sw.setOnCheckedChangeListener(l);
        return sw;
    }

    public static SeekBar seekBar(Context c, int max, int progress, int color,
                                  SeekBar.OnSeekBarChangeListener listener) {
        SeekBar bar = new SeekBar(c);
        bar.setMax(max);
        bar.setProgress(progress);
        bar.setProgressTintList(ColorStateList.valueOf(color));
        bar.setThumbTintList(ColorStateList.valueOf(color));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(alpha(STROKE, 0xFF)));
        bar.setOnSeekBarChangeListener(listener);
        return bar;
    }

    public static TextView bigButton(Context c, String label, boolean primary) {
        TextView tv = text(c, label, 14, primary ? Color.WHITE : TEXT, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(c, 13), 0, dp(c, 13));
        tv.setBackground(ripple(primary ? Color.WHITE : TEXT,
                primary
                        ? roundRect(ACCENT, dp(c, RADIUS_INNER), 0, 0)
                        : roundRect(SURFACE_2, dp(c, RADIUS_INNER), 0, 0)));
        return tv;
    }

    // ------------------------------------------------------------------ presets

    public static TextView presetChip(Context c, String label, boolean selected) {
        TextView tv = text(c, label, 13, TEXT, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(c, 2), dp(c, 8), dp(c, 2), dp(c, 8));
        stylePreset(tv, selected);
        return tv;
    }

    public static void stylePreset(TextView tv, boolean selected) {
        Context c = tv.getContext();
        tv.setTextColor(selected ? SURFACE : TEXT);
        tv.setBackground(ripple(TEXT,
                selected
                        ? roundRect(TEXT, dp(c, 12), 0, 0)
                        : roundRect(SURFACE_2, dp(c, 12), 0, 0)));
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }
}
