package com.opencheps.overlay;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import com.opencheps.util.Prefs;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;

import androidx.annotation.Nullable;

import java.util.List;

public class OverlayService extends Service {

    public static final String EXTRA_HIDE_PANEL = "hide_panel";

    private static final String TAG = "OC/Overlay";
    private static OverlayService instance;

    private WindowManager wm;
    private ArrowOverlayView arrows;
    private FloatingPanel panel;
    private WindowManager.LayoutParams arrowWindow;
    private SecureBoardHighlights secureHighlights;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean normalAttached;
    private volatile boolean privateMode;
    private volatile ArrowOverlayView.Arrow move;
    private volatile Rect boardBounds;
    private final Runnable renderSecure = () -> {
        if (instance != this || !privateMode) return;
        try {
            secureHighlights.update(move, boardBounds);
        } catch (RuntimeException error) {
            Log.w(TAG, "Cannot display protected board highlights", error);
            secureHighlights.clear();
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener privacyListener = (prefs, key) -> {
        if (Prefs.KEY_STREAM_PRIVACY.equals(key)) applyPrivacy();
        else scheduleSecureRender();
    };

    private void scheduleSecureRender() {
        if (!privateMode) return;
        main.removeCallbacks(renderSecure);
        main.post(renderSecure);
    }

    private void applyPrivacy() {
        privateMode = Prefs.streamPrivacy(this);
        if (privateMode) {
            if (normalAttached) {
                wm.removeViewImmediate(arrows);
                normalAttached = false;
            }
            scheduleSecureRender();
        } else {
            secureHighlights.clear();
            if (!normalAttached) {
                try {
                    wm.addView(arrows, arrowWindow);
                    normalAttached = true;
                } catch (RuntimeException error) {
                    Log.e(TAG, "addView arrows failed", error);
                }
            }
        }
    }

    @Nullable @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        arrows = new ArrowOverlayView(this);

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android blocks touches through overlay windows above this threshold.
            lp.alpha = getSystemService(android.hardware.input.InputManager.class)
                    .getMaximumObscuringOpacityForTouch();
        }

        arrowWindow = lp;
        secureHighlights = new SecureBoardHighlights(this, wm, lp.alpha);
        applyPrivacy();
        Prefs.get(this).registerOnSharedPreferenceChangeListener(privacyListener);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && !intent.getBooleanExtra(EXTRA_HIDE_PANEL, false) && panel == null) {
            panel = new FloatingPanel(this);
            panel.attach();
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        Prefs.get(this).unregisterOnSharedPreferenceChangeListener(privacyListener);
        main.removeCallbacks(renderSecure);
        secureHighlights.clear();
        if (normalAttached) wm.removeViewImmediate(arrows);
        if (panel != null) panel.detach();
        instance = null;
        super.onDestroy();
    }

    public static FloatingPanel panel() {
        return instance == null ? null : instance.panel;
    }

    public static void pushArrows(List<ArrowOverlayView.Arrow> a, Rect bounds) {
        OverlayService service = instance;
        if (service == null) return;
        service.arrows.setBoardBounds(bounds);
        service.arrows.setArrows(a);
        service.boardBounds = bounds == null ? null : new Rect(bounds);
        service.move = a == null || a.isEmpty() ? null : a.get(0);
        service.scheduleSecureRender();
    }

    public static void setBoardBounds(Rect bounds) {
        if (instance != null) instance.arrows.setBoardBounds(bounds);
    }

    public static void setBoardFrameColor(int color) {
        if (instance != null) instance.arrows.setBoardFrameColor(color);
    }

    public static void clearArrowsOnly() {
        OverlayService service = instance;
        if (service == null) return;
        service.arrows.clearArrowsOnly();
        service.move = null;
        service.scheduleSecureRender();
    }

    public static void clearAll() {
        OverlayService service = instance;
        if (service == null) return;
        service.arrows.clearAll();
        service.move = null;
        service.boardBounds = null;
        service.scheduleSecureRender();
    }
}
