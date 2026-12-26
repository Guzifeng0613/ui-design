package com.guzifeng.uidesign;

import android.app.*;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import static com.guzifeng.uidesign.WirePainter.*;

/** FramePad's shared, density-aware view kit. Native fields retain IME and accessibility support. */
class Widgets {
    static final int FILL=-1, WRAP=-2, MUTED=0xff617084, BORDER=0xffdde3eb, SURFACE=0xfff2f5f9;
    final MainActivity host;
    final float density;
    Widgets(MainActivity activity) {
        host=activity; density=host.getResources().getDisplayMetrics().density;
    }
    int d(float n) { return Math.round(n*density); }
    int size(int n) { return n<=0?n:d(n); }
    LinearLayout linear(int direction) {
        LinearLayout result = new LinearLayout(host);
        result.setOrientation(direction);
        if (direction==LinearLayout.HORIZONTAL) result.setGravity(Gravity.CENTER_VERTICAL);
        return result;
    }
    LinearLayout row() { return linear(LinearLayout.HORIZONTAL); }
    LinearLayout column() { return linear(LinearLayout.VERTICAL); }
    void pad(View v,int x,int y) { v.setPadding(d(x),d(y),d(x),d(y)); }
    <T extends View> T add(LinearLayout parent,T v,int w,int h) { return add(parent,v,w,h,0); }
    <T extends View> T add(LinearLayout parent,T v,int w,int h,float weight) {
        parent.addView(v,new LinearLayout.LayoutParams(size(w),size(h),weight)); return v;
    }
    void space(LinearLayout parent,int n) { add(parent,new Space(host),n,n); }
    void grow(LinearLayout parent) { add(parent,new Space(host),0,0,1); }
    void rule(LinearLayout parent) {
        View line=new View(host); line.setBackgroundColor(BORDER);
        boolean vertical=parent.getOrientation()==LinearLayout.VERTICAL;
        parent.addView(line,new LinearLayout.LayoutParams(vertical?FILL:1,vertical?1:FILL));
    }
    ScrollView scroll(View child) {
        ScrollView scroll=new ScrollView(host);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(child,new ScrollView.LayoutParams(FILL,WRAP));
        return scroll;
    }
    HorizontalScrollView horizontalScroll(View child) {
        HorizontalScrollView scroll=new HorizontalScrollView(host);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(child,new HorizontalScrollView.LayoutParams(WRAP,WRAP));
        return scroll;
    }
    GradientDrawable surface(int color,int radius,int border) {
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color); bg.setCornerRadius(d(radius));
        if (border!=0) bg.setStroke(Math.max(1,d(.8f)),border);
        return bg;
    }
    void clickable(View view,Runnable action,int color,int radius,int border) {
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x303057d5),surface(color,radius,border),
                surface(WHITE,radius,0)));
        view.setFocusable(true); view.setOnClickListener(v->action.run());
    }
    TextView text(String label,int sp,int color,boolean bold) {
        TextView v=new TextView(host);
        v.setText(label); v.setTextSize(sp); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setIncludeFontPadding(false);
        v.setSingleLine(true); v.setEllipsize(TextUtils.TruncateAt.END);
        return v;
    }
    TextView title(String name) { return text(name,17,INK,true); }
    TextView paragraph(String s) {
        TextView t=text(s,13,MUTED,false);
        t.setSingleLine(false); t.setLineSpacing(d(3),1);
        return t;
    }
    TextView button(String label,Runnable action) {
        TextView v=text(label,14,INK,true); v.setGravity(Gravity.CENTER);
        style(v,action,SURFACE,INK,0); return v;
    }
    TextView primary(String label,Runnable action) {
        TextView v=button(label,action); style(v,action,BLUE,WHITE,0); return v;
    }
    void style(TextView v,Runnable work,int bg,int color,int line) {
        v.setTextColor(color); clickable(v,work,bg,9,line); pad(v,12,5);
    }
    TextView choice(String name,boolean selected,Runnable action) {
        TextView v=text(name,13,selected?BLUE:MUTED,true); v.setGravity(Gravity.CENTER);
        clickable(v,action,selected?ACCENT:WHITE,8,selected?0:BORDER);
        pad(v,5,4); return v;
    }
    TextView fieldRow(LinearLayout col,String key,String value,Runnable action) {
        LinearLayout box=add(col,row(),FILL,46);
        clickable(box,action,WHITE,8,BORDER); pad(box,11,0);
        add(box,text(key,13,MUTED,false),WRAP,FILL); space(box,8);
        TextView t=add(box,text(value,13,INK,true),0,FILL,1);
        t.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        space(box,7); add(box,text("›",19,MUTED,false),WRAP,FILL);
        space(col,7); return t;
    }
    void section(LinearLayout parent,String label) {
        space(parent,8); add(parent,text(label,13,MUTED,true),FILL,30); space(parent,3);
    }
    EditText input(LinearLayout parent,String label,String value,int limit,boolean multi) {
        section(parent,label);
        EditText t=new EditText(host);
        t.setTextSize(15); t.setTextColor(INK);
        t.setSingleLine(!multi); t.setText(value);
        t.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        t.setBackground(surface(SURFACE,9,BORDER));
        t.setSelectAllOnFocus(!multi); t.setGravity(Gravity.START | (multi?Gravity.TOP:Gravity.CENTER_VERTICAL));
        t.setContentDescription(label);
        if (multi) { t.setMinLines(3); t.setMaxLines(7); }
        pad(t,12,10);
        add(parent,t,FILL,multi?WRAP:46);
        return t;
    }
    EditText number(LinearLayout cell,String label,Number value,boolean decimal) {
        String s=value.doubleValue()==value.intValue()?Integer.toString(value.intValue()):value.toString();
        EditText t=input(cell,label,s,14,false);
        t.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal?InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
        return t;
    }
    LinearLayout slot(LinearLayout row) {
        if (row.getChildCount()>0) space(row,10);
        return add(row,column(),0,WRAP,1);
    }
    void form(String label, LinearLayout content, String ok, BooleanSupplier save) {
        LinearLayout body=column(); pad(body,22,4);
        add(body,content,FILL,WRAP); space(body,10);
        AlertDialog dialog=new AlertDialog.Builder(host).setTitle(label).setView(scroll(body))
                .setPositiveButton(ok,null).setNegativeButton("取消",null).create();
        dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
            try { if (save.getAsBoolean()) dialog.dismiss(); }
            catch (IllegalArgumentException ex) { host.toast(ex.getMessage()); }
        }));
        dialog.show();
        Window window=dialog.getWindow();
        if (window!=null) window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
    }
    void pick(String title,String[] options,int checked,IntConsumer select) {
        new AlertDialog.Builder(host).setTitle(title).setSingleChoiceItems(options,checked,(dlg,which)->{
            dlg.dismiss(); host.safe(()->select.accept(which));
        }).setNegativeButton("取消",null).show();
    }
    void confirm(String message,Runnable action) {
        new AlertDialog.Builder(host).setMessage(message).setPositiveButton("确定",(dlg,which)->host.safe(action))
                .setNegativeButton("取消",null).show();
    }
    static String value(EditText t) { return t.getText().toString().trim(); }
    static String required(EditText t) {
        String s=value(t);
        if (s.isBlank()) throw new IllegalArgumentException("请填写名称");
        return s;
    }
    static float decimal(EditText t) {
        try {
            float f=Float.parseFloat(value(t));
            if (Float.isFinite(f)) return f;
        } catch (NumberFormatException ignored) { }
        throw new IllegalArgumentException("请填写有效数字");
    }
    static int dimension(EditText t) {
        float v=decimal(t);
        if (v!=Math.floor(v) || v<Design.MIN_SIZE || v>Design.MAX_SIZE)
            throw new IllegalArgumentException("宽高需为 48 到 8192 的整数");
        return (int)v;
    }

    /** Ink-like rail glyphs. Names remain available to TalkBack and in compact windows. */
    final class Tool extends View {
        private final String key, label;
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path=new Path();
        Tool(String glyph,String name,boolean chosen,Runnable action) {
            super(host); key=glyph; label=name; setContentDescription(name);
            setSelected(chosen); clickable(this,action,chosen?ACCENT:WHITE,12,0);
        }
        @Override protected void onDraw(Canvas c) {
            float center=getWidth()*.5f;
            pen.setColor(isSelected()?BLUE:MUTED); pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeJoin(Paint.Join.ROUND); pen.setStrokeCap(Paint.Cap.ROUND); pen.setStrokeWidth(1.75f);
            c.save(); c.translate(center-d(12),getHeight()/2f-d(21)); c.scale(density,density);
            path.rewind();
            switch (key) {
                case "SELECT" -> {
                    path.moveTo(4,2); path.lineTo(20,13); path.lineTo(13,14);
                    path.lineTo(10,21); path.close(); c.drawPath(path,pen);
                }
                case "DRAW" -> {
                    c.drawRoundRect(3,4,21,20,2,2,pen);
                    pen.setStyle(Paint.Style.FILL); c.drawRect(1,2,6,7,pen); c.drawRect(18,17,23,22,pen);
                }
                case "NOTE" -> {
                    path.moveTo(4,4); path.lineTo(20,4); path.lineTo(20,17);
                    path.lineTo(11,17); path.lineTo(6,21); path.lineTo(6,17);
                    path.lineTo(4,17); path.close(); c.drawPath(path,pen);
                    c.drawLine(8,9,16,9,pen); c.drawLine(8,13,13,13,pen);
                }
                case "PAN" -> {
                    c.drawLine(2,12,22,12,pen); c.drawLine(12,2,12,22,pen);
                    for(int i=0;i<4;i++) {
                        c.drawLine(9,5,12,2,pen); c.drawLine(15,5,12,2,pen); c.rotate(90,12,12);
                    }
                }
                case "PAGES" -> {
                    c.drawRoundRect(7,3,21,17,2,2,pen);
                    path.moveTo(3,7); path.lineTo(3,21); path.lineTo(17,21); c.drawPath(path,pen);
                }
                default -> {
                    for(int i=0;i<2;i++) for(int j=0;j<2;j++)
                        c.drawRoundRect(3+i*11,3+j*11,10+i*11,10+j*11,1,1,pen);
                }
            }
            c.restore(); pen.setTextSize(d(12)); pen.setStyle(Paint.Style.FILL);
            c.drawText(label,center-pen.measureText(label)/2,getHeight()/2f+d(19),pen);
        }
    }
}
