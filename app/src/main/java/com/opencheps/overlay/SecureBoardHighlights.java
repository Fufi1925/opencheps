package com.opencheps.overlay;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

import com.opencheps.util.Prefs;

/** Small protected windows leave the pieces visible in OpenCheps' screen capture. */
final class SecureBoardHighlights {
    private final Context context;
    private final WindowManager manager;
    private final float opacity;
    private final View[][] edges = new View[2][4];
    private final WindowManager.LayoutParams[][] positions = new WindowManager.LayoutParams[2][4];

    SecureBoardHighlights(Context context, WindowManager manager, float opacity) {
        this.context = context;
        this.manager = manager;
        this.opacity = opacity;
    }

    void update(ArrowOverlayView.Arrow move, Rect board) {
        var prefs = Prefs.get(context);
        if (move == null || board == null || !prefs.getBoolean(Prefs.KEY_SHOW_HIGHLIGHTS, true)) {
            clear();
            return;
        }
        if (prefs.getBoolean(Prefs.KEY_SOURCE, true)) drawSquare(0, move.sx, move.sy, board);
        else clearSquare(0);
        if (prefs.getBoolean(Prefs.KEY_TARGET, true)) drawSquare(1, move.ex, move.ey, board);
        else clearSquare(1);
    }

    private void drawSquare(int square, float cx, float cy, Rect board) {
        float width = board.width() / 8f;
        float height = board.height() / 8f;
        float cell = Math.min(width, height);
        float weight = Prefs.get(context).getInt(Prefs.KEY_HIGHLIGHT_WEIGHT,
                Prefs.HIGHLIGHT_WEIGHT_DEFAULT) / 100f;
        // Keep any capture redaction on the 7% border ignored by DuolingoVision.
        int thickness = Math.max(1, Math.round(cell * .024f * weight));
        int left = (int) Math.ceil(cx - width / 2f) + 1;
        int top = (int) Math.ceil(cy - height / 2f) + 1;
        int right = (int) Math.floor(cx + width / 2f) - 1;
        int bottom = (int) Math.floor(cy + height / 2f) - 1;
        if (right - left <= 2 * thickness || bottom - top <= 2 * thickness) {
            clearSquare(square);
            return;
        }
        int color = Prefs.highlightColor(context);
        place(square, 0, left, top, right - left, thickness, color);
        place(square, 1, left, bottom - thickness, right - left, thickness, color);
        place(square, 2, left, top + thickness, thickness, bottom - top - 2 * thickness, color);
        place(square, 3, right - thickness, top + thickness, thickness, bottom - top - 2 * thickness, color);
    }

    private void place(int square, int edge, int x, int y, int width, int height, int color) {
        View view = edges[square][edge];
        WindowManager.LayoutParams params = positions[square][edge];
        if (view == null) {
            view = new View(context);
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            params = new WindowManager.LayoutParams(width, height,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_SECURE,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.alpha = opacity;
            params.x = x;
            params.y = y;
            view.setBackgroundColor(color);
            manager.addView(view, params);
            edges[square][edge] = view;
            positions[square][edge] = params;
            return;
        }
        view.setBackgroundColor(color);
        if (params.x == x && params.y == y && params.width == width && params.height == height) return;
        params.x = x;
        params.y = y;
        params.width = width;
        params.height = height;
        manager.updateViewLayout(view, params);
    }

    void clear() {
        clearSquare(0);
        clearSquare(1);
    }

    private void clearSquare(int square) {
        for (int edge = 0; edge < 4; edge++) {
            if (edges[square][edge] == null) continue;
            manager.removeViewImmediate(edges[square][edge]);
            edges[square][edge] = null;
            positions[square][edge] = null;
        }
    }
}
