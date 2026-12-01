package com.opencheps.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.opencheps.R;
import com.opencheps.util.Prefs;

import java.util.Locale;
import java.util.function.IntConsumer;

final class HighlightColorSheet {
    private HighlightColorSheet() {}

    static void open(Context context, int color, IntConsumer onSave) {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        if (Prefs.streamPrivacy(context) && dialog.getWindow() != null) {
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(context, 24), dp(context, 22), dp(context, 24), dp(context, 22));
        TextView title = new TextView(context);
        title.setText(R.string.overlay_color_title);
        title.setTextSize(24);
        title.setTextColor(Color.WHITE);
        content.addView(title);

        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        TextView sample = new TextView(context);
        sample.setGravity(Gravity.CENTER);
        sample.setText(R.string.color_preview);
        EditText hex = new EditText(context);
        hex.setSingleLine(true);
        hex.setHint(R.string.color_hex);
        hex.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setFilters(new android.text.InputFilter[]{ new android.text.InputFilter.LengthFilter(7) });

        Runnable update = () -> {
            int chosen = Color.HSVToColor(hsv);
            hex.setText(String.format(Locale.ROOT, "#%06X", chosen & 0xFFFFFF));
            hex.setError(null);
            GradientDrawable swatch = new GradientDrawable();
            swatch.setColor(chosen);
            swatch.setCornerRadius(dp(context, 14));
            sample.setBackground(swatch);
            sample.setTextColor(Color.luminance(chosen) > .4f ? Color.BLACK : Color.WHITE);
        };

        Wheel wheel = new Wheel(context, hsv, update);
        LinearLayout.LayoutParams wheelLayout = new LinearLayout.LayoutParams(
                dp(context, 216), dp(context, 216));
        wheelLayout.gravity = Gravity.CENTER_HORIZONTAL;
        wheelLayout.topMargin = dp(context, 12);
        content.addView(wheel, wheelLayout);

        TextView brightnessLabel = new TextView(context);
        brightnessLabel.setText(R.string.color_brightness);
        content.addView(brightnessLabel);
        SeekBar brightness = new SeekBar(context);
        brightness.setId(View.generateViewId());
        brightnessLabel.setLabelFor(brightness.getId());
        brightness.setMax(100);
        brightness.setProgress(Math.round(hsv[2] * 100));
        brightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                hsv[2] = progress / 100f;
                update.run();
                wheel.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        content.addView(brightness);
        content.addView(sample, new LinearLayout.LayoutParams(-1, dp(context, 42)));
        content.addView(hex, new LinearLayout.LayoutParams(-1, -2));

        Button save = new Button(context);
        save.setAllCaps(false);
        save.setText(R.string.color_apply);
        save.setTextColor(0xFF101012);
        save.setBackgroundTintList(ColorStateList.valueOf(0xFFF4F4F5));
        save.setOnClickListener(v -> {
            String input = hex.getText().toString().trim();
            if (!input.matches("#?[0-9A-Fa-f]{6}")) {
                hex.setError(context.getString(R.string.color_invalid));
                return;
            }
            int chosen = 0xFF000000 | Integer.parseInt(input.replace("#", ""), 16);
            onSave.accept(chosen);
            dialog.dismiss();
        });
        content.addView(save);
        update.run();
        ScrollView scroll = new ScrollView(context);
        scroll.addView(content);
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        dialog.setContentView(scroll);
        dialog.show();
    }

    private static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    private static final class Wheel extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] hsv;
        private final Runnable changed;
        private Shader hues;
        private Shader saturation;
        private float radius;

        Wheel(Context context, float[] hsv, Runnable changed) {
            super(context);
            this.hsv = hsv;
            this.changed = changed;
            // The hex field provides an accessible alternative to the touch wheel.
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            radius = Math.max(1, Math.min(width, height) / 2f - dp(getContext(), 12));
            hues = new SweepGradient(width / 2f, height / 2f, new int[]{
                Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED
            }, null);
            saturation = new RadialGradient(width / 2f, height / 2f, radius,
                    Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(hues);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setShader(saturation);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setShader(null);
            paint.setColor(Color.argb(Math.round(255 * (1 - hsv[2])), 0, 0, 0));
            canvas.drawCircle(cx, cy, radius, paint);

            double radians = Math.toRadians(hsv[0]);
            float x = cx + (float) Math.cos(radians) * hsv[1] * radius;
            float y = cy + (float) Math.sin(radians) * hsv[1] * radius;
            paint.setColor(Color.BLACK);
            canvas.drawCircle(x, y, dp(getContext(), 9), paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, y, dp(getContext(), 7), paint);
            paint.setColor(Color.HSVToColor(hsv));
            canvas.drawCircle(x, y, dp(getContext(), 5), paint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_CANCEL) return true;
            if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_MOVE
                    && action != MotionEvent.ACTION_UP) return false;
            float x = event.getX() - getWidth() / 2f;
            float y = event.getY() - getHeight() / 2f;
            float distance = (float) Math.hypot(x, y);
            if (action == MotionEvent.ACTION_DOWN && distance > radius + dp(getContext(), 12)) return false;
            getParent().requestDisallowInterceptTouchEvent(action != MotionEvent.ACTION_UP);
            hsv[0] = ((float) Math.toDegrees(Math.atan2(y, x)) + 360f) % 360f;
            hsv[1] = Math.min(1, distance / radius);
            changed.run();
            invalidate();
            if (action == MotionEvent.ACTION_UP) performClick();
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
