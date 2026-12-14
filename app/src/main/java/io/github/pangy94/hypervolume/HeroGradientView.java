package io.github.pangy94.hypervolume;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** Animated hero gradient; fades into the theme background at its bottom edge. */
public class HeroGradientView extends View {

    private static final int[] LIGHT_A = {
            Color.parseColor("#B7D0FF"),
            Color.parseColor("#D9B8FF"),
            Color.parseColor("#AEEBFF")
    };
    private static final int[] LIGHT_B = {
            Color.parseColor("#FFC2DD"),
            Color.parseColor("#BFC2FF"),
            Color.parseColor("#B9F7FF")
    };
    private static final int[] DARK_A = {
            Color.parseColor("#1B2A4A"),
            Color.parseColor("#2B1F45"),
            Color.parseColor("#12303F")
    };
    private static final int[] DARK_B = {
            Color.parseColor("#3A2340"),
            Color.parseColor("#1C2F52"),
            Color.parseColor("#102C3A")
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] paletteA;
    private final int[] paletteB;
    private final int fadeColor;
    private final int blobColor;
    private float phase;
    private ValueAnimator animator;

    public HeroGradientView(Context context) {
        super(context);
        paletteA = Ui.NIGHT ? DARK_A : LIGHT_A;
        paletteB = Ui.NIGHT ? DARK_B : LIGHT_B;
        fadeColor = Ui.BG;
        blobColor = Ui.NIGHT
                ? Color.argb(90, 70, 110, 220)
                : Color.argb(120, 120, 160, 255);
        paint.setDither(true);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(5200);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    private static int[] shift(int[] palette, float degrees) {
        int[] out = new int[palette.length];
        float[] hsv = new float[3];
        for (int i = 0; i < palette.length; i++) {
            Color.colorToHSV(palette[i], hsv);
            hsv[0] = (hsv[0] + degrees + 360f) % 360f;
            out[i] = Color.HSVToColor(Color.alpha(palette[i]), hsv);
        }
        return out;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }
        float drift = (float) Math.sin(phase * Math.PI * 2) * 0.3f;
        float hue = (phase * 2f - 1f) * 24f;
        paint.setAlpha(255);
        paint.setShader(new LinearGradient(-w * drift, 0, w * (1 + drift), h,
                shift(paletteA, hue), null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        paint.setAlpha((int) (phase * 255));
        paint.setShader(new LinearGradient(w, 0, 0, h,
                shift(paletteB, hue * 0.8f), null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setAlpha(255);

        float bx = (float) (0.5 + 0.5 * Math.sin(phase * Math.PI * 2)) * w;
        float by = (float) (0.5 + 0.5 * Math.cos(phase * Math.PI * 2)) * h;
        paint.setShader(new RadialGradient(bx, by, Math.max(w, h) * 0.62f,
                Ui.NIGHT ? Color.argb(130, 80, 120, 235) : Color.argb(150, 110, 150, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);

        paint.setShader(new RadialGradient(w * 0.28f, h * 0.16f, Math.max(w, h) * 0.8f,
                Color.argb(Ui.NIGHT ? 40 : 140, 255, 255, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        float fadeStart = h * 0.62f;
        paint.setShader(new LinearGradient(0, fadeStart, 0, h,
                Color.TRANSPARENT, fadeColor, Shader.TileMode.CLAMP));
        canvas.drawRect(0, fadeStart, w, h, paint);
        paint.setShader(null);
    }
}
