package com.ron.screencam;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;

/** Every setting key and its default, shared by the app screen and the floating cam. */
final class Prefs {
    static final String FRONT = "front", DRAG = "drag", SNAP = "snap", SMOOTH = "smooth",
            OUTLINE = "outline", RAINBOW = "rainbow", GRADIENT = "gradient", FLIP = "flip",
            UPSIDE = "upside", PASS = "pass", PINCH = "pinch", TORCH = "torch", DETAILS = "details";

    static final String WIDTH = "width", HEIGHT = "height", LENGTH = "length", X = "x", Y = "y",
            Z = "z", COLOR = "color", COLOR2 = "color2", STROKE = "stroke", ROUND = "round",
            OPACITY = "opacity", LINE_ALPHA = "linealpha", ZOOM = "zoom", SHAPE = "shape",
            LINE = "line", FILTER = "filter", EXPOSURE = "exposure", QUALITY = "quality",
            WHITE = "white", ROTATE = "rotate", DOUBLE_TAP = "doubletap", LONG_PRESS = "longpress";

    private static final Map<String, Boolean> BOOLS = new HashMap<>();
    private static final Map<String, Integer> INTS = new HashMap<>();

    static {
        for (String k : new String[]{FRONT, DRAG, SMOOTH, OUTLINE, PINCH, DETAILS}) BOOLS.put(k, true);
        INTS.put(WIDTH, 130);
        INTS.put(HEIGHT, 230);
        INTS.put(LENGTH, 6);
        INTS.put(X, 90);
        INTS.put(Y, 15);
        INTS.put(Z, 100);
        INTS.put(COLOR, 0xFF2E8BFF);
        INTS.put(COLOR2, 0xFF00E0C6);
        INTS.put(STROKE, 4);
        INTS.put(ROUND, 24);
        INTS.put(OPACITY, 100);
        INTS.put(LINE_ALPHA, 100);
        INTS.put(ZOOM, 100);
        INTS.put(QUALITY, 1);
        INTS.put(DOUBLE_TAP, 1);
        INTS.put(LONG_PRESS, 4);
    }

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences("screencam", Context.MODE_PRIVATE);
    }

    static boolean on(SharedPreferences p, String k) {
        Boolean def = BOOLS.get(k);
        return p.getBoolean(k, def != null && def);
    }

    static int num(SharedPreferences p, String k) {
        Integer def = INTS.get(k);
        return p.getInt(k, def == null ? 0 : def);
    }

    static boolean hasSlot(Context c, int slot) {
        return !c.getSharedPreferences("slot" + slot, Context.MODE_PRIVATE).getAll().isEmpty();
    }

    static void saveSlot(Context c, int slot) {
        copy(get(c), c.getSharedPreferences("slot" + slot, Context.MODE_PRIVATE));
    }

    static void loadSlot(Context c, int slot) {
        copy(c.getSharedPreferences("slot" + slot, Context.MODE_PRIVATE), get(c));
    }

    private static void copy(SharedPreferences from, SharedPreferences to) {
        SharedPreferences.Editor e = to.edit().clear();
        for (Map.Entry<String, ?> item : from.getAll().entrySet()) {
            Object v = item.getValue();
            if (v instanceof Boolean) e.putBoolean(item.getKey(), (Boolean) v);
            if (v instanceof Integer) e.putInt(item.getKey(), (Integer) v);
        }
        // Keeps a slot that holds only defaults from looking empty
        e.putBoolean("saved", true).apply();
    }
}
