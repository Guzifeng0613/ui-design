package com.guzifeng.uidesign;

import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.function.Consumer;

import static com.guzifeng.uidesign.Design.*;

/** Native presentation surface. The visible artboard, not Android system navigation, owns the edges. */
final class PreviewCanvas extends View {
    private final Interaction.Preview nav;
    private final WirePainter brush = new WirePainter();
    private final Interaction.Viewport view = new Interaction.Viewport();
    private final Consumer<String> title;
    private final float dp;
    private float x0,y0,px,py,progress=1;
    private int pointer = -1;
    private long openedAt;
    private boolean held, moved;
    private String tooltip = "";
    private final DecelerateInterpolator easing = new DecelerateInterpolator();
    PreviewCanvas(Context context, Project doc, Page page, Consumer<String> setTitle) {
        super(context);
        nav = new Interaction.Preview(doc,page); title=setTitle;
        dp=getResources().getDisplayMetrics().density;
        setBackgroundColor(0xffe9edf3);
        setContentDescription("交互原型");
        setClickable(true);
        refresh(false);
    }
    boolean back() {
        boolean handled=nav.back();
        if (handled) refresh(false);
        return handled;
    }
    private void refresh(boolean animate) {
        tooltip="";
        title.accept(nav.screen.name+(nav.overlay!=null?"  /  "+nav.overlay.name:""));
        view.reset(getWidth(),getHeight(),28*dp,nav.screen);
        progress = animate && nav.overlay!=null && android.animation.ValueAnimator.areAnimatorsEnabled()?0:1;
        openedAt = SystemClock.uptimeMillis();
        invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) { refresh(false); }
    @Override protected void onDraw(Canvas c) {
        if (progress<1) {
            progress=easing.getInterpolation(Math.min(1,(SystemClock.uptimeMillis()-openedAt)/210f));
            if (progress<1) postInvalidateOnAnimation();
        }
        c.save(); c.translate(view.x,view.y); c.scale(view.scale,view.scale);
        Page p=nav.screen;
        c.clipRect(0,0,p.width,p.height);
        brush.render(c,p,p.width,p.height,false,null,null);
        if (nav.overlay!=null) {
            c.drawColor(((int)(progress*85)<<24)|0x142233);
            Rect r=nav.overlayBounds();
            float x=r.x(),y=r.y(), shift=1-progress;
            if (nav.edge!=null) {
                switch (nav.edge) {
                    case LEFT -> x-=r.w()*shift;
                    case RIGHT -> x+=r.w()*shift;
                    case TOP -> y-=r.h()*shift;
                    case BOTTOM -> y+=r.h()*shift;
                }
            } else y+=shift*22;
            c.translate(x,y);
            brush.render(c,nav.overlay,(int)r.w(),(int)r.h(),false,null,null);
        }
        c.restore();
        if (!tooltip.isBlank()) EditorCanvas.bubble(c,brush,tooltip,px,py,dp);
    }

    private Box hit(float x,float y) {
        Page p=nav.screen;
        int w=p.width,h=p.height;
        if (nav.overlay!=null) {
            Rect r=nav.overlayBounds();
            if (!r.has(x,y)) return null;
            x-=r.x(); y-=r.y(); w=(int)r.w(); h=(int)r.h(); p=nav.overlay;
        }
        for (int i=p.boxes.size()-1;i>=0;--i) {
            Box b=p.boxes.get(i);
            if (b.kind!=Kind.NOTE && (b.action!=Action.NONE || !b.tooltip().isBlank()) &&
                    b.at(w,h).has(x,y)) return b;
        }
        return null;
    }
    private String tipAt(float x,float y) {
        Box b=hit(x,y);
        return b==null?"":b.tooltip();
    }
    private final Runnable hold = () -> {
        String text=tipAt(x0,y0);
        if (text.isBlank() || pointer<0) return;
        held=true; tooltip=text; invalidate();
    };
    @Override public boolean onHoverEvent(MotionEvent e) {
        px=e.getX(); py=e.getY();
        tooltip=e.getActionMasked()==MotionEvent.ACTION_HOVER_EXIT?"":tipAt(view.canvasX(px),view.canvasY(py));
        invalidate(); return true;
    }
    @Override protected void onDetachedFromWindow() { removeCallbacks(hold); super.onDetachedFromWindow(); }
    @Override public boolean performClick() { super.performClick(); return true; }
    @Override public boolean onTouchEvent(MotionEvent e) {
        int a=e.getActionMasked();
        if (a==MotionEvent.ACTION_DOWN) {
            removeCallbacks(hold); pointer=-1; tooltip=""; held=false; moved=false; invalidate();
            if (Pencil.palm(e,0,getResources().getDisplayMetrics())) return true;
            px=e.getX(); py=e.getY(); x0=view.canvasX(px); y0=view.canvasY(py);
            if (x0<0 || y0<0 || x0>nav.screen.width || y0>nav.screen.height) return true;
            pointer=e.getPointerId(0);
            postDelayed(hold,500);
        } else if (a==MotionEvent.ACTION_CANCEL || a==MotionEvent.ACTION_POINTER_DOWN ||
                (e.getFlags() & MotionEvent.FLAG_CANCELED)!=0) {
            removeCallbacks(hold); pointer=-1;
        } else if (pointer!=-1 && pointer==e.getPointerId(0)) {
            float dx=e.getX()-px, dy=e.getY()-py;
            if (Math.hypot(dx,dy)>=9*dp) moved=true;
            boolean tap=!moved;
            if (!tap || a==MotionEvent.ACTION_UP) removeCallbacks(hold);
            if (a!=MotionEvent.ACTION_UP) return true;
            pointer=-1;
            if (held) return true;
            Page before=nav.overlay;
            float distance=Math.min(38*dp,Math.min(nav.screen.width,nav.screen.height)*view.scale*.23f);
            if (tap) {
                performClick();
                if (before!=null && !nav.overlayBounds().has(x0,y0)) nav.close();
                else nav.trigger(hit(x0,y0));
            } else if (before!=null) {
                if (Interaction.outward(nav.edge,dx,dy,distance)) nav.close();
            } else {
                float band=Math.min(28*dp/view.scale,Math.min(nav.screen.width,nav.screen.height)*.16f);
                nav.swipe(Interaction.inward(x0,y0,dx,dy,nav.screen.width,nav.screen.height,band,distance));
            }
            refresh(before!=nav.overlay);
        }
        return true;
    }
}
