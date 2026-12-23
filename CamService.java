package com.ron.screencam;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Icon;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.util.Range;
import android.util.Size;
import android.view.Display;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collections;

public class CamService extends AccessibilityService
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    static final String SHOW = "com.ron.screencam.SHOW", HIDE = "com.ron.screencam.HIDE",
            SWITCH = "com.ron.screencam.SWITCH", LOCK = "com.ron.screencam.LOCK",
            PHOTO = "com.ron.screencam.PHOTO";
    static CamService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retry = this::openCamera;
    private final Runnable refresh = this::refreshNow;
    private SharedPreferences prefs;
    private WindowManager windows;
    private PhoneView phone;
    private WindowManager.LayoutParams params;

    private CameraDevice camera;
    private CameraCaptureSession session;
    private CameraCharacteristics info;
    private CaptureRequest.Builder request;
    private Surface surface;
    private int generation;
    private int bufferW, bufferH, sensor = 90;
    private String opened = "";

    private GestureDetector taps;
    private ScaleGestureDetector pinch;
    private float downX, downY, pinchW, pinchH, pinchScale;
    private int startX, startY;
    private boolean moved, pinched;

    @Override
    protected void onServiceConnected() {
        instance = this;
        prefs = Prefs.get(this);
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null && prefs != null) {
            switch (intent.getAction()) {
                case SHOW: show(); break;
                case HIDE: hide(); break;
                case SWITCH: flipBool(Prefs.FRONT); break;
                case LOCK: flipBool(Prefs.PASS); break;
                case PHOTO: snapshot(); break;
                default: break;
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(Intent intent) {
        hide();
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(this);
        instance = null;
        return super.onUnbind(intent);
    }

    boolean showing() {
        return phone != null;
    }

    private void flipBool(String key) {
        prefs.edit().putBoolean(key, !Prefs.on(prefs, key)).apply();
    }

    // ---------- window ----------

    private void show() {
        if (phone != null) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            toast("Allow the camera first");
            return;
        }
        goForeground();

        phone = new PhoneView(this, false);
        params = new WindowManager.LayoutParams(1, 1,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                0, PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.LEFT;

        phone.texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) {
                openCamera();
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) {
                fit();
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture s) {
                closeCamera();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture s) { }
        });
        setupGestures();
        phone.setOnTouchListener(this::onTouch);

        layout();
        windows.addView(phone, params);

        phone.setScaleX(0.85f);
        phone.setScaleY(0.85f);
        phone.setAlpha(0);
        phone.animate().scaleX(1).scaleY(1).alpha(1).setDuration(220).start();
    }

    private void hide() {
        handler.removeCallbacks(refresh);
        closeCamera();
        if (phone != null) {
            windows.removeView(phone);
            phone = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    private Notification.Action action(int icon, String label, String what) {
        PendingIntent pi = PendingIntent.getService(this, what.hashCode(),
                new Intent(this, CamService.class).setAction(what),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), label, pi).build();
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "cam", "Screen Cam", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "cam")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Screen Cam is live")
                .setContentText("Switch camera, lock touch or stop")
                .setOngoing(true)
                .addAction(action(R.drawable.ic_camera, "Switch", SWITCH))
                .addAction(action(R.drawable.ic_lock, "Lock / Unlock", LOCK))
                .addAction(action(R.drawable.ic_stop, "Stop", HIDE))
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
            } else {
                startForeground(1, n);
            }
        } catch (Exception e) {
            toast("Open Screen Cam and tap Start again");
        }
    }

    private DisplayMetrics screen() {
        DisplayMetrics m = new DisplayMetrics();
        windows.getDefaultDisplay().getRealMetrics(m);
        return m;
    }

    private void layout() {
        float dp = getResources().getDisplayMetrics().density;
        DisplayMetrics screen = screen();

        phone.style(prefs);
        float z = Prefs.num(prefs, Prefs.Z) / 100f;
        int depth = Math.round(Prefs.num(prefs, Prefs.LENGTH) * dp);
        int w = Math.round(Prefs.num(prefs, Prefs.WIDTH) * dp * z);
        int h = Math.round(Prefs.num(prefs, Prefs.HEIGHT) * dp * z);
        if (Prefs.num(prefs, Prefs.SHAPE) == PhoneView.CIRCLE
                || Prefs.num(prefs, Prefs.SHAPE) == PhoneView.SQUARE) {
            w = h = Math.min(w, h);
        }
        params.width = Math.min(screen.widthPixels, w + depth);
        params.height = Math.min(screen.heightPixels, h + depth);
        params.x = (screen.widthPixels - params.width) * Prefs.num(prefs, Prefs.X) / 100;
        params.y = (screen.heightPixels - params.height) * Prefs.num(prefs, Prefs.Y) / 100;
        params.alpha = Prefs.num(prefs, Prefs.OPACITY) / 100f;

        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        if (Prefs.on(prefs, Prefs.PASS)) {
            params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }

        // Smooth mode also asks the screen for its fastest refresh rate
        float rate = 0;
        if (Prefs.on(prefs, Prefs.SMOOTH)) {
            for (Display.Mode m : windows.getDefaultDisplay().getSupportedModes()) {
                rate = Math.max(rate, m.getRefreshRate());
            }
        }
        params.preferredRefreshRate = rate;
    }

    private void update() {
        if (phone == null) return;
        layout();
        windows.updateViewLayout(phone, params);
        phone.post(this::fit);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        // Loading a preset changes many keys at once, so refresh only once
        handler.removeCallbacks(refresh);
        handler.post(refresh);
    }

    private String cameraKey() {
        return Prefs.on(prefs, Prefs.FRONT) + " " + Prefs.on(prefs, Prefs.SMOOTH)
                + " " + Prefs.num(prefs, Prefs.QUALITY);
    }

    private void refreshNow() {
        if (phone == null) return;
        update();
        if (!cameraKey().equals(opened)) {
            closeCamera();
            openCamera();
        } else {
            apply();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        update();
    }

    // ---------- touch ----------

    private void setupGestures() {
        taps = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                run(Prefs.num(prefs, Prefs.DOUBLE_TAP));
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (pinched) return;
                if (phone != null) phone.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                run(Prefs.num(prefs, Prefs.LONG_PRESS));
            }
        });
        pinch = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(ScaleGestureDetector d) {
                pinched = true;
                pinchW = Prefs.num(prefs, Prefs.WIDTH);
                pinchH = Prefs.num(prefs, Prefs.HEIGHT);
                pinchScale = 1;
                return true;
            }

            @Override
            public boolean onScale(ScaleGestureDetector d) {
                pinchScale *= d.getScaleFactor();
                prefs.edit()
                        .putInt(Prefs.WIDTH, clamp(Math.round(pinchW * pinchScale), 60, 360))
                        .putInt(Prefs.HEIGHT, clamp(Math.round(pinchH * pinchScale), 60, 600))
                        .apply();
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
    }

    /** Actions for double tap and long press, in the order shown in the app. */
    private void run(int action) {
        switch (action) {
            case 1: flipBool(Prefs.FRONT); break;
            case 2: flipBool(Prefs.TORCH); break;
            case 3: snapshot(); break;
            case 4: handler.post(this::hide); break;
            default: break;
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private boolean onTouch(View v, MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) pinched = false;
        if (Prefs.on(prefs, Prefs.PINCH)) pinch.onTouchEvent(e);
        taps.onTouchEvent(e);
        if (phone == null) return true;

        boolean drag = Prefs.on(prefs, Prefs.DRAG);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                startX = params.x;
                startY = params.y;
                moved = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (pinched) break;
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                int slop = ViewConfiguration.get(this).getScaledTouchSlop();
                if (Math.abs(dx) > slop || Math.abs(dy) > slop) moved = true;
                if (drag && moved) {
                    params.x = startX + (int) dx;
                    params.y = startY + (int) dy;
                    windows.updateViewLayout(phone, params);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (drag && moved && !pinched) dropped();
                break;
            default:
                break;
        }
        return true;
    }

    private void dropped() {
        DisplayMetrics screen = screen();
        int maxX = Math.max(1, screen.widthPixels - params.width);
        int maxY = Math.max(1, screen.heightPixels - params.height);
        int x = clamp(params.x, 0, maxX);
        if (Prefs.on(prefs, Prefs.SNAP)) x = x < maxX / 2 ? 0 : maxX;

        final int fromX = params.x, fromY = params.y;
        final int toX = x, toY = clamp(params.y, 0, maxY);
        final PhoneView view = phone;
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.setDuration(Prefs.on(prefs, Prefs.SMOOTH) ? 220 : 0);
        a.addUpdateListener(anim -> {
            if (phone != view) return;
            float f = (float) anim.getAnimatedValue();
            params.x = fromX + Math.round((toX - fromX) * f);
            params.y = fromY + Math.round((toY - fromY) * f);
            windows.updateViewLayout(view, params);
            if (f >= 1f) {
                prefs.edit()
                        .putInt(Prefs.X, Math.round(toX * 100f / maxX))
                        .putInt(Prefs.Y, Math.round(toY * 100f / maxY))
                        .apply();
            }
        });
        a.start();
    }

    // ---------- photo ----------

    /** Saves the picture as shown (mirror and filter included) to Pictures/ScreenCam. */
    private void snapshot() {
        if (phone == null || camera == null) {
            toast("Start the camera first");
            return;
        }
        int w = phone.texture.getWidth(), h = phone.texture.getHeight();
        if (w == 0 || h == 0) return;
        Bitmap raw = phone.texture.getBitmap(w * 2, h * 2);
        if (raw == null) return;

        Bitmap out = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        ColorMatrix filter = PhoneView.filterMatrix(Prefs.num(prefs, Prefs.FILTER));
        if (filter != null) paint.setColorFilter(new ColorMatrixColorFilter(filter));
        canvas.scale(2, 2);
        Matrix transform = phone.texture.getTransform(null);
        canvas.concat(transform);
        canvas.drawBitmap(raw, null, new Rect(0, 0, w, h), paint);

        String name = "ScreenCam_" + System.currentTimeMillis() + ".jpg";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                values.put(MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/ScreenCam");
                Uri uri = getContentResolver().insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IOException("no uri");
                try (OutputStream stream = getContentResolver().openOutputStream(uri)) {
                    out.compress(Bitmap.CompressFormat.JPEG, 95, stream);
                }
                toast("Photo saved to Pictures/ScreenCam");
            } else {
                File file = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), name);
                try (OutputStream stream = new FileOutputStream(file)) {
                    out.compress(Bitmap.CompressFormat.JPEG, 95, stream);
                }
                toast("Photo saved to " + file.getPath());
            }
        } catch (IOException | RuntimeException e) {
            toast("Could not save the photo");
        }
    }

    // ---------- camera ----------

    private void openCamera() {
        handler.removeCallbacks(retry);
        if (phone == null || !phone.texture.isAvailable() || camera != null) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;

        CameraManager manager = (CameraManager) getSystemService(CAMERA_SERVICE);
        int wanted = Prefs.on(prefs, Prefs.FRONT)
                ? CameraCharacteristics.LENS_FACING_FRONT
                : CameraCharacteristics.LENS_FACING_BACK;
        final int mine = ++generation;
        opened = cameraKey();
        try {
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics found = manager.getCameraCharacteristics(id);
                Integer facing = found.get(CameraCharacteristics.LENS_FACING);
                if (facing == null || facing != wanted) continue;

                info = found;
                Integer angle = found.get(CameraCharacteristics.SENSOR_ORIENTATION);
                sensor = angle == null ? 90 : angle;
                Size size = pickSize(found);
                bufferW = size.getWidth();
                bufferH = size.getHeight();

                manager.openCamera(id, new CameraDevice.StateCallback() {
                    @Override
                    public void onOpened(CameraDevice device) {
                        if (mine != generation) {
                            device.close();
                            return;
                        }
                        camera = device;
                        preview(mine);
                    }

                    @Override
                    public void onDisconnected(CameraDevice device) {
                        lost(device, mine);
                    }

                    @Override
                    public void onError(CameraDevice device, int error) {
                        lost(device, mine);
                    }
                }, handler);
                return;
            }
            toast("This phone has no camera on that side");
        } catch (CameraAccessException | SecurityException e) {
            handler.postDelayed(retry, 2000);
        }
    }

    /** Another app took the camera or the screen locked: try again shortly. */
    private void lost(CameraDevice device, int mine) {
        device.close();
        if (mine != generation) return;
        closeCamera();
        handler.postDelayed(retry, 2000);
    }

    private Size pickSize(CameraCharacteristics c) {
        int[][] targets = {{640, 480}, {1280, 720}, {1920, 1080}};
        int[] t = targets[clamp(Prefs.num(prefs, Prefs.QUALITY), 0, 2)];
        int target = t[0] * t[1];
        Size best = new Size(640, 480);
        int diff = Integer.MAX_VALUE;
        for (Size s : c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                .getOutputSizes(SurfaceTexture.class)) {
            int d = Math.abs(s.getWidth() * s.getHeight() - target);
            if (d < diff) {
                diff = d;
                best = s;
            }
        }
        return best;
    }

    @SuppressWarnings("deprecation")
    private void preview(int mine) {
        SurfaceTexture st = phone == null ? null : phone.texture.getSurfaceTexture();
        if (st == null) return;
        st.setDefaultBufferSize(bufferW, bufferH);
        surface = new Surface(st);
        fit();
        try {
            request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(surface);
            camera.createCaptureSession(Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession s) {
                            if (mine != generation) return;
                            session = s;
                            apply();
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession s) {
                            toast("Camera preview failed. Try a lower quality");
                        }
                    }, handler);
        } catch (CameraAccessException | IllegalStateException e) {
            closeCamera();
            handler.postDelayed(retry, 2000);
        }
    }

    /** Sends the current zoom, light, color and frame rate settings to the running camera. */
    private void apply() {
        if (session == null || request == null || info == null) return;
        tune();
        try {
            session.setRepeatingRequest(request.build(), null, handler);
        } catch (CameraAccessException | IllegalStateException | IllegalArgumentException e) {
            closeCamera();
            handler.postDelayed(retry, 2000);
        }
    }

    private static boolean has(int[] list, int value) {
        if (list != null) {
            for (int v : list) if (v == value) return true;
        }
        return false;
    }

    private void tune() {
        boolean smooth = Prefs.on(prefs, Prefs.SMOOTH);

        Range<Integer>[] ranges = info.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        Range<Integer> best = null;
        if (ranges != null) {
            for (Range<Integer> r : ranges) {
                // Smooth: fastest steady rate. Off: at most 30 fps to save battery
                if (!smooth && r.getUpper() > 30) continue;
                if (best == null || r.getUpper() > best.getUpper()
                        || (r.getUpper().equals(best.getUpper()) && r.getLower() > best.getLower())) {
                    best = r;
                }
            }
        }
        if (best != null) request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, best);

        if (has(info.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES),
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)) {
            request.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, smooth
                    ? CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    : CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF);
        }
        if (has(info.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),
                CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO)) {
            request.set(CaptureRequest.CONTROL_AF_MODE,
                    CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
        }

        // Brightness: the slider is -100..100 across the camera's own range
        Range<Integer> ev = info.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
        if (ev != null) {
            int value = Prefs.num(prefs, Prefs.EXPOSURE);
            int limit = value >= 0 ? ev.getUpper() : -ev.getLower();
            request.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    Math.round(value / 100f * limit));
        }

        int[] whites = {CameraMetadata.CONTROL_AWB_MODE_AUTO,
                CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT,
                CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
                CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT,
                CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT};
        int white = whites[clamp(Prefs.num(prefs, Prefs.WHITE), 0, whites.length - 1)];
        if (has(info.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES), white)) {
            request.set(CaptureRequest.CONTROL_AWB_MODE, white);
        }

        Boolean flash = info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
        if (flash != null && flash) {
            request.set(CaptureRequest.FLASH_MODE, Prefs.on(prefs, Prefs.TORCH)
                    ? CameraMetadata.FLASH_MODE_TORCH : CameraMetadata.FLASH_MODE_OFF);
        }

        zoom(Prefs.num(prefs, Prefs.ZOOM) / 100f);
    }

    /** Real camera zoom, so the picture stays sharper than stretching it. */
    private void zoom(float wanted) {
        if (Build.VERSION.SDK_INT >= 30) {
            Range<Float> range = info.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
            if (range != null) {
                request.set(CaptureRequest.CONTROL_ZOOM_RATIO,
                        Math.max(range.getLower(), Math.min(range.getUpper(), wanted)));
                return;
            }
        }
        Float max = info.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
        Rect full = info.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if (max == null || full == null) return;
        float z = Math.max(1, Math.min(max, wanted));
        int w = Math.round(full.width() / z), h = Math.round(full.height() / z);
        int left = (full.width() - w) / 2, top = (full.height() - h) / 2;
        request.set(CaptureRequest.SCALER_CROP_REGION, new Rect(left, top, left + w, top + h));
    }

    private void fit() {
        if (phone != null) {
            phone.fit(bufferW, bufferH, sensor, windows.getDefaultDisplay().getRotation());
        }
    }

    private void closeCamera() {
        generation++;
        handler.removeCallbacks(retry);
        if (session != null) {
            session.close();
            session = null;
        }
        if (camera != null) {
            camera.close();
            camera = null;
        }
        if (surface != null) {
            surface.release();
            surface = null;
        }
        request = null;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
