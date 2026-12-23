package com.ron.screencam;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final int BG = 0xFF050B16, CARD = 0xFF0B1630, EDGE = 0xFF17306A,
            FIELD = 0xFF12234A, BLUE = 0xFF2E8BFF, SOFT = 0xFF8FB8FF, WHITE = 0xFFFFFFFF,
            GREEN = 0xFF2FD98B, RED = 0xFFE5484D;

    private SharedPreferences prefs;
    private int tab;
    private ScrollView scroll;
    private LinearLayout card;
    private LinearLayout page;
    private PhoneView preview;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        if (state != null) tab = state.getInt("tab");
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(CARD);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        prefs.registerOnSharedPreferenceChangeListener(this);
        build();
    }

    @Override
    protected void onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onPause();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (preview != null) stylePreview();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        build();
        if (!hasCamera()) toast("If no prompt appears, allow Camera in App info");
    }

    private boolean hasCamera() {
        return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    // ---------- frame ----------

    private void build() {
        final int keep = scroll != null && scroll.getTag() != null && (int) scroll.getTag() == tab
                ? scroll.getScrollY() : 0;
        preview = null;
        card = null;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        root.addView(header());
        if (tab == 0 || tab == 2 || tab == 3) root.addView(previewBox());

        scroll = new ScrollView(this);
        scroll.setTag(tab);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(px(16), 0, px(16), px(20));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        if (tab == 0) homeTab();
        else if (tab == 1) cameraTab();
        else if (tab == 2) styleTab();
        else if (tab == 3) layoutTab();
        else controlsTab();

        root.addView(navigation());
        setContentView(root);
        final ScrollView view = scroll;
        view.post(() -> view.scrollTo(0, keep));
    }

    private View header() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(18), px(14), px(18), px(10));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.icon);
        row.addView(logo, new LinearLayout.LayoutParams(px(46), px(46)));

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(px(12), 0, 0, 0);
        TextView title = text("SCREEN CAM", 20, WHITE, true);
        title.setLetterSpacing(0.14f);
        names.addView(title);
        names.addView(text("Made by Ron", 12, SOFT, false));
        row.addView(names, new LinearLayout.LayoutParams(0, -2, 1));

        boolean live = CamService.instance != null && CamService.instance.showing();
        TextView badge = text(live ? "LIVE" : "OFF", 11, WHITE, true);
        badge.setLetterSpacing(0.12f);
        badge.setPadding(px(12), px(5), px(12), px(5));
        badge.setBackground(shape(live ? RED : FIELD, 6, 0));
        row.addView(badge);
        return row;
    }

    private View previewBox() {
        FrameLayout box = new FrameLayout(this);
        box.setBackground(shape(0xFF081127, 14, EDGE));
        preview = new PhoneView(this, true);
        box.addView(preview);
        stylePreview();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(tab == 0 ? 210 : 180));
        lp.setMargins(px(16), 0, px(16), px(4));
        box.setLayoutParams(lp);
        return box;
    }

    /** Scales the real shape down so it fits inside the preview box. */
    private void stylePreview() {
        preview.style(prefs);
        int w = Prefs.num(prefs, Prefs.WIDTH), h = Prefs.num(prefs, Prefs.HEIGHT);
        int shape = Prefs.num(prefs, Prefs.SHAPE);
        if (shape == PhoneView.CIRCLE || shape == PhoneView.SQUARE) w = h = Math.min(w, h);
        int depth = Prefs.num(prefs, Prefs.LENGTH);
        float room = tab == 0 ? 190 : 160;
        float scale = Math.min(1f, room / (h + depth));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                px(w + depth), px(h + depth), Gravity.CENTER);
        preview.setLayoutParams(lp);
        preview.setScaleX(scale);
        preview.setScaleY(scale);
        preview.setAlpha(Prefs.num(prefs, Prefs.OPACITY) / 100f);
    }

    private View navigation() {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(CARD);
        int[] icons = {R.drawable.ic_home, R.drawable.ic_camera, R.drawable.ic_style,
                R.drawable.ic_layout, R.drawable.ic_controls};
        String[] names = {"Home", "Camera", "Style", "Layout", "Controls"};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            int color = tab == i ? BLUE : SOFT;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, px(9), 0, px(9));
            item.addView(icon(icons[i], color), new LinearLayout.LayoutParams(px(23), px(23)));
            item.addView(text(names[i], 11, color, tab == i));
            item.setOnClickListener(v -> {
                tab = index;
                build();
            });
            bar.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return bar;
    }

    // ---------- tabs ----------

    private void homeTab() {
        boolean live = CamService.instance != null && CamService.instance.showing();
        button(page, live ? "STOP CAMERA" : "START CAMERA", live ? R.drawable.ic_stop : R.drawable.ic_play,
                live ? RED : BLUE, v -> send(live ? CamService.HIDE : CamService.SHOW));

        section("SETUP");
        boolean cam = hasCamera();
        step(cam ? R.drawable.ic_check : R.drawable.ic_camera, "Camera permission",
                cam ? "Allowed" : "Tap to allow", cam, v -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{Manifest.permission.CAMERA,
                                Manifest.permission.POST_NOTIFICATIONS}, 1);
                    } else {
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
                    }
                });
        boolean access = CamService.instance != null;
        step(access ? R.drawable.ic_check : R.drawable.ic_access, "Accessibility service",
                access ? "Enabled" : "Tap, then turn on Screen Cam", access,
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        step(R.drawable.ic_info, "App info", "Use if a switch is blocked", false,
                v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()))));

        section("MY PRESETS");
        for (int i = 1; i <= 3; i++) {
            final int slot = i;
            boolean saved = Prefs.hasSlot(this, slot);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(text("Preset " + slot + (saved ? "" : "  (empty)"), 15, WHITE, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(small(R.drawable.ic_save, v -> {
                Prefs.saveSlot(this, slot);
                toast("Saved to preset " + slot);
                build();
            }));
            row.addView(small(R.drawable.ic_load, v -> {
                if (!Prefs.hasSlot(this, slot)) {
                    toast("Save something here first");
                    return;
                }
                Prefs.loadSlot(this, slot);
                build();
            }));
            card.addView(row, spaced());
        }
    }

    private void cameraTab() {
        section("LENS");
        choice("Camera", Prefs.FRONT, new String[]{"Back", "Front"});
        slider("Zoom", Prefs.ZOOM, 100, 400, "%");
        toggle("Flashlight (back camera)", Prefs.TORCH);

        section("PICTURE");
        choice("Quality", Prefs.QUALITY, new String[]{"480p", "720p HD", "1080p"});
        toggle("Smooth mode (high frame rate)", Prefs.SMOOTH);
        slider("Brightness", Prefs.EXPOSURE, -100, 100, "");
        choice("White balance", Prefs.WHITE,
                new String[]{"Auto", "Daylight", "Cloudy", "Indoor", "Fluorescent"});
        choice("Filter", Prefs.FILTER,
                new String[]{"None", "Mono", "Noir", "Warm", "Cool", "Vivid"});

        section("ORIENTATION");
        toggle("Mirror horizontally", Prefs.FLIP);
        toggle("Flip vertically", Prefs.UPSIDE);
        choice("Rotate", Prefs.ROTATE, new String[]{"0°", "90°", "180°", "270°"});
    }

    private void styleTab() {
        section("SHAPE");
        choice("Frame", Prefs.SHAPE, new String[]{"Phone", "Circle", "Square", "Rounded"});
        slider("Corner roundness", Prefs.ROUND, 0, 60, "");
        slider("Length (body thickness)", Prefs.LENGTH, 0, 24, "");
        toggle("Phone details (dot and lenses)", Prefs.DETAILS);

        section("OUTLINE");
        toggle("Enable outline", Prefs.OUTLINE);
        slider("Outline thickness", Prefs.STROKE, 1, 24, " dp");
        slider("Outline strength", Prefs.LINE_ALPHA, 10, 100, "%");
        choice("Outline style", Prefs.LINE,
                new String[]{"Solid", "Dashed", "Corners", "Double", "Glow"});
        toggle("Two-color gradient", Prefs.GRADIENT);
        toggle("Animated RGB", Prefs.RAINBOW);
        colors("Main color", Prefs.COLOR);
        colors("Second color (gradient)", Prefs.COLOR2);

        section("VISIBILITY");
        slider("Camera opacity", Prefs.OPACITY, 20, 100, "%");
    }

    private void layoutTab() {
        section("SIZE");
        slider("Width", Prefs.WIDTH, 60, 360, "");
        slider("Height", Prefs.HEIGHT, 60, 600, "");
        LinearLayout row = new LinearLayout(this);
        String[] names = {"Small", "Medium", "Large"};
        int[][] sizes = {{90, 160}, {130, 230}, {220, 390}};
        for (int i = 0; i < names.length; i++) {
            final int[] s = sizes[i];
            TextView chip = chip(names[i], false);
            chip.setOnClickListener(v -> {
                prefs.edit().putInt(Prefs.WIDTH, s[0]).putInt(Prefs.HEIGHT, s[1])
                        .putInt(Prefs.Z, 100).apply();
                build();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(px(3), 0, px(3), 0);
            row.addView(chip, lp);
        }
        card.addView(row, spaced());

        section("POSITION");
        toggle("Draggable", Prefs.DRAG);
        toggle("Snap to edge after drag", Prefs.SNAP);
        if (!Prefs.on(prefs, Prefs.DRAG)) {
            slider("X (left to right)", Prefs.X, 0, 100, "%");
            slider("Y (top to bottom)", Prefs.Y, 0, 100, "%");
            slider("Z (far to near)", Prefs.Z, 50, 160, "%");
        } else {
            note("Turn off Draggable to set X, Y and Z by hand.");
        }
    }

    private void controlsTab() {
        String[] actions = {"Nothing", "Switch camera", "Flashlight", "Take photo", "Close cam"};
        section("GESTURES");
        choice("Double tap", Prefs.DOUBLE_TAP, actions);
        choice("Long press", Prefs.LONG_PRESS, actions);
        toggle("Pinch to resize", Prefs.PINCH);
        toggle("Touch passes through cam", Prefs.PASS);
        note("To unlock a pass-through cam, tap Lock / Unlock in the notification.");

        section("CAPTURE");
        button(card, "TAKE PHOTO NOW", R.drawable.ic_camera, BLUE, v -> send(CamService.PHOTO));
        note("Photos are saved in Pictures/ScreenCam.");

        button(page, "RESET ALL SETTINGS", R.drawable.ic_reset, FIELD, v -> {
            prefs.edit().clear().apply();
            build();
        });
    }

    private void send(String action) {
        if (!hasCamera()) {
            toast("Allow the camera first");
        } else if (CamService.instance == null) {
            toast("Enable the Accessibility service first");
        } else {
            startService(new Intent(this, CamService.class).setAction(action));
            page.postDelayed(() -> {
                if (!isFinishing()) build();
            }, 300);
        }
    }

    // ---------- UI pieces ----------

    private void section(String heading) {
        TextView t = text(heading, 12, SOFT, true);
        t.setLetterSpacing(0.16f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(px(4), px(18), 0, px(8));
        page.addView(t, lp);
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(16), px(6), px(16), px(16));
        card.setBackground(shape(CARD, 14, EDGE));
        page.addView(card);
    }

    private void button(LinearLayout parent, String label, int image, int fill,
                        View.OnClickListener click) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER);
        b.setPadding(px(14), px(15), px(14), px(15));
        b.setBackground(shape(fill, 10, 0));
        b.addView(icon(image, WHITE), new LinearLayout.LayoutParams(px(20), px(20)));
        TextView t = text(label, 14, WHITE, true);
        t.setLetterSpacing(0.1f);
        t.setPadding(px(10), 0, 0, 0);
        b.addView(t);
        press(b, click);
        parent.addView(b, spaced());
    }

    private void step(int image, String title, String sub, boolean done, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView i = icon(image, done ? GREEN : BLUE);
        i.setPadding(px(8), px(8), px(8), px(8));
        i.setBackground(shape(FIELD, 10, 0));
        row.addView(i, new LinearLayout.LayoutParams(px(40), px(40)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(px(12), 0, 0, 0);
        words.addView(text(title, 15, WHITE, true));
        words.addView(text(sub, 12, done ? GREEN : SOFT, false));
        row.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        press(row, click);
        card.addView(row, spaced());
    }

    private View small(int image, View.OnClickListener click) {
        ImageView i = icon(image, WHITE);
        i.setPadding(px(9), px(9), px(9), px(9));
        i.setBackground(shape(FIELD, 10, 0));
        press(i, click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(42), px(42));
        lp.leftMargin = px(8);
        i.setLayoutParams(lp);
        return i;
    }

    private void press(View view, View.OnClickListener click) {
        view.setOnClickListener(v -> v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(60)
                .withEndAction(() -> {
                    v.animate().scaleX(1).scaleY(1).setDuration(100).start();
                    click.onClick(v);
                }).start());
    }

    private void toggle(String label, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(px(42));
        row.addView(text(label, 14, WHITE, false), new LinearLayout.LayoutParams(0, -2, 1));
        Toggle t = new Toggle(this, Prefs.on(prefs, key));
        row.addView(t, new LinearLayout.LayoutParams(px(46), px(26)));
        row.setOnClickListener(v -> {
            boolean now = !Prefs.on(prefs, key);
            prefs.edit().putBoolean(key, now).apply();
            t.set(now);
            if (key.equals(Prefs.DRAG)) build();
        });
        card.addView(row, spaced());
    }

    /** A row of chips. Works for number settings and for on/off settings (0 = off, 1 = on). */
    private void choice(String label, String key, String[] options) {
        boolean bool = key.equals(Prefs.FRONT);
        int selected = bool ? (Prefs.on(prefs, key) ? 1 : 0) : Prefs.num(prefs, key);
        card.addView(text(label, 14, WHITE, false), spaced());
        LinearLayout row = new LinearLayout(this);
        TextView[] chips = new TextView[options.length];
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            chips[i] = chip(options[i], i == selected);
            chips[i].setOnClickListener(v -> {
                if (bool) prefs.edit().putBoolean(key, index == 1).apply();
                else prefs.edit().putInt(key, index).apply();
                for (int n = 0; n < chips.length; n++) paintChip(chips[n], n == index);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = px(8);
            row.addView(chips[i], lp);
        }
        HorizontalScrollView side = new HorizontalScrollView(this);
        side.setHorizontalScrollBarEnabled(false);
        side.addView(row);
        card.addView(side, spaced());
    }

    private TextView chip(String label, boolean selected) {
        TextView t = text(label, 13, WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(16), px(9), px(16), px(9));
        paintChip(t, selected);
        return t;
    }

    private void paintChip(TextView t, boolean selected) {
        t.setBackground(shape(selected ? BLUE : FIELD, 8, 0));
    }

    private void slider(String label, String key, int min, int max, String unit) {
        LinearLayout head = new LinearLayout(this);
        head.addView(text(label, 14, WHITE, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(Prefs.num(prefs, key) + unit, 14, BLUE, true);
        head.addView(value);
        card.addView(head, spaced());

        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setProgress(Prefs.num(prefs, key) - min);
        GradientDrawable back = shape(FIELD, 3, 0);
        ClipDrawable fill = new ClipDrawable(shape(BLUE, 3, 0), Gravity.LEFT,
                ClipDrawable.HORIZONTAL);
        LayerDrawable track = new LayerDrawable(new Drawable[]{back, fill});
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        track.setLayerHeight(0, px(5));
        track.setLayerHeight(1, px(5));
        track.setLayerGravity(0, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        track.setLayerGravity(1, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        bar.setProgressDrawable(track);
        bar.setThumbTintList(ColorStateList.valueOf(WHITE));
        bar.setSplitTrack(false);
        fill.setLevel(10000 * (Prefs.num(prefs, key) - min) / (max - min));
        bar.setOnSeekBarChangeListener(new Slide() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean user) {
                if (!user) return;
                prefs.edit().putInt(key, progress + min).apply();
                value.setText((progress + min) + unit);
            }
        });
        card.addView(bar, spaced());
    }

    private void colors(String label, String key) {
        card.addView(text(label, 14, WHITE, false), spaced());
        LinearLayout row = new LinearLayout(this);
        int[] swatches = {BLUE, 0xFF00E0C6, 0xFF39FF14, 0xFFFFB020, 0xFFFF6A00, RED,
                0xFF8B5CF6, WHITE, 0xFF000000};
        for (int color : swatches) {
            View dot = new View(this);
            dot.setBackground(shape(color, 6, Prefs.num(prefs, key) == color ? WHITE : EDGE));
            dot.setOnClickListener(v -> {
                prefs.edit().putInt(key, color).putBoolean(Prefs.RAINBOW, false).apply();
                build();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(30), 1);
            lp.setMargins(px(2), 0, px(2), 0);
            row.addView(dot, lp);
        }
        card.addView(row, spaced());

        // Fine tuning: any hue
        SeekBar bar = new SeekBar(this);
        bar.setMax(359);
        GradientDrawable track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF,
                        0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
        track.setCornerRadius(px(4));
        track.setSize(-1, px(8));
        bar.setProgressDrawable(track);
        bar.setThumbTintList(ColorStateList.valueOf(WHITE));
        float[] hsv = new float[3];
        Color.colorToHSV(Prefs.num(prefs, key), hsv);
        bar.setProgress((int) hsv[0]);
        bar.setOnSeekBarChangeListener(new Slide() {
            @Override
            public void onProgressChanged(SeekBar s, int hue, boolean user) {
                if (!user) return;
                prefs.edit().putInt(key, Color.HSVToColor(new float[]{hue, 0.85f, 1f}))
                        .putBoolean(Prefs.RAINBOW, false).apply();
            }
        });
        card.addView(bar, spaced());
    }

    private void note(String message) {
        card.addView(text(message, 12, SOFT, false), spaced());
    }

    private ImageView icon(int image, int color) {
        ImageView i = new ImageView(this);
        i.setImageResource(image);
        i.setImageTintList(ColorStateList.valueOf(color));
        return i;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return t;
    }

    private GradientDrawable shape(int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(px(radius));
        if (stroke != 0) d.setStroke(px(1), stroke);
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
