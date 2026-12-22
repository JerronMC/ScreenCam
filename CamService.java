package com.ron.screencam;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CameraMetadata;
import android.hardware.camera2.CaptureRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Range;
import android.util.Size;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.Collections;

public class CamService extends AccessibilityService
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    static final String SHOW = "com.ron.screencam.SHOW", HIDE = "com.ron.screencam.HIDE";
    static CamService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retry = this::openCamera;
    private SharedPreferences prefs;
    private WindowManager windows;
    private PhoneView phone;
    private WindowManager.LayoutParams params;

    private CameraDevice camera;
    private CameraCaptureSession session;
    private Surface surface;
    private int generation;
    private int bufferW, bufferH, sensor = 90;

    private float downX, downY;
    private int startX, startY;
    private boolean moved;
    private long lastTap;

    @Override
    protected void onServiceConnected() {
        instance = this;
        prefs = Prefs.get(this);
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        prefs.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && prefs != null) {
            if (SHOW.equals(intent.getAction())) show();
            else if (HIDE.equals(intent.getAction())) hide();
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

    // ---------- window ----------

    private void show() {
        if (phone != null) return;
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            toast("Allow the camera first");
            return;
        }
        goForeground();

        phone = new PhoneView(this);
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
        phone.setOnTouchListener(this::onTouch);

        layout();
        windows.addView(phone, params);

        phone.setScaleX(0.2f);
        phone.setScaleY(0.2f);
        phone.animate().scaleX(1).scaleY(1).setDuration(350).start();
    }

    private void hide() {
        closeCamera();
        if (phone != null) {
            windows.removeView(phone);
            phone = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(
                "cam", "Screen Cam", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
                new Intent(this, CamService.class).setAction(HIDE),
                PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "cam")
                .setSmallIcon(R.drawable.icon)
                .setContentTitle("Screen Cam is on")
                .setContentText("Tap to hide the camera")
                .setContentIntent(stop)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA);
            } else {
                startForeground(1, n);
            }
        } catch (Exception e) {
            toast("Open Screen Cam and tap Show again");
        }
    }

    private void layout() {
        float dp = getResources().getDisplayMetrics().density;
        DisplayMetrics screen = new DisplayMetrics();
        windows.getDefaultDisplay().getRealMetrics(screen);

        phone.style(prefs);
        float z = Prefs.num(prefs, Prefs.Z) / 100f;
        int depth = Math.round(Prefs.num(prefs, Prefs.LENGTH) * dp);
        params.width = Math.min(screen.widthPixels,
                Math.round(Prefs.num(prefs, Prefs.WIDTH) * dp * z) + depth);
        params.height = Math.min(screen.heightPixels,
                Math.round(Prefs.num(prefs, Prefs.HEIGHT) * dp * z) + depth);
        params.x = (screen.widthPixels - params.width) * Prefs.num(prefs, Prefs.X) / 100;
        params.y = (screen.heightPixels - params.height) * Prefs.num(prefs, Prefs.Y) / 100;
        params.alpha = Prefs.num(prefs, Prefs.OPACITY) / 100f;

        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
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
        if (phone == null) return;
        update();
        if (Prefs.FRONT.equals(key) || Prefs.SMOOTH.equals(key)) {
            closeCamera();
            openCamera();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        update();
    }

    private boolean onTouch(View v, MotionEvent e) {
        boolean drag = Prefs.on(prefs, Prefs.DRAG);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getRawX();
                downY = e.getRawY();
                startX = params.x;
                startY = params.y;
                moved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                int slop = ViewConfiguration.get(this).getScaledTouchSlop();
                if (Math.abs(dx) > slop || Math.abs(dy) > slop) moved = true;
                if (drag && moved) {
                    params.x = startX + (int) dx;
                    params.y = startY + (int) dy;
                    windows.updateViewLayout(phone, params);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!moved) {
                    long now = e.getEventTime();
                    if (now - lastTap < 300) {
                        // Double tap flips between front and back
                        prefs.edit().putBoolean(Prefs.FRONT, !Prefs.on(prefs, Prefs.FRONT)).apply();
                        now = 0;
                    }
                    lastTap = now;
                } else if (drag) {
                    dropped();
                }
                return true;
            default:
                return true;
        }
    }

    private void dropped() {
        DisplayMetrics screen = new DisplayMetrics();
        windows.getDefaultDisplay().getRealMetrics(screen);
        int maxX = Math.max(1, screen.widthPixels - params.width);
        int maxY = Math.max(1, screen.heightPixels - params.height);
        int x = Math.max(0, Math.min(maxX, params.x));
        int y = Math.max(0, Math.min(maxY, params.y));
        if (Prefs.on(prefs, Prefs.SNAP)) x = x < maxX / 2 ? 0 : maxX;

        final int targetX = x, targetY = y;
        final PhoneView view = phone;
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        final int fromX = params.x, fromY = params.y;
        a.setDuration(Prefs.on(prefs, Prefs.SMOOTH) ? 250 : 0);
        a.addUpdateListener(anim -> {
            if (phone != view) return;
            float f = (float) anim.getAnimatedValue();
            params.x = fromX + Math.round((targetX - fromX) * f);
            params.y = fromY + Math.round((targetY - fromY) * f);
            windows.updateViewLayout(view, params);
            if (f >= 1f) {
                prefs.edit()
                        .putInt(Prefs.X, Math.round(targetX * 100f / maxX))
                        .putInt(Prefs.Y, Math.round(targetY * 100f / maxY))
                        .apply();
            }
        });
        a.start();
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
        try {
            for (String id : manager.getCameraIdList()) {
                CameraCharacteristics info = manager.getCameraCharacteristics(id);
                Integer facing = info.get(CameraCharacteristics.LENS_FACING);
                if (facing == null || facing != wanted) continue;

                Integer angle = info.get(CameraCharacteristics.SENSOR_ORIENTATION);
                sensor = angle == null ? 90 : angle;
                Size size = pickSize(info);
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
                        preview(info, mine);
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

    private Size pickSize(CameraCharacteristics info) {
        int target = Prefs.on(prefs, Prefs.SMOOTH) ? 1280 * 720 : 640 * 480;
        Size best = new Size(640, 480);
        int diff = Integer.MAX_VALUE;
        for (Size s : info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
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
    private void preview(CameraCharacteristics info, int mine) {
        SurfaceTexture st = phone == null ? null : phone.texture.getSurfaceTexture();
        if (st == null) return;
        st.setDefaultBufferSize(bufferW, bufferH);
        surface = new Surface(st);
        fit();
        try {
            CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(surface);
            tune(request, info);
            camera.createCaptureSession(Collections.singletonList(surface),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession s) {
                            if (mine != generation) return;
                            session = s;
                            try {
                                s.setRepeatingRequest(request.build(), null, handler);
                            } catch (CameraAccessException | IllegalStateException e) {
                                closeCamera();
                                handler.postDelayed(retry, 2000);
                            }
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession s) {
                            toast("Camera preview failed");
                        }
                    }, handler);
        } catch (CameraAccessException | IllegalStateException e) {
            closeCamera();
            handler.postDelayed(retry, 2000);
        }
    }

    private void tune(CaptureRequest.Builder request, CameraCharacteristics info) {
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

        int[] modes = info.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES);
        if (smooth && modes != null) {
            for (int m : modes) {
                if (m == CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON) {
                    request.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, m);
                }
            }
        }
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
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
