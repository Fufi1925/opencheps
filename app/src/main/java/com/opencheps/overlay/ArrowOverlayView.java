package com.opencheps.overlay;

import android.content.Context;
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
    private final boolean showSource,showTarget;
    private Rect bounds;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public ArrowOverlayView(Context context) { super(context); showSource=com.opencheps.util.Prefs.get(context).getBoolean(com.opencheps.util.Prefs.KEY_SOURCE,true); showTarget=com.opencheps.util.Prefs.get(context).getBoolean(com.opencheps.util.Prefs.KEY_TARGET,true); }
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
        paint.setColor(target?0x3034FF81:0x2034FF81);
        paint.setStrokeWidth(unit*.055f);
        c.drawRoundRect(r,radius,radius,paint);
        paint.setColor(target?0xC050FF94:0xA050FF94);
        paint.setStrokeWidth(unit*.025f);
        c.drawRoundRect(r,radius,radius,paint);
        paint.setColor(target?0xFF9AFFB8:0xDD73F6A2);
        paint.setStrokeWidth(Math.max(1f,unit*.012f));
        c.drawRoundRect(r,radius,radius,paint);
    }
    @Override protected synchronized void onDraw(Canvas c) {
        super.onDraw(c);
        if(best==null || bounds==null) return;
        int[] location=new int[2]; getLocationOnScreen(location);
        c.save(); c.translate(-location[0],-location[1]);
        float w=bounds.width()/8f,h=bounds.height()/8f;
        if(showSource) glow(c,best.sx,best.sy,w,h,false);
        if(showTarget) glow(c,best.ex,best.ey,w,h,true);
        c.restore();
    }
}
