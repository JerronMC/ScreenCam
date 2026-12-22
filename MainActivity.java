package com.ron.screencam;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int PINK = 0xFFFF2E93, CYAN = 0xFF00E5FF, YELLOW = 0xFFFFE600,
            LIME = 0xFF7CFF4F, VIOLET = 0xFF7B2FF7, NIGHT = 0xFF12002B, CARD = 0xFF2A0A5E;

    private SharedPreferences prefs;
    private LinearLayout page;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        getWindow().setStatusBarColor(NIGHT);
        getWindow().setNavigationBarColor(NIGHT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        build();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        build();
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            toast("If no popup appears, allow Camera in App info");
        }
    }

    private boolean hasCamera() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private void build() {
        current = null;
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(px(16), px(16), px(16), px(24));
        scroll.addView(page);

        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{NIGHT, 0xFF3A0CA3, 0xFF6A0572}));
        root.addView(scroll);

        TextView title = text("📸 Screen Cam", 32, YELLOW);
        title.setGravity(Gravity.CENTER);
        page.addView(title);
        TextView by = text("✨ Made by Ron ✨", 15, CYAN);
        by.setGravity(Gravity.CENTER);
        page.addView(by);

        card("🔑 Permissions");
        button(hasCamera() ? "✅ Camera allowed" : "📷 1. Allow Camera", hasCamera() ? LIME : YELLOW, v -> {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{Manifest.permission.CAMERA,
                        Manifest.permission.POST_NOTIFICATIONS}, 1);
            } else {
                requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
            }
        });
        boolean access = CamService.instance != null;
        button(access ? "✅ Accessibility on" : "♿ 2. Turn on Accessibility", access ? LIME : YELLOW,
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button("⚙️ App info (if a switch is blocked)", CYAN, v -> startActivity(new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()))));

        card("🎬 Camera");
        button("🚀 SHOW CAM", PINK, v -> send(CamService.SHOW));
        button("🙈 HIDE CAM", VIOLET, v -> send(CamService.HIDE));
        toggle("🤳 Front cam (off = back cam)", Prefs.FRONT);
        toggle("🧈 Smooth mode", Prefs.SMOOTH);
        toggle("🪞 Flip picture", Prefs.FLIP);
        slider("🔍 Zoom %", Prefs.ZOOM, 100, 300);
        note("Tip: double tap the floating cam to switch front / back.");

        card("📐 Size");
        slider("↔️ Width", Prefs.WIDTH, 60, 320);
        slider("↕️ Height", Prefs.HEIGHT, 60, 520);
        slider("🧱 Length (phone thickness)", Prefs.LENGTH, 0, 24);
        button("🐣 Mini", CYAN, v -> preset(90, 160));
        button("😎 Normal", LIME, v -> preset(130, 230));
        button("🦖 Big", YELLOW, v -> preset(220, 390));

        card("🎯 Position");
        toggle("✋ Draggable", Prefs.DRAG);
        toggle("🧲 Snap to side after drag", Prefs.SNAP);
        if (!Prefs.on(prefs, Prefs.DRAG)) {
            slider("➡️ X %", Prefs.X, 0, 100);
            slider("⬇️ Y %", Prefs.Y, 0, 100);
            slider("🔭 Z (closer / farther) %", Prefs.Z, 50, 160);
        } else {
            note("Turn off Draggable to set X, Y, Z by hand.");
        }

        card("🌈 Style");
        toggle("🖍️ Outline", Prefs.OUTLINE);
        toggle("🦄 Rainbow outline", Prefs.RAINBOW);
        note("Outline color");
        swatches();
        hue();
        slider("✏️ Outline thickness", Prefs.STROKE, 1, 12);
        slider("⭕ Roundness", Prefs.ROUND, 0, 60);
        slider("👻 Opacity %", Prefs.OPACITY, 20, 100);
        toggle("👆 Touch goes through cam", Prefs.PASS);

        current = null;
        button("♻️ Reset everything", PINK, v -> {
            prefs.edit().clear().apply();
            build();
        });
        TextView end = text("Made with 💖 by Ron", 16, YELLOW);
        end.setGravity(Gravity.CENTER);
        page.addView(end, spaced());

        ScrollView old = lastScroll;
        final int y = old == null ? 0 : old.getScrollY();
        lastScroll = scroll;
        setContentView(root);
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    private ScrollView lastScroll;
    private LinearLayout current;

    private void send(String action) {
        if (!hasCamera()) {
            toast("Allow the camera first (step 1)");
        } else if (CamService.instance == null) {
            toast("Turn on Accessibility first (step 2)");
        } else {
            startService(new Intent(this, CamService.class).setAction(action));
        }
    }

    private void preset(int w, int h) {
        prefs.edit().putInt(Prefs.WIDTH, w).putInt(Prefs.HEIGHT, h).putInt(Prefs.Z, 100).apply();
        build();
    }

    // ---------- UI pieces ----------

    private void card(String heading) {
        current = new LinearLayout(this);
        current.setOrientation(LinearLayout.VERTICAL);
        current.setPadding(px(14), px(12), px(14), px(14));
        current.setBackground(shape(CARD, 22, PINK));
        current.addView(text(heading, 20, Color.WHITE));
        page.addView(current, spaced());
    }

    private void button(String label, int color, View.OnClickListener click) {
        TextView b = text(label, 16, color == PINK || color == VIOLET ? Color.WHITE : NIGHT);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(12), px(14), px(12), px(14));
        b.setBackground(shape(color, 30, 0));
        b.setOnClickListener(v -> {
            v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(70).withEndAction(() -> {
                v.animate().scaleX(1).scaleY(1).setDuration(120).start();
                click.onClick(v);
            }).start();
        });
        LinearLayout parent = current != null ? current : page;
        parent.addView(b, spaced());
    }

    private void toggle(String label, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text(label, 16, Color.WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        TextView pill = text("", 14, NIGHT);
        pill.setGravity(Gravity.CENTER);
        paintPill(pill, Prefs.on(prefs, key));
        row.addView(pill, new LinearLayout.LayoutParams(px(72), px(36)));
        row.setOnClickListener(v -> {
            boolean now = !Prefs.on(prefs, key);
            prefs.edit().putBoolean(key, now).apply();
            paintPill(pill, now);
            if (key.equals(Prefs.DRAG)) build();
        });
        current.addView(row, spaced());
    }

    private void paintPill(TextView pill, boolean on) {
        pill.setText(on ? "ON" : "OFF");
        pill.setTextColor(on ? NIGHT : Color.WHITE);
        pill.setBackground(shape(on ? LIME : PINK, 30, 0));
    }

    private void slider(String label, String key, int min, int max) {
        TextView title = text(label + ":  " + Prefs.num(prefs, key), 15, CYAN);
        current.addView(title, spaced());
        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Prefs.num(prefs, key) - min);
        bar.setThumbTintList(ColorStateList.valueOf(YELLOW));
        bar.setProgressTintList(ColorStateList.valueOf(PINK));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(CYAN));
        bar.setOnSeekBarChangeListener(new Slide() {
            @Override
            public void onProgressChanged(SeekBar s, int value, boolean user) {
                if (!user) return;
                prefs.edit().putInt(key, value + min).apply();
                title.setText(label + ":  " + (value + min));
            }
        });
        current.addView(bar);
    }

    private void swatches() {
        LinearLayout row = new LinearLayout(this);
        int[] colors = {PINK, 0xFFFF3B30, 0xFFFF9500, YELLOW, LIME, CYAN, VIOLET, Color.WHITE};
        for (int color : colors) {
            View dot = new View(this);
            dot.setBackground(shape(color, 30, 0));
            dot.setOnClickListener(v -> pick(color));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(34), 1);
            lp.setMargins(px(2), 0, px(2), 0);
            row.addView(dot, lp);
        }
        current.addView(row, spaced());
    }

    private void hue() {
        SeekBar bar = new SeekBar(this);
        bar.setMax(359);
        int[] rainbow = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
                0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
        GradientDrawable track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, rainbow);
        track.setCornerRadius(px(8));
        track.setSize(-1, px(10));
        bar.setProgressDrawable(track);
        bar.setThumbTintList(ColorStateList.valueOf(Color.WHITE));
        float[] hsv = new float[3];
        Color.colorToHSV(Prefs.num(prefs, Prefs.COLOR), hsv);
        bar.setProgress((int) hsv[0]);
        bar.setOnSeekBarChangeListener(new Slide() {
            @Override
            public void onProgressChanged(SeekBar s, int value, boolean user) {
                if (user) pick(Color.HSVToColor(new float[]{value, 0.9f, 1f}));
            }
        });
        current.addView(bar, spaced());
    }

    private void pick(int color) {
        prefs.edit().putInt(Prefs.COLOR, color).putBoolean(Prefs.OUTLINE, true)
                .putBoolean(Prefs.RAINBOW, false).apply();
    }

    private void note(String message) {
        current.addView(text(message, 13, YELLOW), spaced());
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable shape(int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(px(radius));
        if (stroke != 0) d.setStroke(px(2), stroke);
        return d;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = px(10);
        return lp;
    }

    private int px(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private abstract static class Slide implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar s) { }

        @Override
        public void onStopTrackingTouch(SeekBar s) { }
    }
}
