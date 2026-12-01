package com.opencheps.overlay;

import android.content.Context;
import android.content.SharedPreferences;
import com.opencheps.util.Prefs;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import java.util.List;

public class ArrowOverlayView extends View {
    public static class Arrow {
        public final float sx, sy, ex, ey, widthPx;
        public final int color;
        public final String label;
        public Arrow(float sx,float sy,float ex,float ey,int color,float widthPx,String label) {
            this.sx=sx; this.sy=sy; this.ex=ex; this.ey=ey; this.color=color; this.widthPx=widthPx; this.label=label;
        }
    }
    private Arrow best;
    private final SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener appearanceListener =
            (preferences, key) -> postInvalidate();
    private Rect bounds;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public ArrowOverlayView(Context context) {
        super(context);
        prefs = Prefs.get(context);
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        prefs.registerOnSharedPreferenceChangeListener(appearanceListener);
    }
    @Override protected void onDetachedFromWindow() {
        prefs.unregisterOnSharedPreferenceChangeListener(appearanceListener);
        super.onDetachedFromWindow();
    }
    public synchronized void setArrows(List<Arrow> arrows) {
        best = arrows == null || arrows.isEmpty() ? null : arrows.get(0);
        postInvalidate();
    }
    public synchronized void setBoardBounds(Rect r) { bounds=r==null?null:new Rect(r); postInvalidate(); }
    public void setBoardFrameColor(int color) { /* No full-board border in the new design. */ }
    public synchronized void clearArrowsOnly() { best=null; postInvalidate(); }
    public synchronized void clearAll() { best=null; bounds=null; postInvalidate(); }
    private void glow(Canvas c,float x,float y,float w,float h,boolean target) {
        float unit=Math.min(w,h);
        float inset=unit*.022f;
        RectF r=new RectF(x-w/2+inset,y-h/2+inset,x+w/2-inset,y+h/2-inset);
        float radius=unit*.10f;
        paint.setStyle(Paint.Style.STROKE);
        // Keep the bright outline on the cell edge, away from the piece classifier's central crop.
        int rgb = Prefs.highlightColor(getContext()) & 0xFFFFFF;
        float weight = prefs.getInt(Prefs.KEY_HIGHLIGHT_WEIGHT, Prefs.HIGHLIGHT_WEIGHT_DEFAULT) / 100f;
        paint.setColor(rgb | (target ? 0x30000000 : 0x20000000));
        paint.setStrokeWidth(unit * .055f * weight);
        c.drawRoundRect(r,radius,radius,paint);
        paint.setColor(rgb | (target ? 0xC0000000 : 0xA0000000));
        paint.setStrokeWidth(unit * .025f * weight);
        c.drawRoundRect(r,radius,radius,paint);
        paint.setColor(rgb | (target ? 0xFF000000 : 0xDD000000));
        paint.setStrokeWidth(Math.max(1f,unit * .012f * weight));
        c.drawRoundRect(r,radius,radius,paint);
    }
    @Override protected synchronized void onDraw(Canvas c) {
        super.onDraw(c);
        if (best == null || bounds == null || !prefs.getBoolean(Prefs.KEY_SHOW_HIGHLIGHTS, true)) return;
        int[] location=new int[2]; getLocationOnScreen(location);
        c.save(); c.translate(-location[0],-location[1]);
        float w=bounds.width()/8f,h=bounds.height()/8f;
        if(prefs.getBoolean(Prefs.KEY_SOURCE, true)) glow(c,best.sx,best.sy,w,h,false);
        if(prefs.getBoolean(Prefs.KEY_TARGET, true)) glow(c,best.ex,best.ey,w,h,true);
        c.restore();
    }
}
