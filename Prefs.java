package com.ron.screencam;

import android.content.Context;
import android.content.SharedPreferences;

/** Setting keys and default values, shared by the screen and the floating cam. */
final class Prefs {
    static final String FRONT = "front", DRAG = "drag", SNAP = "snap", SMOOTH = "smooth",
            OUTLINE = "outline", RAINBOW = "rainbow", FLIP = "flip", PASS = "pass",
            WIDTH = "width", HEIGHT = "height", LENGTH = "length",
            X = "x", Y = "y", Z = "z", COLOR = "color", STROKE = "stroke",
            ROUND = "round", OPACITY = "opacity", ZOOM = "zoom";

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences("screencam", Context.MODE_PRIVATE);
    }

    static boolean on(SharedPreferences p, String k) {
        boolean def = k.equals(FRONT) || k.equals(DRAG) || k.equals(SMOOTH) || k.equals(OUTLINE);
        return p.getBoolean(k, def);
    }

    static int num(SharedPreferences p, String k) {
        int def;
        switch (k) {
            case WIDTH: def = 130; break;
            case HEIGHT: def = 230; break;
            case LENGTH: def = 6; break;
            case X: def = 90; break;
            case Y: def = 15; break;
            case Z: def = 100; break;
            case COLOR: def = 0xFFFF2E93; break;
            case STROKE: def = 4; break;
            case ROUND: def = 24; break;
            case OPACITY: def = 100; break;
            case ZOOM: def = 100; break;
            default: def = 0;
        }
        return p.getInt(k, def);
    }
}
