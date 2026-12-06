package com.vidyoutuoke.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

public class AuroraBackgroundView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] particleX = new float[32];
    private final float[] particleY = new float[32];
    private final float[] particleSize = new float[32];
    private final float[] particlePhase = new float[32];

    private RadialGradient purple;
    private RadialGradient blue;
    private RadialGradient violet;

    private long startTime;
    private boolean running;
    private final boolean tvTheme;
    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            if (running) {
                invalidate();
                postDelayed(this, 33);
            }
        }
    };

    public AuroraBackgroundView(Context context) {
        this(context, false);
    }

    public AuroraBackgroundView(Context context, boolean tvTheme) {
        super(context);
        this.tvTheme = tvTheme;

        for (int i = 0; i < particleX.length; i++) {
            particleX[i] = ((i * 73) % 997) / 997f;
            particleY[i] = ((i * 137) % 991) / 991f;
            particleSize[i] = 1.2f + (i % 4) * 0.7f;
            particlePhase[i] = i * 0.73f;
        }

        startTime = System.currentTimeMillis();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);

        float radius = Math.max(w, h) * 0.62f;

        purple = new RadialGradient(
            0, 0, radius,
            tvTheme ? new int[] {
                Color.argb(155, 190, 18, 38),
                Color.argb(75, 110, 10, 25),
                Color.TRANSPARENT
            } : new int[] {
                Color.argb(175, 175, 55, 255),
                Color.argb(85, 115, 45, 235),
                Color.TRANSPARENT
            },
            null, Shader.TileMode.CLAMP);

        blue = new RadialGradient(
            0, 0, radius,
            tvTheme ? new int[] {
                Color.argb(95, 115, 12, 28),
                Color.argb(45, 75, 8, 18),
                Color.TRANSPARENT
            } : new int[] {
                Color.argb(165, 35, 125, 255),
                Color.argb(80, 30, 95, 220),
                Color.TRANSPARENT
            },
            null, Shader.TileMode.CLAMP);

        violet = new RadialGradient(
            0, 0, radius * 0.85f,
            tvTheme ? new int[] {
                Color.argb(110, 225, 35, 55),
                Color.argb(50, 120, 12, 28),
                Color.TRANSPARENT
            } : new int[] {
                Color.argb(145, 225, 65, 255),
                Color.argb(75, 145, 45, 220),
                Color.TRANSPARENT
            },
            null, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        int w = getWidth();
        int h = getHeight();

        canvas.drawColor(tvTheme ? Color.rgb(5, 5, 7) : Color.rgb(7, 5, 27));

        float time = (System.currentTimeMillis() - startTime) / 1000f;

        float radius = Math.max(w, h) * 0.62f;

        float x = w * (0.25f + 0.13f * (float)Math.sin(time * 0.22f));
        float y = h * (0.28f + 0.12f * (float)Math.cos(time * 0.19f));

        paint.setShader(purple);
        canvas.save();
        canvas.translate(x, y);
        canvas.drawCircle(0, 0, radius, paint);
        canvas.restore();

        x = w * (0.78f + 0.12f * (float)Math.sin(time * 0.17f + 2));
        y = h * (0.65f + 0.15f * (float)Math.cos(time * 0.21f));

        paint.setShader(blue);
        canvas.save();
        canvas.translate(x, y);
        canvas.drawCircle(0, 0, radius, paint);
        canvas.restore();

        x = w * (0.48f + 0.16f * (float)Math.sin(time * 0.13f + 4));
        y = h * (0.92f + 0.08f * (float)Math.cos(time * 0.18f));

        paint.setShader(violet);
        canvas.save();
        canvas.translate(x, y);
        canvas.drawCircle(0, 0, radius * 0.85f, paint);
        canvas.restore();

        paint.setShader(null);

        for (int i = 0; i < particleX.length; i++) {
            float particleXPos = particleX[i] * w
                + (float)Math.sin(time * 0.18f + particlePhase[i]) * 15;

            float particleYPos = (particleY[i] * h
                - time * (5 + i % 7) + h) % h;

            int alpha = 75 + (int)(
                115 * (0.5 + 0.5 *
                Math.sin(time * 1.2f + particlePhase[i])));

            paint.setColor(tvTheme ? Color.argb(alpha, 255, 75, 85)
                : Color.argb(alpha, 215, 195, 255));

            canvas.drawCircle(
                particleXPos, particleYPos, particleSize[i], paint);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        removeCallbacks(frame);
        post(frame);
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(frame);
        super.onDetachedFromWindow();
    }

    public void pauseAnimation() {
        running = false;
        removeCallbacks(frame);
    }

    public void resumeAnimation() {
        if (getWindowToken() != null && !running) {
            running = true;
            post(frame);
        }
    }
}
