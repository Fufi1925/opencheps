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
    private final SharedPreferences.OnSharedPreferenceChangeListener privacyListener = (prefs, key) -> {
        if (Prefs.KEY_STREAM_PRIVACY.equals(key)) applyPrivacy();
    };

    private void applyPrivacy() {
        if (Prefs.streamPrivacy(this)) arrowWindow.flags |= WindowManager.LayoutParams.FLAG_SECURE;
        else arrowWindow.flags &= ~WindowManager.LayoutParams.FLAG_SECURE;
        if (arrows.isAttachedToWindow()) wm.updateViewLayout(arrows, arrowWindow);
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
        applyPrivacy();
        Prefs.get(this).registerOnSharedPreferenceChangeListener(privacyListener);
        try { wm.addView(arrows, lp); }
        catch (Exception e) { Log.e(TAG, "addView arrows failed", e); }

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
        try { if (arrows != null) wm.removeView(arrows); } catch (Exception ignored) {}
        if (panel != null) panel.detach();
        instance = null;
        super.onDestroy();
    }

    public static FloatingPanel panel() {
        return instance == null ? null : instance.panel;
    }

    public static void pushArrows(List<ArrowOverlayView.Arrow> a, Rect bounds) {
        if (instance == null) return;
        instance.arrows.setBoardBounds(bounds);
        instance.arrows.setArrows(a);
    }

    public static void setBoardBounds(Rect bounds) {
        if (instance != null) instance.arrows.setBoardBounds(bounds);
    }

    public static void setBoardFrameColor(int color) {
        if (instance != null) instance.arrows.setBoardFrameColor(color);
    }

    public static void clearArrowsOnly() {
        if (instance != null) instance.arrows.clearArrowsOnly();
    }

    public static void clearAll() {
        if (instance != null) instance.arrows.clearAll();
    }
}
