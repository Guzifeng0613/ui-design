package com.guzifeng.uidesign;

import android.graphics.Canvas;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import static com.guzifeng.uidesign.Design.*;
import static com.guzifeng.uidesign.WirePainter.*;

final class EditorUi extends Widgets implements EditorCanvas.Listener {
    final Session s;
    final Forms forms;
    final LinearLayout root, rail, panel;
    final EditorCanvas canvas;
    final TextView project, pageTitle, stat, saved, undo, redo, pen, snap, collapse;
    private int tab;
    private boolean hidden;
    private ScrollView content;
    private String panelKey="";
    private final WirePainter painter=new WirePainter();
    EditorUi(MainActivity host,Session session,int widthDp) {
        super(host);
        s=session; forms=new Forms(host,s);
        root=column(); root.setBackgroundColor(WHITE);
        // Route additional pointers to the original surface even if a palm lands over a tool.
        root.setMotionEventSplittingEnabled(false);
        LinearLayout top=add(root,row(),FILL,60); pad(top,12,0);
        add(top,button("‹  项目",host::home),WRAP,42); space(top,14);
        project=add(top,title(s.doc.name),0,FILL,1);
        project.setOnClickListener(v->forms.name());
        saved=add(top,text("",12,MUTED,false),WRAP,FILL);
        if (widthDp<910) saved.setVisibility(View.GONE);
        space(top,10);
        LinearLayout tools=row();
        undo=add(tools,button("撤销",()->host.safe(s::undo)),WRAP,42); space(tools,6);
        redo=add(tools,button("重做",()->host.safe(s::redo)),WRAP,42); space(tools,10);
        add(tools,button("▷  预览",host::preview),WRAP,42); space(tools,6);
        add(tools,primary("导出 ZIP",host::exportProject),WRAP,42);
        add(top,horizontalScroll(tools),widthDp<560?190:WRAP,FILL);
        rule(root);
        LinearLayout body=add(root,row(),FILL,0,1);
        body.setMotionEventSplittingEnabled(false);
        rail=column(); pad(rail,6,8);
        add(body,scroll(rail),72,FILL); rule(body);
        LinearLayout stage=add(body,column(),0,FILL,1);
        stage.setMotionEventSplittingEnabled(false);
        LinearLayout ribbon=add(stage,row(),FILL,46); pad(ribbon,12,0);
        pageTitle=add(ribbon,text("",14,INK,true),0,FILL,1);
        pageTitle.setOnClickListener(v->pages());
        stat=add(ribbon,text("",12,MUTED,false),WRAP,FILL); space(ribbon,10);
        collapse=add(ribbon,choice("收起",false,this::togglePanel),54,34);
        canvas=add(stage,new EditorCanvas(host,s,this),FILL,0,1);
        LinearLayout bottom=row(); pad(bottom,10,5);
        add(bottom,button("−",()->canvas.zoom(.8f)),44,40); space(bottom,5);
        add(bottom,button("适配",canvas::fit),64,40); space(bottom,5);
        add(bottom,button("＋",()->canvas.zoom(1.25f)),44,40); space(bottom,10);
        snap=add(bottom,button("",()->{s.snap=!s.snap; sync();}),WRAP,40);
        space(bottom,6);
        pen=add(bottom,button("",()->{
            s.fingerDraw=!s.fingerDraw; canvas.cancel(); sync();
            host.toast(s.fingerDraw?"单指可绘图和选择，双指缩放":"手指平移缩放，手写笔编辑");
        }),WRAP,40);
        add(stage,horizontalScroll(bottom),FILL,50);
        rule(body);
        panel=add(body,column(),widthDp>=1080?284:246,FILL);
        hidden=widthDp<750;
        updateVisibility();
        saved.setText("已保存"); sync();
    }
    private void updateVisibility() {
        panel.setVisibility(hidden?View.GONE:View.VISIBLE);
        collapse.setText(hidden?"面板":"收起");
    }
    private void togglePanel() { hidden=!hidden; updateVisibility(); }
    private void open(int t) { tab=t; hidden=false; updateVisibility(); panel(); }
    void pages() { forms.pages(this::switchTo); }
    private void switchTo(Page page) { canvas.cancel(); s.switchPage(page.id); tab=1; sync(); }
    void togglePencil() { choose(s.mode==Mode.SELECT?Mode.DRAW:Mode.SELECT); }
    private void choose(Mode m) {
        canvas.cancel(); s.mode=m;
        if (m==Mode.DRAW) tab=0;
        if (m==Mode.SELECT) tab=1;
        sync();
    }
    void sync() {
        project.setText(s.doc.name);
        String mode=switch(s.mode) {
            case DRAW -> s.preset.label;
            case NOTE -> "位置标注";
            case SELECT -> "选择";
            case PAN -> "平移";
        };
        pageTitle.setText(s.page().name+"  ⌄    /    "+mode);
        undo.setEnabled(s.canUndo()); undo.setAlpha(s.canUndo()?1:.35f);
        redo.setEnabled(s.canRedo()); redo.setAlpha(s.canRedo()?1:.35f);
        snap.setText(s.snap?"吸附 8 px":"自由定位"); snap.setTextColor(s.snap?BLUE:MUTED);
        pen.setText(s.fingerDraw?"手指绘图":"仅笔编辑"); pen.setTextColor(s.fingerDraw?AMBER:BLUE);
        rail.removeAllViews();
        add(rail,new Tool("PAGES","页面",false,this::pages),FILL,62);
        space(rail,6); rule(rail); space(rail,6);
        for (Mode m:new Mode[]{Mode.SELECT,Mode.DRAW,Mode.NOTE,Mode.PAN}) {
            String label=switch(m){case DRAW->"画框";case SELECT->"选择";case NOTE->"标注";case PAN->"平移";};
            add(rail,new Tool(m.name(),label,s.mode==m,()->{
                if (m==Mode.DRAW) s.preset=Kind.BOX;
                choose(m);
            }),FILL,62); space(rail,4);
        }
        rule(rail); space(rail,4);
        add(rail,new Tool("KIT","组件",false,()->open(0)),FILL,62);
        add(rail,choice("帮助",false,host::help),FILL,42);
        canvas.sync(); panel();
    }
    @Override public void status(String info) { if (!info.contentEquals(stat.getText())) stat.setText(info); }
    @Override public void selected(Box b) {
        s.selected=b==null?"":b.id; tab=1; panel(); canvas.invalidate();
    }
    @Override public void create(Kind k,Rect r) {
        host.safe(()->{
            Box b=new Box(k,r,s.page());
            tab=1; s.add(b);
            if (k==Kind.NOTE || k==Kind.TIP || k==Kind.TEXT) forms.details(b);
        });
    }
    @Override public void changed(Runnable operation) { host.safe(operation); }

    private void panel() {
        String key=tab+"-"+s.current+"-"+(tab==1?s.selected:"");
        int top=key.equals(panelKey) && content!=null?content.getScrollY():0;
        panelKey=key; panel.removeAllViews();
        LinearLayout head=add(panel,row(),FILL,54); pad(head,10,7);
        String[] tabs={"组件","属性","图层"};
        for (int i=0;i<tabs.length;i++) {
            int item=i;
            if (i>0) space(head,6);
            add(head,choice(tabs[i],tab==i,()->open(item)),0,FILL,1);
        }
        rule(panel);
        LinearLayout body=column(); pad(body,13,8);
        content=add(panel,scroll(body),FILL,0,1);
        if (tab==0) library(body);
        else if (tab==2) layers(body);
        else if (s.box()==null) pageProperties(body);
        else properties(body,s.box());
        space(body,16);
        if (top>0) {
            ScrollView target=content; target.post(()->target.scrollTo(0,top));
        }
    }
    private void library(LinearLayout body) {
        add(body,paragraph("选组件后轻点放置，或拖出自定尺寸。双击笔身切换选择与绘制。"),FILL,WRAP);
        group(body,"基础",Kind.BOX,Kind.TEXT,Kind.IMAGE,Kind.BUTTON,Kind.CARD,Kind.DIVIDER);
        group(body,"原型交互",Kind.LINK,Kind.POPUP,Kind.DRAWER,Kind.TIP,Kind.RETURN,Kind.DISMISS,Kind.HOTSPOT,Kind.NOTE);
        group(body,"输入与选项",Kind.FIELD,Kind.SEARCH,Kind.CHECK,Kind.RADIO,Kind.TOGGLE,Kind.AVATAR);
        group(body,"导航与列表",Kind.HEADER,Kind.TABS,Kind.ROW,Kind.NAV);
    }
    private void group(LinearLayout parent,String name,Kind... kinds) {
        section(parent,name);
        LinearLayout line=null;
        for(int i=0;i<kinds.length;i++) {
            Kind k=kinds[i];
            if (i%2==0) { line=add(parent,row(),FILL,72); space(parent,7); }
            else space(line,7);
            boolean active=k==Kind.NOTE?s.mode==Mode.NOTE:s.mode==Mode.DRAW && k==s.preset;
            LinearLayout tile=add(line,column(),0,FILL,1);
            clickable(tile,()->{
                if (k==Kind.NOTE) { choose(Mode.NOTE); open(0); }
                else { s.preset=k; choose(Mode.DRAW); }
            },active?ACCENT:WHITE,9,active?BLUE:BORDER);
            tile.setContentDescription(k.label);
            add(tile,new View(host){
                @Override protected void onDraw(Canvas c) {
                    float z=Math.min((getWidth()-d(20))/(float)k.width,d(28)/(float)k.height);
                    c.save(); c.translate((getWidth()-k.width*z)/2,(getHeight()-k.height*z)/2+d(2));
                    c.scale(z,z);
                    painter.box(c,k,k==Kind.TEXT?"Aa":k==Kind.NAV||k==Kind.TABS?"A | B | C":k.label,
                            new Rect(0,0,k.width,k.height)); c.restore();
                }
            },FILL,43);
            TextView t=add(tile,text(k.label,12,active?BLUE:INK,false),FILL,24); t.setGravity(Gravity.CENTER);
        }
    }
    private void layers(LinearLayout body) {
        Page p=s.page();
        add(body,button("画布属性  ·  "+p.name,()->selected(null)),FILL,45);
        section(body,p.boxes.size()+" 个图层  ·  从上到下");
        for(int i=p.boxes.size()-1; i>=0; i--) {
            Box b=p.boxes.get(i);
            LinearLayout entry=add(body,row(),FILL,50);
            clickable(entry,()->{
                s.mode=Mode.SELECT; s.selected=b.id; tab=1; sync();
            },s.box()==b?ACCENT:WHITE,8,BORDER); pad(entry,10,0);
            add(entry,text(b.title(),14,INK,true),0,FILL,1);
            add(entry,text(b.locked?"锁定":b.kind.label,12,MUTED,false),WRAP,FILL);
            space(body,6);
        }
    }
    private void pageProperties(LinearLayout col) {
        Page p=s.page();
        section(col,p.type.label+"  ·  "+(p.id.equals(s.doc.start)?"项目首页":p.name));
        fieldRow(col,"画布",p.width+" × "+p.height,()->forms.sizeForm(false,p,p.type));
        fieldRow(col,"页面提示词",p.prompt.isBlank()?"添加":p.prompt,()->forms.details(null));
        add(col,button("管理页面与浮层",this::pages),FILL,44);
        if (p.type==PageType.SCREEN) {
            section(col,"从画布边缘向内滑动");
            for (Edge e:Edge.values()) {
                Page target=s.doc.page(p.edges.get(e));
                fieldRow(col,e.label,target==null?"未绑定":target.name,()->forms.destination(null,Action.SLIDE,e));
            }
            if (!p.id.equals(s.doc.start)) add(col,button("设为项目首页",()->host.safe(()->s.edit(()->s.doc.start=p.id))),FILL,44);
        }
        if (!p.id.equals(s.doc.start)) {
            space(col,10);
            TextView del=add(col,button("删除"+p.type.label,()->forms.confirm("删除「"+p.name+"」并清除指向它的动作？",()->s.edit(()->{
                s.doc.remove(p); s.switchPage(s.doc.start);
            }))),FILL,44);
            del.setTextColor(0xffb33c41);
        }
    }
    private void pair(LinearLayout body,String a,Runnable first,String b,Runnable second) {
        LinearLayout pair=add(body,row(),FILL,42);
        add(pair,choice(a,false,()->host.safe(first)),0,FILL,1); space(pair,7);
        add(pair,choice(b,false,()->host.safe(second)),0,FILL,1); space(body,7);
    }
    private void properties(LinearLayout col,Box b) {
        Page page=s.page();
        boolean note=b.kind==Kind.NOTE;
        add(col,button("‹  画布属性  /  "+page.name,()->selected(null)),FILL,40);
        section(col,b.kind.label+"  ·  "+b.id.substring(0,Math.min(7,b.id.length())));
        fieldRow(col,note?"标注":"文字与提示",b.title(),()->forms.details(b));
        if (!b.prompt.isBlank()) {
            TextView prompt=add(col,paragraph(b.prompt),FILL,WRAP);
            prompt.setMaxLines(3); prompt.setOnClickListener(v->forms.details(b)); space(col,6);
        }
        pair(col,b.locked?"解除锁定":"锁定",()->s.edit(()->b.locked=!b.locked),"复制",()->s.edit(()->{
            Box copy=b.duplicate(page); page.boxes.add(copy); s.selected=copy.id;
        }));
        if (!b.locked) {
            pair(col,"置顶",()->s.edit(()->{page.boxes.remove(b); page.boxes.add(b);}),
                    "置底",()->s.edit(()->{page.boxes.remove(b); page.boxes.add(0,b);}));
            pair(col,"移动 / 缩放",()->choose(Mode.SELECT),"删除",()->s.remove(b));
        }
        if (!note) {
            section(col,"原型交互");
            fieldRow(col,"点击",b.action.label,()->forms.interaction(b));
            if (b.action.targetType!=null) {
                Page dest=s.doc.page(b.target);
                fieldRow(col,"目标",dest.name,()->forms.destination(b,b.action,b.edge));
                if (b.action==Action.SLIDE) fieldRow(col,"从哪滑入",b.edge.label,
                        ()->forms.edge(b.edge,e->s.edit(()->s.changeEdge(b,e))));
                add(col,button("编辑目标  →",()->switchTo(dest)),FILL,42); space(col,5);
            }
        }
        section(col,"动态布局");
        Rect r=b.at(page);
        String geometry=String.format(Locale.ROOT,"%.0f, %.0f   %.0f × %.0f",r.x(),r.y(),r.w(),r.h());
        if (!b.locked) {
            fieldRow(col,"位置",geometry,()->forms.geometry(b));
            fieldRow(col,"横向",b.horizontal.label(true),()->forms.constraint(b,true));
            fieldRow(col,"纵向",b.vertical.label(false),()->forms.constraint(b,false));
        } else add(col,paragraph("位置已锁定  ·  "+geometry),FILL,WRAP);
    }
}
