package com.guzifeng.uidesign;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

import static com.guzifeng.uidesign.Design.*;
import com.guzifeng.uidesign.Interaction.Decision;
import static com.guzifeng.uidesign.WirePainter.*;

/** All geometry stays transient until the active pointer finishes normally. */
final class EditorCanvas extends View {
    interface Listener {
        void selected(Box box);
        void create(Kind kind, Rect r);
        void changed(Runnable operation);
        void status(String info);
    }
    private enum Drag { IDLE, PAN, PINCH, DRAW, MOVE, RESIZE, ERASE }
    private final Session s;
    private final Listener ui;
    private final WirePainter brush = new WirePainter();
    private final Interaction.Viewport view = new Interaction.Viewport();
    private final float dp;
    private Drag drag = Drag.IDLE;
    private int active = -1, second = -1, corner, tool;
    private float x0,y0,lastX,lastY,span;
    private long coolUntil;
    private Rect draft, original;
    private Box subject;
    private String hover = "";
    private float hoverX, hoverY;
    private String fitted = "";
    private int fittedW, fittedH;
    private boolean held;

    EditorCanvas(Context context, Session session, Listener listener) {
        super(context);
        s = session; ui = listener; dp = getResources().getDisplayMetrics().density;
        setFocusable(true); setClickable(true); setContentDescription("设计画布");
        setBackgroundColor(0xffedf0f5);
        setDefaultFocusHighlightEnabled(false);
    }

    void sync() {
        Page p = s.page();
        if (!fitted.equals(p.id) || p.width != fittedW || p.height != fittedH) fit();
        else { status(); invalidate(); }
    }
    void fit() {
        cancel();
        Page p = s.page();
        if (getWidth() <= 0 || getHeight() <= 0) return;
        fitted = p.id; fittedW = p.width; fittedH = p.height;
        view.reset(getWidth(),getHeight(),24*dp,p); status(); invalidate();
    }
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) { fit(); }
    void zoom(float amount) {
        float x = getWidth()/2f, y = getHeight()/2f;
        view.zoom(x,y,x,y,amount); changedViewport();
    }
    private void changedViewport() {
        view.constrain(getWidth(),getHeight(),32*dp,s.page());
        status(); invalidate();
    }
    private void status() {
        String sizes = draft == null ? s.page().width + " × " + s.page().height :
                Math.round(draft.w()) + " × " + Math.round(draft.h());
        ui.status(sizes + "   ·   " + Math.round(view.scale / view.fit * 100) + "%");
    }

    @Override protected void onDraw(Canvas c) {
        Page p = s.page();
        float z = view.scale, x = view.x, y = view.y;
        float right = x+p.width*z, bottom = y+p.height*z;
        Paint paint = brush.paint;
        float step = 20 * dp;
        brush.fill(0xffcbd2de);
        for (float a=x%step; a<getWidth(); a+=step)
            for (float b=y%step; b<getHeight(); b+=step)
                if (a<x || a>right || b<y || b>bottom) c.drawCircle(a,b,.85f*dp,paint);
        brush.round(c,x-dp,y+dp,right-x+2*dp,bottom-y+2*dp,2*dp,0x16001b50,0);
        c.save();
        c.translate(x,y); c.scale(z,z);
        brush.render(c,p,p.width,p.height,true,subject,draft);
        if (drag == Drag.DRAW && draft != null) {
            Kind kind = s.mode == Mode.NOTE ? Kind.NOTE : s.preset;
            brush.box(c,kind,kind==Kind.BOX?"":kind.label,draft);
        }
        c.restore();
        brush.stroke(0xffc6d0df,dp); c.drawRect(x,y,right,bottom,paint);
        if (s.snap && drag == Drag.DRAW) {
            float grid = 8*z;
            while (grid < 12*dp) grid *= 2;
            brush.fill(0x3b3057d5);
            float sx = x+Math.max(0,(float)Math.ceil(-x/grid))*grid;
            float sy = y+Math.max(0,(float)Math.ceil(-y/grid))*grid;
            for (float a=sx;a<Math.min(right,getWidth());a+=grid)
                for(float b=sy;b<Math.min(bottom,getHeight());b+=grid) c.drawCircle(a,b,.8f*dp,paint);
        }
        Box selected = s.box();
        Rect frame = draft != null ? draft : selected == null ? null : selected.at(p);
        if (frame != null) {
            float a=x+frame.x()*z, b=y+frame.y()*z, w=frame.w()*z,h=frame.h()*z;
            int color = drag==Drag.ERASE ? 0xffc9484c : BLUE;
            brush.fill(0x123057d5); c.drawRect(a,b,a+w,b+h,paint);
            brush.stroke(color,1.7f*dp); c.drawRect(a,b,a+w,b+h,paint);
            if (selected != null && !selected.locked && s.mode == Mode.SELECT) {
                for (int i=0;i<4;i++) {
                    float cx = a+((i&1)==0?0:w), cy = b+((i&2)==0?0:h);
                    brush.fill(WHITE); c.drawCircle(cx,cy,4.5f*dp,paint);
                    brush.stroke(BLUE,1.7f*dp); c.drawCircle(cx,cy,4.5f*dp,paint);
                }
            }
        }
        if (!hover.isBlank()) bubble(c,brush,hover,hoverX,hoverY,dp);
    }

    static void bubble(Canvas c,WirePainter brush,String text,float x,float y,float dp) {
        float w=Math.min(308*dp,c.getWidth()-12*dp), h=38*dp;
        float left=clamp(x-w/2,6*dp,c.getWidth()-w-6*dp);
        float top=clamp(y>68*dp?y-58*dp:y+22*dp,6*dp,c.getHeight()-h-6*dp);
        brush.round(c,left,top,w,h,8*dp,INK,0);
        brush.text(c,text.replace('\n',' '),left+12*dp,top+h/2,w-24*dp,13*dp,WHITE,false,false);
    }

    private final Runnable hold = this::showHint;
    private void showHint() {
        if (active == -1 || drag == Drag.PINCH) return;
        Box b = s.page().hit(x0,y0,false);
        if (b == null || b.tooltip().isBlank()) return;
        held = true; draft = null; subject = null;
        hover = b.tooltip(); invalidate();
    }
    @Override public boolean onHoverEvent(MotionEvent e) {
        if (Pencil.pen(e.getToolType(0))) {
            coolUntil = e.getEventTime()+Interaction.COOLDOWN_MS;
            if (active!=-1 && !Pencil.direct(tool)) { cancel(); status(); }
        }
        hoverX=e.getX(); hoverY=e.getY();
        Box b = e.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT ? null :
                s.page().hit(view.canvasX(hoverX),view.canvasY(hoverY),false);
        hover=b==null?"":b.tooltip(); invalidate(); return true;
    }
    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (e.getActionMasked()==MotionEvent.ACTION_SCROLL) {
            view.zoom(e.getX(),e.getY(),e.getX(),e.getY(), (float)Math.pow(1.15,e.getAxisValue(MotionEvent.AXIS_VSCROLL)));
            changedViewport(); return true;
        }
        return super.onGenericMotionEvent(e);
    }

    void cancel() {
        removeCallbacks(hold); active=-1; second=-1; drag=Drag.IDLE;
        subject=null; draft=null; original=null; hover=""; held=false;
        invalidate();
    }
    @Override protected void onDetachedFromWindow() { cancel(); super.onDetachedFromWindow(); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a=e.getActionMasked(), index=e.getActionIndex();
        if (a==MotionEvent.ACTION_CANCEL) { cancel(); status(); return true; }
        if (a==MotionEvent.ACTION_DOWN) cancel();
        int id=e.getPointerId(index), type=e.getToolType(index);
        boolean down = a==MotionEvent.ACTION_DOWN || a==MotionEvent.ACTION_POINTER_DOWN;
        boolean up = a==MotionEvent.ACTION_UP || a==MotionEvent.ACTION_POINTER_UP;
        if (down) {
            Decision decision=Interaction.down(active!=-1,Pencil.direct(tool),second!=-1,held,
                    Pencil.pen(type),type==MotionEvent.TOOL_TYPE_MOUSE,
                    Pencil.palm(e,index,getResources().getDisplayMetrics()),e.getEventTime()<coolUntil,e.getPointerCount());
            if (decision==Decision.IGNORE) return true;
            if (decision==Decision.CANCEL) { cancel(); status(); return true; }
            if (decision==Decision.PINCH) {
                int first=e.findPointerIndex(active);
                if (first<0) { cancel(); return true; }
                removeCallbacks(hold); draft=null; subject=null; drag=Drag.PINCH; second=id;
                pinch(e,first,index,true); return true;
            }
            cancel();
            if (Pencil.pen(type)) coolUntil=e.getEventTime()+Interaction.COOLDOWN_MS;
            tool=type; active=id;
            start(e.getX(index),e.getY(index));
            return true;
        }
        if (active==-1) return true;
        if (up) {
            Decision decision=Interaction.up(id,active,second,(e.getFlags() & MotionEvent.FLAG_CANCELED)!=0);
            if (decision==Decision.IGNORE) return true;
            if (decision==Decision.CANCEL) { cancel(); status(); return true; }
        }
        int i=e.findPointerIndex(active);
        if (i<0 || Pencil.palm(e,i,getResources().getDisplayMetrics())) { cancel(); status(); return true; }
        if (Pencil.pen(tool)) coolUntil=e.getEventTime()+Interaction.COOLDOWN_MS;
        if (drag==Drag.PINCH) {
            int j=e.findPointerIndex(second);
            if (j<0 || Pencil.palm(e,j,getResources().getDisplayMetrics())) cancel();
            else pinch(e,i,j,false);
            return true;
        }
        if (!held) update(e.getX(i),e.getY(i));
        if (up) {
            if (!held) finish();
            cancel(); status(); performClick();
        }
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    private void pinch(MotionEvent e,int i,int j,boolean first) {
        float x=(e.getX(i)+e.getX(j))/2, y=(e.getY(i)+e.getY(j))/2;
        float d=Math.max(12*dp,(float)Math.hypot(e.getX(i)-e.getX(j), e.getY(i)-e.getY(j)));
        if (!first) view.zoom(lastX,lastY,x,y,d/span);
        span=d; lastX=x; lastY=y; changedViewport();
    }

    private void start(float x,float y) {
        lastX=x; lastY=y; hoverX=x; hoverY=y;
        x0=view.canvasX(x); y0=view.canvasY(y);
        boolean finger=!Pencil.direct(tool);
        if (finger && (!s.fingerDraw || s.mode==Mode.PAN || s.mode==Mode.SELECT)) postDelayed(hold,550);
        Page p=s.page();
        if (tool==MotionEvent.TOOL_TYPE_ERASER) {
            drag=Drag.ERASE; subject=p.hit(x0,y0,false);
            if (subject!=null) draft=subject.at(p);
        } else if (s.mode==Mode.PAN || (finger && !s.fingerDraw)) {
            drag=Drag.PAN;
        } else if (s.mode == Mode.SELECT) {
            Box selected=s.box();
            if (selected!=null && !selected.locked) {
                Rect r=selected.at(p);
                float nearest=14*dp;
                for (int i=0;i<4;i++) {
                    float a=(i&1)==0?r.x():r.right(), b=(i&2)==0?r.y():r.bottom();
                    float d=(float)Math.hypot(x0-a,y0-b)*view.scale;
                    if (d<nearest) { nearest=d; corner=i; subject=selected; original=r; drag=Drag.RESIZE; }
                }
                if (drag==Drag.RESIZE) return;
            }
            subject=p.hit(x0,y0,false);
            if (subject!=null) original=subject.at(p);
            drag=Drag.MOVE;
        } else if (x0>=0 && x0<=p.width && y0>=0 && y0<=p.height) {
            drag=Drag.DRAW;
        } else drag=Drag.PAN;
        invalidate();
    }
    private float snap(float n) { return s.snap?Math.round(n/8f)*8f:n; }
    private void update(float x,float y) {
        float dx=view.canvasX(x)-x0, dy=view.canvasY(y)-y0;
        if (Math.hypot(x-hoverX,y-hoverY)>5*dp) removeCallbacks(hold);
        if (drag==Drag.PAN) {
            view.x+=x-lastX; view.y+=y-lastY; lastX=x; lastY=y;
            changedViewport(); return;
        }
        lastX=x; lastY=y;
        if (drag==Drag.ERASE || (subject!=null && subject.locked)) return;
        if (Math.hypot(x-hoverX,y-hoverY)<2*dp && draft==null) return;
        Page p = s.page();
        float endX=clamp(snap(x0+dx),0,p.width), endY=clamp(snap(y0+dy),0,p.height);
        switch (drag) {
            case DRAW -> draft=Rect.corners(clamp(snap(x0),0,p.width),clamp(snap(y0),0,p.height),endX,endY);
            case MOVE -> {
                if (subject!=null) draft=original.moved(snap(original.x()+dx)-original.x(),
                        snap(original.y()+dy)-original.y(),p.width,p.height);
            }
            case RESIZE -> draft=Rect.corners((corner&1)==0?original.right():original.x(),
                    (corner&2)==0?original.bottom():original.y(),endX,endY);
            default -> { }
        }
        status(); invalidate();
    }
    private void finish() {
        Rect r=draft;
        Box b=subject;
        boolean valid=r!=null && r.w()>=1 && r.h()>=1;
        switch (drag) {
            case DRAW -> {
                Kind k=s.mode==Mode.NOTE?Kind.NOTE:s.preset;
                if (!valid && Math.hypot(lastX-hoverX,lastY-hoverY)<4*dp) {
                    if (k==Kind.BOX) {
                        Box hit=s.page().hit(x0,y0,false);
                        if (hit!=null) { ui.selected(hit); return; }
                    }
                    float w=Math.min(k.width,s.page().width), h=Math.min(k.height,s.page().height);
                    r=new Rect(clamp(snap(x0-w/2),0,s.page().width-w),
                            clamp(snap(y0-h/2),0,s.page().height-h),w,h);
                } else if (!valid) return;
                ui.create(k,r);
            }
            case MOVE, RESIZE -> {
                ui.selected(b);
                if (b!=null && !b.locked && valid && !r.equals(original)) {
                    Rect result = r;
                    ui.changed(() -> s.edit(() -> b.anchor(result,s.page())));
                }
            }
            case ERASE -> { if (b!=null && !b.locked) ui.changed(() -> s.remove(b)); }
            default -> { }
        }
    }
}
