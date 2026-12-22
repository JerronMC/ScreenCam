package com.ron.screencam;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.TextureView;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/** The floating mini phone: front style has a top dot, back style has lenses. */
class PhoneView extends FrameLayout {
    final TextureView texture;
    private final View decor;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;

    private boolean front = true, outline = true, rainbow, flip;
    private int color = 0xFFFF2E93;
    private float depth, stroke, radius, zoom = 1f;

    PhoneView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);

        texture = new TextureView(c);
        addView(texture);
        texture.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Math.max(0, radius - bezel()));
            }
        });
        texture.setClipToOutline(true);

        decor = new View(c) {
            @Override
            protected void onDraw(Canvas canvas) {
                drawDecor(canvas);
            }
        };
        addView(decor, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    void style(SharedPreferences p) {
        front = Prefs.on(p, Prefs.FRONT);
        outline = Prefs.on(p, Prefs.OUTLINE);
        rainbow = Prefs.on(p, Prefs.RAINBOW);
        flip = Prefs.on(p, Prefs.FLIP);
        color = Prefs.num(p, Prefs.COLOR);
        depth = Prefs.num(p, Prefs.LENGTH) * dp;
        stroke = Prefs.num(p, Prefs.STROKE) * dp;
        radius = Prefs.num(p, Prefs.ROUND) * dp;
        zoom = Prefs.num(p, Prefs.ZOOM) / 100f;

        int edge = Math.round(bezel());
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        lp.setMargins(edge, edge, edge + Math.round(depth), edge + Math.round(depth));
        texture.setLayoutParams(lp);
        texture.invalidateOutline();
        invalidate();
        decor.invalidate();
    }

    private float bezel() {
        return 5 * dp + (outline ? stroke : 0);
    }

    private int accent() {
        if (!rainbow) return color;
        float hue = (System.currentTimeMillis() % 3600) / 10f;
        return Color.HSVToColor(new float[]{hue, 0.85f, 1f});
    }

    @Override
    protected void onDraw(Canvas c) {
        // Side of the phone (the "length"), then the body
        RectF body = new RectF(0, 0, getWidth() - depth, getHeight() - depth);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF12002B);
        for (float d = depth; d > 0; d -= 1) {
            c.drawRoundRect(body.left + d, body.top + d, body.right + d, body.bottom + d,
                    radius, radius, paint);
        }
        paint.setColor(front ? 0xFF1B0638 : 0xFF3A0CA3);
        c.drawRoundRect(body, radius, radius, paint);
    }

    private void drawDecor(Canvas c) {
        float w = getWidth() - depth, h = getHeight() - depth;
        int accent = accent();

        if (outline && stroke > 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setColor(accent);
            float i = stroke / 2;
            c.drawRoundRect(i, i, w - i, h - i, radius, radius, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        float top = bezel();
        if (front) {
            float r = Math.max(4 * dp, w * 0.035f);
            paint.setColor(0xFF05010F);
            c.drawCircle(w / 2, top + r * 2, r, paint);
            paint.setColor(0xFF00E5FF);
            c.drawCircle(w / 2 + r * 0.25f, top + r * 2 - r * 0.25f, r * 0.3f, paint);
        } else {
            float r = w * 0.09f;
            float left = top + 4 * dp;
            paint.setColor(0xDD12002B);
            c.drawRoundRect(left, left, left + r * 2.8f, left + r * 5f, r, r, paint);
            for (int n = 0; n < 2; n++) {
                float cx = left + r * 1.4f, cy = left + r * 1.35f + n * r * 2.3f;
                paint.setColor(accent);
                c.drawCircle(cx, cy, r, paint);
                paint.setColor(0xFF05010F);
                c.drawCircle(cx, cy, r * 0.72f, paint);
                paint.setColor(0xFF00E5FF);
                c.drawCircle(cx + r * 0.2f, cy - r * 0.2f, r * 0.18f, paint);
            }
            paint.setColor(0xFFFFE600);
            c.drawCircle(left + r * 3.6f, left + r * 0.8f, r * 0.35f, paint);
        }
        if (rainbow && outline) decor.postInvalidateOnAnimation();
    }

    /** Keeps the picture un-stretched in every rotation, then applies zoom and flip. */
    void fit(int bufferW, int bufferH, int sensor, int rotation) {
        float w = texture.getWidth(), h = texture.getHeight();
        if (w == 0 || h == 0 || bufferW == 0) return;
        boolean sideways = sensor == 90 || sensor == 270;
        float cw = sideways ? bufferH : bufferW;
        float ch = sideways ? bufferW : bufferH;
        boolean turned = rotation == 1 || rotation == 3;
        float scale = Math.max(w / (turned ? ch : cw), h / (turned ? cw : ch)) * zoom;

        Matrix m = new Matrix();
        m.postScale(cw / w, ch / h, w / 2, h / 2);
        m.postRotate(-90 * rotation, w / 2, h / 2);
        m.postScale(flip ? -scale : scale, scale, w / 2, h / 2);
        texture.setTransform(m);
    }
}
