package com.opencheps.overlay;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.TextView;

import com.opencheps.R;
import com.opencheps.util.Side;
import com.opencheps.util.Prefs;

public class FloatingPanel {

    private final Context ctx;
    private final WindowManager wm;
    private View root;
    private WindowManager.LayoutParams lp;
    private TextView statusTv, evalTv, sideWhiteTv, sideBlackTv;
    private ImageButton toggleBtn;
    private boolean paused = false;
    private Side userSide = Side.WHITE;
    private int screenW, screenH;
    private final SharedPreferences.OnSharedPreferenceChangeListener appearanceListener = (prefs, key) -> {
        if (Prefs.KEY_PANEL_WIDTH.equals(key) || Prefs.KEY_PANEL_OPACITY.equals(key)
                || Prefs.KEY_STREAM_PRIVACY.equals(key)) applyAppearance();
    };

    public interface Listener {
        void onPauseToggle(boolean paused);
        void onStop();
        void onRecalibrate();
        void onSideChange(Side newSide);
        void onTurnConfirmed(boolean mine);
    }
    private Listener listener;

    public FloatingPanel(Context ctx) {
        this.ctx = ctx;
        this.wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    public void setListener(Listener l) { this.listener = l; }

    @SuppressLint("ClickableViewAccessibility")
    public void attach() {
        if (root != null) return;
        root = LayoutInflater.from(com.opencheps.util.LocaleText.wrap(ctx)).inflate(R.layout.floating_panel, null);
        statusTv    = root.findViewById(R.id.panelStatus);
        evalTv      = root.findViewById(R.id.panelEval);
        sideWhiteTv = root.findViewById(R.id.sideWhite);
        sideBlackTv = root.findViewById(R.id.sideBlack);
        toggleBtn   = root.findViewById(R.id.panelToggle);
        ImageButton stopBtn  = root.findViewById(R.id.panelStop);
        ImageButton recalBtn = root.findViewById(R.id.panelRecal);

        toggleBtn.setOnClickListener(v -> {
            paused = !paused;
            toggleBtn.setImageResource(paused
                    ? R.drawable.ic_play_clean
                    : R.drawable.ic_pause_clean);
            if (listener != null) listener.onPauseToggle(paused);
        });
        stopBtn.setOnClickListener(v -> {
            if (listener != null) listener.onStop();
        });
        recalBtn.setOnClickListener(v -> {
            if (listener != null) listener.onRecalibrate();
        });
        statusTv.setVisibility(Prefs.get(ctx).getBoolean(Prefs.KEY_STATUS,true)?View.VISIBLE:View.GONE);
        ((View)sideWhiteTv.getParent()).setVisibility(Prefs.get(ctx).getBoolean(Prefs.KEY_SIDE,true)?View.VISIBLE:View.GONE);
        boolean turns=Prefs.get(ctx).getBoolean(Prefs.KEY_TURN_CONTROLS,true);
        root.findViewById(R.id.turnMine).setVisibility(turns?View.VISIBLE:View.GONE);
        root.findViewById(R.id.turnOther).setVisibility(turns?View.VISIBLE:View.GONE);
        if(!turns) ((View)root.findViewById(R.id.turnMine).getParent()).setVisibility(View.GONE);
        root.findViewById(R.id.turnMine).setOnClickListener(v -> { if(listener!=null) listener.onTurnConfirmed(true); });
        root.findViewById(R.id.turnOther).setOnClickListener(v -> { if(listener!=null) listener.onTurnConfirmed(false); });
        sideWhiteTv.setOnClickListener(v -> chooseSide(Side.WHITE));
        sideBlackTv.setOnClickListener(v -> chooseSide(Side.BLACK));

        int type = Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 16;
        lp.y = 80;

        root.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy; int sx, sy; boolean dragging;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX(); dy = e.getRawY();
                        sx = lp.x; sy = lp.y;
                        dragging = false;
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        float dist = (float) Math.hypot(e.getRawX() - dx, e.getRawY() - dy);
                        if (dist > 16) {
                            dragging = true;
                            lp.x = Math.max(0, Math.min(Math.max(0, screenW - root.getWidth()), sx + (int) (e.getRawX() - dx)));
                            lp.y = Math.max(0, Math.min(Math.max(0, screenH - root.getHeight()), sy + (int) (e.getRawY() - dy)));
                            try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
                            return true;
                        }
                        return false;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        return dragging;
                    default:
                        return false;
                }
            }
        });

        applyAppearance();
        try { wm.addView(root, lp); } catch (Exception ignored) {}
        Prefs.get(ctx).registerOnSharedPreferenceChangeListener(appearanceListener);
        renderSideToggle();
    }

    private void applyAppearance() {
        if (root == null || lp == null) return;
        SharedPreferences prefs = Prefs.get(ctx);
        int width = prefs.getInt(Prefs.KEY_PANEL_WIDTH, Prefs.PANEL_WIDTH_DEFAULT);
        int available = screenW > 0 ? screenW : ctx.getResources().getDisplayMetrics().widthPixels;
        lp.width = Math.min(available, Math.round(width * ctx.getResources().getDisplayMetrics().density));
        lp.x = Math.min(lp.x, Math.max(0, available - lp.width));
        if (Prefs.streamPrivacy(ctx)) lp.flags |= WindowManager.LayoutParams.FLAG_SECURE;
        else lp.flags &= ~WindowManager.LayoutParams.FLAG_SECURE;
        root.setAlpha(prefs.getInt(Prefs.KEY_PANEL_OPACITY, Prefs.PANEL_OPACITY_DEFAULT) / 100f);
        if (root.isAttachedToWindow()) wm.updateViewLayout(root, lp);
    }

    private void chooseSide(Side s) {
        if (s == userSide) return;
        userSide = s;
        renderSideToggle();
        if (listener != null) listener.onSideChange(s);
    }

    private void renderSideToggle() {
        if (sideWhiteTv == null || sideBlackTv == null) return;
        sideWhiteTv.post(() -> {
            if (userSide == Side.WHITE) {
                sideWhiteTv.setBackgroundResource(R.drawable.pill_white);
                sideWhiteTv.setTextColor(0xFF09090B);
                sideBlackTv.setBackgroundResource(R.drawable.pill_unselected);
                sideBlackTv.setTextColor(0xFFD4D4D8);
            } else if (userSide == Side.BLACK) {
                sideBlackTv.setBackgroundResource(R.drawable.pill_black);
                sideBlackTv.setTextColor(0xFF09090B);
                sideWhiteTv.setBackgroundResource(R.drawable.pill_unselected);
                sideWhiteTv.setTextColor(0xFFD4D4D8);
            } else {
                sideBlackTv.setBackgroundResource(R.drawable.pill_unselected);
                sideBlackTv.setTextColor(0xFFD4D4D8);
                sideWhiteTv.setBackgroundResource(R.drawable.pill_unselected);
                sideWhiteTv.setTextColor(0xFFD4D4D8);
            }
        });
    }

    public void setUserSide(Side s) {
        userSide = s;
        renderSideToggle();
    }

    public void placeBottomLeft(int screenWidth, int screenHeight) {
        this.screenW = screenWidth;
        this.screenH = screenHeight;
        if (root == null || lp == null) return;
        root.post(() -> {
            int h = root.getHeight();
            if (h <= 0) h = 180;
            lp.x = Math.min(16, Math.max(0, screenWidth - lp.width));
            lp.y = Math.max(40, screenHeight - h - 200);
            try { wm.updateViewLayout(root, lp); } catch (Exception ignored) {}
        });
    }

    public boolean isPaused() { return paused; }

    public void setStatus(String s) {
        if (statusTv != null) statusTv.post(() -> statusTv.setText(com.opencheps.util.LocaleText.status(ctx,s)));
    }

    public void setEval(String s) {
        if (evalTv != null) evalTv.post(() -> { evalTv.setText(s == null ? "" : com.opencheps.util.LocaleText.status(ctx,s)); evalTv.setVisibility(s == null || s.isEmpty() || !Prefs.get(ctx).getBoolean(Prefs.KEY_MOVE_TEXT,true) ? View.GONE : View.VISIBLE); });
    }

    public void detach() {
        Prefs.get(ctx).unregisterOnSharedPreferenceChangeListener(appearanceListener);
        if (root != null) {
            try { wm.removeView(root); } catch (Exception ignored) {}
            root = null;
        }
    }
}
