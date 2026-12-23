package com.ron.screencam;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A flat on/off switch drawn in the app's own colors. */
class Toggle extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean on;

    Toggle(Context c, boolean on) {
        super(c);
        this.on = on;
    }

    void set(boolean value) {
        on = value;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        paint.setColor(on ? 0xFF2E8BFF : 0xFF1B2F5C);
        c.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(on ? w - h / 2 : h / 2, h / 2, h * 0.38f, paint);
    }
}
