package com.guzifeng.uidesign;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import static com.guzifeng.uidesign.Design.*;

/** Lightweight wireframe primitives shared by the live canvas, project covers and native preview. */
final class WirePainter {
    static final int INK = 0xff26364b, LINE = 0xff8695aa, PALE = 0xffedf1f6,
            WHITE = 0xffffffff, BLUE = 0xff3057d5, ACCENT = 0xffe9efff, AMBER = 0xffa75705;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path = new Path();
    private final DashPathEffect dash = new DashPathEffect(new float[]{6,4},0);
    void fill(int color) { paint.setStyle(Paint.Style.FILL); paint.setColor(color); }
    void stroke(int color,float size) {
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(size); paint.setColor(color);
    }
    void round(Canvas c,float x,float y,float w,float h,float radius,int bg,int line) {
        if (bg != 0) { fill(bg); c.drawRoundRect(x,y,x+w,y+h,radius,radius,paint); }
        if (line != 0) { stroke(line,1.4f); c.drawRoundRect(x,y,x+w,y+h,radius,radius,paint); }
    }
    void line(Canvas c,float x,float y,float u,float v,float thickness,int color) {
        stroke(color,thickness); c.drawLine(x,y,u,v,paint);
    }
    void text(Canvas c,String label,float x,float y,float space,float size,int color,boolean bold, boolean center) {
        if (label.isEmpty() || space <= 1 || size < 1) return;
        fill(color); paint.setTextSize(size); paint.setFakeBoldText(bold);
        String s = label;
        if (paint.measureText(s) > space) {
            int n = paint.breakText(s,true,Math.max(0,space-paint.measureText("…")),null);
            if (n>0 && Character.isHighSurrogate(s.charAt(n-1))) --n;
            s = s.substring(0,n)+"…";
        }
        float left = center ? x - paint.measureText(s)/2 : x;
        c.drawText(s,left,y - (paint.ascent()+paint.descent())/2,paint);
        paint.setFakeBoldText(false);
    }
    void render(Canvas c,Page page,int width,int height,boolean edit,Box moving,Rect draft) {
        c.save(); c.clipRect(0,0,width,height); c.drawColor(WHITE);
        for (Box box : page.boxes) {
            if (!edit && (box.kind == Kind.NOTE || box.kind == Kind.HOTSPOT)) continue;
            Rect r = box == moving && draft != null ? draft : box.at(width,height);
            if (c.quickReject(r.x(), r.y(), r.right(), r.bottom())) continue;
            box(c, box.kind, box.label, r);
        }
        c.restore();
    }
    void box(Canvas c,Kind kind,String label,Rect r) {
        float w = r.w(), h = r.h(), x=w/2, y=h/2;
        float units=0;
        for (int i=0;i<label.length();i++) units+=label.charAt(i)<128?.55f:1;
        float fit=Math.max(11,(w-(w<108?8:14))/Math.max(1,units));
        float size = Math.min(fit,Math.min(16,h*.46f));
        c.save(); c.translate(r.x(),r.y()); c.clipRect(0,0,w,h);
        switch (kind) {
            case DIVIDER -> line(c,0,y,w,y,1.5f,LINE);
            case IMAGE -> {
                round(c,0,0,w,h,6,PALE,LINE);
                path.rewind();
                path.moveTo(w*.12f,h*.8f); path.lineTo(w*.38f,h*.4f); path.lineTo(w*.57f,h*.65f);
                path.lineTo(w*.7f,h*.52f); path.lineTo(w*.9f,h*.8f); path.close();
                fill(0xffced8e5); c.drawPath(path,paint);
                c.drawCircle(w*.7f,h*.3f,Math.min(w,h)*.09f,paint);
                text(c,label,x,y,w-8,size,INK,false,true);
            }
            case AVATAR -> {
                float radius = Math.min(x,y);
                fill(PALE); c.drawCircle(x,y,radius,paint);
                fill(LINE); c.drawCircle(x,y-radius*.28f,radius*.29f,paint);
                c.drawOval(x-radius*.55f,y+radius*.12f,x+radius*.55f,y+radius*.62f,paint);
            }
            case BUTTON, LINK, POPUP, DRAWER, RETURN, DISMISS -> {
                boolean primary = kind == Kind.BUTTON || kind == Kind.LINK;
                round(c,0,0,w,h,8,primary ? INK : WHITE,INK);
                text(c,label,x,y,w-(w<108?6:10),size,primary ? WHITE : INK,true,true);
            }
            case FIELD, SEARCH -> {
                round(c,0,0,w,h,kind == Kind.SEARCH ? y : 6,WHITE,LINE);
                if (kind == Kind.SEARCH && w>=108) {
                    stroke(LINE,1.75f); c.drawCircle(20,y-2,6,paint);
                    line(c,24,y+2,30,y+8,1.75f,LINE);
                }
                float l = w<108?3:kind == Kind.SEARCH ? 38 : 12;
                text(c,label,l,y,w-l-4,size,0xff65758b,false,false);
            }
            case CHECK, RADIO, TOGGLE -> {
                if (kind == Kind.CHECK) round(c,2,y-9,18,18,3,WHITE,LINE);
                if (kind == Kind.RADIO) { stroke(LINE,1.5f); c.drawCircle(11,y,9,paint); }
                if (kind == Kind.TOGGLE) {
                    round(c,w-40,y-11,38,22,11,INK,0); fill(WHITE); c.drawCircle(w-13,y,8,paint);
                }
                boolean toggle = kind == Kind.TOGGLE;
                text(c,label,toggle?2:30,y,w-(toggle?48:32),size,INK,false,false);
            }
            case TABS, NAV -> {
                boolean nav = kind == Kind.NAV;
                String[] parts = label.split("[|｜]",-1);
                float step=w/parts.length;
                line(c,0,nav?1:h-1,w,nav?1:h-1,1.4f,0xffccd5e2);
                for (int i=0; i<parts.length; i++) {
                    float left=step*i, center=left+step/2;
                    int color=i==0?INK:LINE;
                    if (nav) round(c,center-8,h*.32f-8,16,16,4,i==0?INK:0,color);
                    else if (i==0) line(c,left,h-2,step,h-2,3,INK);
                    text(c,parts[i].trim(),center,nav?h*.72f:y,step-4,nav?Math.min(size,13):size,color,i==0,true);
                }
            }
            case HEADER -> {
                line(c,0,h-1,w,h-1,1.2f,0xffd4dce7);
                text(c,label,x,y,w-10,Math.min(fit,Math.min(21,h*.46f)),INK,true,true);
            }
            case CARD, ROW -> {
                if (kind == Kind.CARD) round(c,0,0,w,h,10,0xfff5f7fa,0xffcbd5e1);
                else {
                    line(c,0,h-1,w,h-1,1,0xffd4dce7);
                    line(c,w-19,y-6,w-13,y,2,LINE); line(c,w-13,y,w-19,y+6,2,LINE);
                }
                text(c,label,14,y,w-39,size,INK,kind==Kind.CARD,false);
            }
            case HOTSPOT, NOTE -> {
                boolean note = kind==Kind.NOTE;
                paint.setPathEffect(dash);
                round(c,0,0,w,h,4,note?0x4affc348:0x1f3057d5,note?AMBER:BLUE);
                paint.setPathEffect(null);
                text(c,note?"注":"热区",x,y,w-4,Math.min(13,size),note?AMBER:BLUE,true,true);
            }
            case TEXT -> text(c,label,0,y,w,size,INK,false,false);
            case TIP -> {
                round(c,0,0,w,h,8,PALE,0);
                text(c,label,x,y,w-8,size,INK,false,true);
            }
            case BOX -> {
                round(c,0,0,w,h,3,0,LINE);
                text(c,label,x,y,w-8,size,INK,false,true);
            }
        }
        c.restore();
    }
}
