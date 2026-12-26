package com.guzifeng.uidesign;

import android.graphics.Canvas;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import static com.guzifeng.uidesign.Design.*;
import static com.guzifeng.uidesign.WirePainter.*;

final class Gallery extends Widgets {
    Gallery(MainActivity host) { super(host); }
    View create(List<Store.Entry> entries) {
        int width=host.getResources().getConfiguration().screenWidthDp;
        int gutter=width>1000?42:22;
        LinearLayout root=column(); root.setBackgroundColor(0xfff3f5f9);
        LinearLayout nav=add(root,row(),FILL,76); nav.setBackgroundColor(WHITE); pad(nav,gutter,0);
        ImageView logo=add(nav,new ImageView(host),40,40);
        logo.setImageDrawable(host.getApplicationInfo().loadIcon(host.getPackageManager()));
        logo.setBackground(surface(BLUE,10,0)); logo.setClipToOutline(true); space(nav,12);
        add(nav,text("框绘   FramePad",19,INK,true),0,FILL,1);
        LinearLayout actions=row();
        add(actions,button("导入 ZIP",host::importProject),WRAP,44); space(actions,10);
        add(actions,primary("＋  新建画布",()->new Forms(host,null).sizeForm(true,null,null)),WRAP,44);
        add(nav,horizontalScroll(actions),width<480?148:WRAP,WRAP);
        rule(root);
        LinearLayout body=column(); pad(body,gutter,24);
        add(root,scroll(body),FILL,0,1);
        LinearLayout heading=add(body,row(),FILL,54);
        add(heading,text("本地项目",24,INK,true),WRAP,FILL); space(heading,10);
        add(heading,text(Integer.toString(entries.size()),16,MUTED,false),0,FILL,1);
        if (!entries.isEmpty()) add(heading,choice("  打开交互示例  ",false,host::sample),WRAP,40);
        space(body,12);
        if (entries.isEmpty()) {
            LinearLayout intro=add(body,row(),FILL,264);
            intro.setBackground(surface(WHITE,18,BORDER)); pad(intro,22,22);
            LinearLayout text=add(intro,column(),0,FILL,1); text.setGravity(Gravity.CENTER_VERTICAL);
            add(text,uiLabel("从一张空白画布开始"),FILL,WRAP); space(text,10);
            add(text,paragraph("选择目标屏幕，用笔拖出线框。给框加上提示词和动作，再导出离线原型。"),FILL,WRAP);
            space(text,18);
            add(text,choice("   试用交互示例   →   ",true,host::sample),WRAP,44);
            if (width>640) {
                space(intro,18);
                View sketch=add(intro,new Welcome(),0,FILL,1);
                sketch.setContentDescription("手机与平板线框示意");
            }
            return root;
        }
        int across=Math.max(1,Math.min(5,(width-2*gutter)/284));
        SimpleDateFormat stamp=new SimpleDateFormat("MM/dd  HH:mm",Locale.CHINA);
        for (int i=0;i<entries.size();i+=across) {
            LinearLayout line=add(body,row(),FILL,234); space(body,18);
            for (int j=0;j<across;j++) {
                if (j>0) space(line,16);
                if (i+j>=entries.size()) { grow(line); continue; }
                Store.Entry item=entries.get(i+j);
                LinearLayout tile=add(line,column(),0,FILL,1);
                clickable(tile,()->host.openProject(item.id()),WHITE,14,BORDER);
                pad(tile,12,12); add(tile,new Cover(item.thumbnail()),FILL,0,1); space(tile,9);
                LinearLayout label=add(tile,row(),FILL,42);
                add(label,title(item.name()),0,FILL,1);
                TextView menu=add(label,button("···",()->pick(item.name(),new String[]{"打开","删除本地项目"},-1,n->{
                    if(n==0) host.openProject(item.id()); else host.deleteProject(item);
                })),44,38);
                menu.setContentDescription("管理 "+item.name());
                add(tile,text(item.screens()+" 页  ·  "+item.boxes()+" 个框    "+stamp.format(new Date(item.modified())),
                        12,MUTED,false),FILL,22);
            }
        }
        return root;
    }
    private TextView uiLabel(String s) {
        TextView t=text(s,21,INK,true); t.setSingleLine(false); return t;
    }
    private final class Cover extends View {
        private final Page page;
        private final WirePainter brush=new WirePainter();
        Cover(Page p) { super(host); page=p; setBackground(surface(SURFACE,9,0)); }
        @Override protected void onDraw(Canvas c) {
            if (page==null) return;
            float z=Math.min((getWidth()-d(26))/(float)page.width,(getHeight()-d(20))/(float)page.height);
            c.save(); c.translate((getWidth()-z*page.width)/2,(getHeight()-z*page.height)/2);
            c.scale(z,z); brush.render(c,page,page.width,page.height,false,null,null); c.restore();
        }
    }
    private final class Welcome extends View {
        final WirePainter brush=new WirePainter();
        Welcome() { super(host); setBackground(surface(0xffecf1ff,12,0)); }
        @Override protected void onDraw(Canvas c) {
            float z=Math.min(getWidth()/390f,getHeight()/230f);
            c.save(); c.translate((getWidth()-390*z)/2,(getHeight()-230*z)/2); c.scale(z,z);
            for (int i=14;i<390;i+=16) for (int j=10;j<230;j+=16) {
                brush.fill(0xffccd8ef); c.drawCircle(i,j,1,brush.paint);
            }
            brush.round(c,48,32,249,156,9,WHITE,INK);
            brush.round(c,63,47,63,8,4,INK,0);
            brush.box(c,Kind.IMAGE,"",new Rect(63,70,96,90));
            brush.round(c,175,74,78,9,4,INK,0);
            for(int i=0;i<3;i++) brush.round(c,175,93+12*i,i==2?56:96,5,3,0xffcdd7e7,0);
            brush.round(c,175,140,55,20,4,BLUE,0);
            brush.stroke(BLUE,2); c.drawRect(63,70,159,160,brush.paint);
            brush.fill(BLUE);
            for(int i=0;i<4;i++) {
                float x=(i%2==0?63:159),y=(i<2?70:160);
                c.drawRect(x-3,y-3,x+3,y+3,brush.paint);
            }
            brush.round(c,265,62,81,142,9,WHITE,INK);
            brush.round(c,292,69,26,3,2,INK,0);
            brush.box(c,Kind.IMAGE,"",new Rect(274,82,63,51));
            brush.round(c,274,143,35,6,3,INK,0);
            brush.round(c,274,156,54,4,2,LINE,0);
            brush.round(c,274,176,63,16,4,BLUE,0);
            c.restore();
        }
    }
}
