package com.ron.screencam;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.TextureView;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

/** The floating camera: shape, body, outline effects and the live picture. */
class PhoneView extends FrameLayout {
    static final int PHONE = 0, CIRCLE = 1, SQUARE = 2, ROUNDED = 3;
    static final int SOLID = 0, DASHED = 1, CORNERS = 2, DOUBLE = 3, GLOW = 4;

    final TextureView texture;
    private final View decor;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final boolean preview;

    private boolean front = true, outline = true, rainbow, gradient, flip, upside, details = true;
    private int color, color2, shape, line, lineAlpha = 100, rotate;
    private float depth, stroke, radius, zoom = 1f;

    PhoneView(Context c, boolean preview) {
        super(c);
        this.preview = preview;
        dp = c.getResources().getDisplayMetrics().density;
        setWillNotDraw(false);

        texture = new TextureView(c);
        addView(texture);
        texture.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                if (shape == CIRCLE) {
                    o.setOval(0, 0, v.getWidth(), v.getHeight());
                } else {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(),
                            Math.max(0, corner() - bezel()));
                }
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
        gradient = Prefs.on(p, Prefs.GRADIENT);
        flip = Prefs.on(p, Prefs.FLIP);
        upside = Prefs.on(p, Prefs.UPSIDE);
        details = Prefs.on(p, Prefs.DETAILS);
        color = Prefs.num(p, Prefs.COLOR);
        color2 = Prefs.num(p, Prefs.COLOR2);
        shape = Prefs.num(p, Prefs.SHAPE);
        line = Prefs.num(p, Prefs.LINE);
        lineAlpha = Prefs.num(p, Prefs.LINE_ALPHA);
        rotate = Prefs.num(p, Prefs.ROTATE) * 90;
        depth = Prefs.num(p, Prefs.LENGTH) * dp;
        stroke = Prefs.num(p, Prefs.STROKE) * dp;
        radius = Prefs.num(p, Prefs.ROUND) * dp;
        zoom = 1f;

        int edge = Math.round(bezel());
        LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        lp.setMargins(edge, edge, edge + Math.round(depth), edge + Math.round(depth));
        texture.setLayoutParams(lp);
        texture.invalidateOutline();

        Paint filter = new Paint();
        ColorMatrix m = filterMatrix(Prefs.num(p, Prefs.FILTER));
        if (m != null) filter.setColorFilter(new ColorMatrixColorFilter(m));
        texture.setLayerPaint(filter);

        invalidate();
        decor.invalidate();
    }

    static ColorMatrix filterMatrix(int id) {
        ColorMatrix m = new ColorMatrix();
        switch (id) {
            case 1: // Mono
                m.setSaturation(0);
                return m;
            case 2: // Noir: high contrast black and white
                m.setSaturation(0);
                m.postConcat(contrast(1.45f));
                return m;
            case 3: // Warm
                m.setScale(1.12f, 1.02f, 0.86f, 1);
                return m;
            case 4: // Cool
                m.setScale(0.88f, 1.0f, 1.16f, 1);
                return m;
            case 5: // Vivid
                m.setSaturation(1.5f);
                m.postConcat(contrast(1.12f));
                return m;
            default:
                return null;
        }
    }

    private static ColorMatrix contrast(float c) {
        float t = 128 * (1 - c);
        return new ColorMatrix(new float[]{
                c, 0, 0, 0, t,
                0, c, 0, 0, t,
                0, 0, c, 0, t,
                0, 0, 0, 1, 0});
    }

    private float bezel() {
        float base = shape == PHONE ? 5 * dp : 2 * dp;
        return base + (outline ? stroke : 0);
    }

    private float corner() {
        return shape == SQUARE ? 4 * dp : radius;
    }

    private Path shapePath(float l, float t, float r, float b, float round) {
        Path path = new Path();
        RectF box = new RectF(l, t, r, b);
        if (shape == CIRCLE) path.addOval(box, Path.Direction.CW);
        else path.addRoundRect(box, round, round, Path.Direction.CW);
        return path;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth() - depth, h = getHeight() - depth;
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(0xFF020611);
        for (float d = depth; d > 0; d -= 1) {
            c.drawPath(shapePath(d, d, w + d, h + d, corner()), paint);
        }
        paint.setColor(0xFF0A1630);
        c.drawPath(shapePath(0, 0, w, h, corner()), paint);
    }

    private void drawDecor(Canvas c) {
        float w = getWidth() - depth, h = getHeight() - depth;
        if (preview) drawPerson(c, w, h);
        if (outline) drawOutline(c, w, h);
        if (shape == PHONE && details) drawPhoneDetails(c, w);
        if (rainbow && outline) decor.postInvalidateOnAnimation();
    }

    private void drawOutline(Canvas c, float w, float h) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);

        if (rainbow) {
            SweepGradient sweep = new SweepGradient(w / 2, h / 2, new int[]{
                    0xFFFF2D55, 0xFFFFCC00, 0xFF34E36B, 0xFF00D4FF, 0xFF5E5CFF, 0xFFFF2D55}, null);
            Matrix spin = new Matrix();
            spin.setRotate((System.currentTimeMillis() % 3600) / 10f, w / 2, h / 2);
            sweep.setLocalMatrix(spin);
            paint.setShader(sweep);
        } else if (gradient) {
            paint.setShader(new LinearGradient(0, 0, w, h, color, color2, Shader.TileMode.CLAMP));
        }

        int alpha = 255 * lineAlpha / 100;
        float half = stroke / 2;
        paint.setAlpha(alpha);
        paint.setStrokeWidth(stroke);
        Path path = shapePath(half, half, w - half, h - half, Math.max(0, corner() - half));

        switch (line) {
            case DASHED:
                paint.setPathEffect(new DashPathEffect(
                        new float[]{stroke * 2.5f + 4 * dp, stroke * 1.5f + 3 * dp}, 0));
                c.drawPath(path, paint);
                break;
            case CORNERS: {
                float cw = w * 0.3f, ch = h * 0.22f;
                if (shape == CIRCLE) {
                    RectF oval = new RectF(half, half, w - half, h - half);
                    for (int a = 20; a < 360; a += 90) c.drawArc(oval, a, 50, false, paint);
                } else {
                    float[][] spots = {{0, 0}, {w - cw, 0}, {0, h - ch}, {w - cw, h - ch}};
                    for (float[] s : spots) {
                        c.save();
                        c.clipRect(s[0], s[1], s[0] + cw, s[1] + ch);
                        c.drawPath(path, paint);
                        c.restore();
                    }
                }
                break;
            }
            case DOUBLE: {
                paint.setStrokeWidth(stroke * 0.35f);
                float a = stroke * 0.175f, b = stroke - a;
                c.drawPath(shapePath(a, a, w - a, h - a, Math.max(0, corner() - a)), paint);
                c.drawPath(shapePath(b, b, w - b, h - b, Math.max(0, corner() - b)), paint);
                break;
            }
            case GLOW: {
                int layers = 6;
                float step = stroke / layers;
                for (int i = 0; i < layers; i++) {
                    float in = step * i + step / 2;
                    paint.setStrokeWidth(step + 1);
                    paint.setAlpha(alpha * (layers - i) / layers);
                    c.drawPath(shapePath(in, in, w - in, h - in, Math.max(0, corner() - in)), paint);
                }
                break;
            }
            default:
                c.drawPath(path, paint);
        }
    }

    /** Front style shows the top camera dot; back style shows the lens module. */
    private void drawPhoneDetails(Canvas c, float w) {
        paint.reset();
        paint.setAntiAlias(true);
        float top = bezel();
        if (front) {
            float r = Math.max(4 * dp, w * 0.033f);
            paint.setColor(0xFF000000);
            c.drawCircle(w / 2, top + r * 2, r, paint);
            paint.setColor(0xFF1F5FD0);
            c.drawCircle(w / 2, top + r * 2, r * 0.45f, paint);
        } else {
            float r = w * 0.085f;
            float left = top + 4 * dp;
            paint.setColor(0xE6071126);
            c.drawRoundRect(left, left, left + r * 2.8f, left + r * 5.1f, r, r, paint);
            for (int n = 0; n < 2; n++) {
                float cx = left + r * 1.4f, cy = left + r * 1.4f + n * r * 2.3f;
                paint.setColor(0xFFB8D4FF);
                c.drawCircle(cx, cy, r, paint);
                paint.setColor(0xFF000000);
                c.drawCircle(cx, cy, r * 0.82f, paint);
                paint.setColor(0xFF12336E);
                c.drawCircle(cx, cy, r * 0.45f, paint);
                paint.setColor(0xFFFFFFFF);
                c.drawCircle(cx + r * 0.2f, cy - r * 0.2f, r * 0.11f, paint);
            }
            paint.setColor(0xFFFFE7B0);
            c.drawCircle(left + r * 3.5f, left + r * 0.8f, r * 0.3f, paint);
        }
    }

    /** Stand-in picture for the settings preview. */
    private void drawPerson(Canvas c, float w, float h) {
        paint.reset();
        paint.setAntiAlias(true);
        paint.setColor(0xFF2A4C86);
        float u = Math.min(w, h);
        c.drawCircle(w / 2, h / 2 - u * 0.1f, u * 0.14f, paint);
        c.drawArc(w / 2 - u * 0.25f, h / 2 + u * 0.08f, w / 2 + u * 0.25f, h / 2 + u * 0.55f,
                180, 180, true, paint);
    }

    /** Keeps the picture un-stretched in every rotation, then applies zoom, mirror and turn. */
    void fit(int bufferW, int bufferH, int sensor, int rotation) {
        float w = texture.getWidth(), h = texture.getHeight();
        if (w == 0 || h == 0 || bufferW == 0) return;
        boolean sideways = sensor == 90 || sensor == 270;
        float cw = sideways ? bufferH : bufferW;
        float ch = sideways ? bufferW : bufferH;
        boolean turned = (rotation % 2 == 1) ^ (rotate % 180 == 90);
        float scale = Math.max(w / (turned ? ch : cw), h / (turned ? cw : ch)) * zoom;

        Matrix m = new Matrix();
        m.postScale(cw / w, ch / h, w / 2, h / 2);
        m.postRotate(-90 * rotation + rotate, w / 2, h / 2);
        m.postScale(flip ? -scale : scale, upside ? -scale : scale, w / 2, h / 2);
        texture.setTransform(m);
    }
}
