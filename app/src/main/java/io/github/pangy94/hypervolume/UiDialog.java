package io.github.pangy94.hypervolume;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Brand-styled dialogs so secondary screens never fall back to the stock Material frame. */
public final class UiDialog {

    private UiDialog() {
    }

    public static void info(Context c, String title, String message) {
        show(c, title, message, "知道了", null, null);
    }

    public static void confirm(Context c, String title, String message, String positive,
                               Runnable onPositive) {
        show(c, title, message, positive, onPositive, "取消");
    }

    public static void show(Context c, String title, CharSequence message, String positive,
                            Runnable onPositive, String negative) {
        LinearLayout card = card(c, title);
        TextView body = Ui.text(c, message, 13, Ui.DIM, false);
        body.setLineSpacing(Ui.dp(c, 3), 1f);
        final int maxHeight = Math.min(
                c.getResources().getDisplayMetrics().heightPixels * 40 / 100, Ui.dp(c, 340));
        ScrollView scroll = new ScrollView(c) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(widthMeasureSpec,
                        android.view.View.MeasureSpec.makeMeasureSpec(
                                maxHeight, android.view.View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(body);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(c, 14);
        slp.bottomMargin = Ui.dp(c, 18);
        card.addView(scroll, slp);

        LinearLayout buttons = Ui.row(c);
        if (negative != null) {
            TextView no = Ui.bigButton(c, negative, false);
            no.setOnClickListener(v -> pendingDismiss());
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nlp.rightMargin = Ui.dp(c, 10);
            buttons.addView(no, nlp);
        }
        TextView yes = Ui.bigButton(c, positive == null ? "知道了" : positive, true);
        yes.setOnClickListener(v -> {
            if (onPositive != null) {
                onPositive.run();
            }
            pendingDismiss();
        });
        buttons.addView(yes, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(buttons);

        Dialog dialog = present(c, card);
        dialog.setOnDismissListener(d -> pending = null);
        pending = dialog;
        dialog.show();
        size(c, dialog);
    }

    /** Menu with tappable rows, used for scene actions and other short choosers. */
    public static void menu(Context c, String title, String[] items, IntConsumer onPick) {
        LinearLayout card = card(c, title);
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            TextView row = Ui.text(c, items[i], 15, Ui.TEXT, false);
            row.setPadding(Ui.dp(c, 6), Ui.dp(c, 16), Ui.dp(c, 6), Ui.dp(c, 16));
            row.setBackground(Ui.ripple(Ui.ACCENT,
                    Ui.roundRect(Ui.SURFACE_2, Ui.dp(c, 14), Ui.STROKE, Ui.dp(c, 1))));
            row.setOnClickListener(v -> {
                if (onPick != null) {
                    onPick.accept(index);
                }
                pendingDismiss();
            });
            card.addView(row);
        }
        Dialog dialog = present(c, card);
        pending = dialog;
        dialog.show();
        size(c, dialog);
    }

    /** Dialog around a custom content view (for example the per-app volume slider). */
    public static void view(Context c, String title, View content, String positive,
                            Runnable onPositive) {
        LinearLayout card = card(c, title);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(c, 12);
        clp.bottomMargin = Ui.dp(c, 18);
        card.addView(content, clp);

        LinearLayout buttons = Ui.row(c);
        TextView no = Ui.bigButton(c, "取消", false);
        no.setOnClickListener(v -> pendingDismiss());
        buttons.addView(no, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView yes = Ui.bigButton(c, positive, true);
        yes.setOnClickListener(v -> {
            if (onPositive != null) {
                onPositive.run();
            }
            pendingDismiss();
        });
        buttons.addView(yes, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(buttons);

        Dialog dialog = present(c, card);
        pending = dialog;
        dialog.show();
        size(c, dialog);
    }

    /** Standard centered dialog for the LSPosed scope restart, matching the Help dialog. */
    public static void restartScope(Context c, Runnable onRestart) {
        LinearLayout card = card(c, "重启作用域");
        TextView hint = Ui.text(c,
                "软重启会短暂黑屏并锁屏，未保存的应用状态可能丢失。",
                13, Ui.DIM, false);
        hint.setLineSpacing(Ui.dp(c, 3), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 10);
        card.addView(hint, hlp);

        final boolean[] checked = {true};
        Ui.CheckCircle check = Ui.checkCircle(c, 22);
        LinearLayout row = Ui.row(c);
        row.setMinimumHeight(Ui.dp(c, 44));
        row.setBackground(Ui.rippleMask(Ui.ACCENT,
                Ui.roundRect(Ui.SURFACE, Ui.dp(c, 14), 0, 0)));
        row.setClickable(true);
        row.setContentDescription("系统框架，已勾选");
        TextView label = Ui.text(c, "系统框架", 15, Ui.TEXT, false);
        row.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(check);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(c, 14);
        card.addView(row, rlp);

        LinearLayout buttons = Ui.row(c);
        TextView cancel = Ui.bigButton(c, "取消", false);
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cancelLp.rightMargin = Ui.dp(c, 10);
        buttons.addView(cancel, cancelLp);
        TextView restart = Ui.bigButton(c, "重启", true);
        buttons.addView(restart, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(c, 18);
        card.addView(buttons, blp);

        Dialog dialog = present(c, card);
        cancel.setOnClickListener(v -> dialog.dismiss());
        row.setOnClickListener(v -> {
            checked[0] = !checked[0];
            check.setChecked(checked[0]);
            row.setContentDescription(checked[0] ? "系统框架，已勾选" : "系统框架，未勾选");
            restart.setEnabled(checked[0]);
            restart.setAlpha(checked[0] ? 1f : 0.4f);
        });
        restart.setOnClickListener(v -> {
            if (!checked[0]) {
                return;
            }
            dialog.dismiss();
            if (onRestart != null) {
                onRestart.run();
            }
        });
        dialog.show();
        size(c, dialog);
    }

    // ------------------------------------------------------------------ internals

    private static Dialog pending;

    private static void pendingDismiss() {
        Dialog dialog = pending;
        pending = null;
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }

    private static LinearLayout card(Context c, String title) {
        LinearLayout card = Ui.card(c);
        card.setOrientation(LinearLayout.VERTICAL);
        TextView heading = Ui.text(c, title == null ? "" : title, 18, Ui.TEXT, true);
        card.addView(heading);
        return card;
    }

    private static Dialog present(Context c, LinearLayout card) {
        Dialog dialog = new Dialog(c);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(card);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.55f);
            window.setGravity(Gravity.CENTER);
            window.setDecorFitsSystemWindows(false);
        }
        applyImmersiveBars(dialog);
        dialog.setOnShowListener(d -> applyImmersiveBars(dialog));
        return dialog;
    }

    /** Dialog windows otherwise keep the opaque theme navigation bar instead of the page behind. */
    private static void applyImmersiveBars(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setStatusBarContrastEnforced(false);
        window.setNavigationBarContrastEnforced(false);
        View decor = window.getDecorView();
        WindowInsetsController controller = decor.getWindowInsetsController();
        if (controller != null) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            // The dialog dims the page behind it, so light system-bar icons stay readable.
            controller.setSystemBarsAppearance(0, light);
        }
    }

    private static void size(Context c, Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        DisplayMetrics metrics = c.getResources().getDisplayMetrics();
        int width = Math.min(metrics.widthPixels - Ui.dp(c, 44), Ui.dp(c, 420));
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
