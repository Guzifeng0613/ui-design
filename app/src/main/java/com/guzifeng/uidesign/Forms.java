package com.guzifeng.uidesign;

import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import static com.guzifeng.uidesign.Design.*;
import static com.guzifeng.uidesign.WirePainter.*;

final class Forms extends Widgets {
    private final Session s;
    Forms(MainActivity host,Session session) { super(host); s=session; }

    private record Preset(String name,int w,int h) {
        @Override public String toString() { return name+"    "+w+" × "+h; }
    }
    private final Preset[] sizes={
            new Preset("手机 · 小屏",360,800), new Preset("手机 · 标准",390,844),
            new Preset("手机 · 大屏",430,932), new Preset("手机 · Android",412,915),
            new Preset("平板 · 4∶3",1024,768), new Preset("平板 · 16∶10",1280,800),
            new Preset("平板 · 11 英寸",1194,834),new Preset("平板 · 大屏",1366,1024),
            new Preset("电脑 · 笔记本",1366,768), new Preset("电脑 · 桌面",1440,900),
            new Preset("电脑 · 高清",1920,1080), new Preset("电脑 · 2K",2560,1440),
            new Preset("浮层 · 居中",320,220), new Preset("滑窗 · 侧栏",320,800),
            new Preset("滑窗 · 底部",390,320)
    };
    void sizeForm(boolean project,Page existing,PageType type) {
        boolean creating=existing==null;
        String label=project?"新建项目":creating?"新建"+type.label:"画布设置";
        String name=project?"":creating?type.label+" "+(s.doc.pages.size()+1):existing.name;
        int w=1280,h=800;
        if (!project) {
            Page ref=creating?s.page():existing;
            w=ref.width; h=ref.height;
            if (creating && type==PageType.DIALOG) { w=Math.min(360,w); h=Math.min(240,h); }
            if (creating && type==PageType.PANEL) w=Math.min(320,w);
        }
        LinearLayout col=column();
        EditText title=input(col,project?"项目名称":"名称",name,80,false);
        if (project) title.setHint("例如  阅读器改版");
        section(col,"画布尺寸  ·  设计像素");
        LinearLayout pair=add(col,row(),FILL,44);
        TextView presets=add(pair,button("常见尺寸  ⌄",()->{}),0,FILL,1); space(pair,8);
        TextView swap=add(pair,button("交换宽高",()->{}),WRAP,FILL);
        LinearLayout fields=add(col,row(),FILL,WRAP);
        EditText width=number(slot(fields),"宽度",w,false),height=number(slot(fields),"高度",h,false);
        swap.setOnClickListener(v->{String a=value(width); width.setText(value(height)); height.setText(a);});
        presets.setOnClickListener(v->{
            List<Preset> all=new ArrayList<>(Arrays.asList(sizes));
            android.graphics.Rect bounds=host.getWindowManager().getCurrentWindowMetrics().getBounds();
            all.add(0,new Preset("当前窗口",bounds.width(),bounds.height()));
            pick("选择尺寸",all.stream().map(Preset::toString).toArray(String[]::new),-1,i->{
                Preset p=all.get(i);
                width.setText(Integer.toString(p.w)); height.setText(Integer.toString(p.h)); presets.setText(p.name);
            });
        });
        space(col,12);
        add(col,paragraph(creating?"预设可直接修改，支持 48–8192 px。":"修改宽高会重新应用每个框的横向和纵向约束。"),FILL,WRAP);
        form(label,col,creating?"创建":"保存",()->{
            int a=dimension(width),b=dimension(height);
            String n=required(title);
            if (project) host.startProject(new Project(n,a,b),true);
            else s.edit(()->{
                if (creating) {
                    Page p=new Page(type,n,a,b);
                    s.doc.pages.add(p); s.switchPage(p.id);
                } else { existing.name=n; existing.width=a; existing.height=b; }
            });
            return true;
        });
    }
    void name() {
        LinearLayout col=column();
        EditText title=input(col,"项目名称",s.doc.name,80,false);
        form("项目设置",col,"保存",()->{
            String n=required(title); s.edit(()->s.doc.name=n); return true;
        });
    }
    void pages(Consumer<Page> onSelect) {
        LinearLayout col=column(); pad(col,18,6);
        LinearLayout actions=add(col,row(),FILL,46);
        AlertDialog dialog=new AlertDialog.Builder(host).setTitle("页面与浮层").setView(scroll(col))
                .setNegativeButton("返回",null).create();
        for (PageType type:PageType.values()) {
            if (actions.getChildCount()>0) space(actions,6);
            add(actions,choice("＋ "+type.label,true,()->{
                dialog.dismiss(); sizeForm(false,null,type);
            }),0,FILL,1);
        }
        for (PageType type:PageType.values()) {
            boolean first=true;
            for (Page p:s.doc.pages) {
                if (p.type!=type) continue;
                if (first) { section(col,type.label); first=false; }
                LinearLayout line=add(col,row(),FILL,52);
                boolean active=p==s.page();
                clickable(line,()->{dialog.dismiss(); onSelect.accept(p);},active?ACCENT:WHITE,9,active?0:BORDER);
                pad(line,12,0);
                add(line,text((s.doc.start.equals(p.id)?"⌂  ":"")+p.name,15,active?BLUE:INK,true),0,FILL,1);
                add(line,text(p.width+" × "+p.height,12,MUTED,false),WRAP,FILL);
                space(col,6);
            }
        }
        dialog.show();
    }
    void details(Box b) {
        LinearLayout col=column();
        EditText label=b==null?null:input(col,b.kind==Kind.NOTE?"标注名称":"显示文字",b.label,256,false);
        if (b!=null && (b.kind==Kind.NAV || b.kind==Kind.TABS))
            add(col,paragraph("用 | 分隔多个选项"),FILL,WRAP);
        Page p=s.page();
        EditText prompt=input(col,"设计提示词",b==null?p.prompt:b.prompt,MAX_TEXT,true);
        prompt.setHint("描述用途、样式和交互要求…");
        EditText hint=b==null || b.kind==Kind.NOTE?null:input(col,"悬停与长按提示",b.hint,MAX_TEXT,true);
        if (hint!=null) hint.setHint("留空时显示设计提示词");
        form(b==null?p.name:b.kind.label,col,"保存",()->{
            s.edit(()->{
                if (b==null) p.prompt=value(prompt);
                else {
                    b.label=value(label); b.prompt=value(prompt);
                    if (hint!=null) b.hint=value(hint);
                }
            });
            return true;
        });
    }
    void geometry(Box b) {
        Page p=s.page(); Rect r=b.at(p);
        LinearLayout col=column(), origin=add(col,row(),FILL,WRAP), size=add(col,row(),FILL,WRAP);
        EditText x=number(slot(origin),"X",r.x(),true), y=number(slot(origin),"Y",r.y(),true);
        EditText w=number(slot(size),"宽度",r.w(),true), h=number(slot(size),"高度",r.h(),true);
        space(col,10); add(col,paragraph("以画布左上角为原点，范围 "+p.width+" × "+p.height+" px"),FILL,WRAP);
        form("位置与尺寸",col,"应用",()->{
            Rect result=new Rect(decimal(x),decimal(y),decimal(w),decimal(h));
            if (result.x()<0 || result.y()<0 || result.w()<1 || result.h()<1 ||
                    result.right()>p.width+.01 || result.bottom()>p.height+.01)
                throw new IllegalArgumentException("请将矩形放在画布内，宽高至少 1 px");
            s.edit(()->b.anchor(result,p)); return true;
        });
    }
    void constraint(Box b,boolean horizontal) {
        String[] options=Arrays.stream(Rule.values()).map(r->r.label(horizontal)).toArray(String[]::new);
        pick(horizontal?"横向布局":"纵向布局",options,(horizontal?b.horizontal:b.vertical).ordinal(),i->{
            Rule rule=Rule.values()[i];
            if ((horizontal?b.horizontal:b.vertical)==rule) return;
            s.edit(()->{
                Rect now=b.at(s.page());
                // Rebase only the changed axis so the other retains its original reference.
                if (horizontal) {
                    b.base=new Rect(now.x(),b.base.y(),now.w(),b.base.h());
                    b.baseW=s.page().width; b.horizontal=rule;
                } else {
                    b.base=new Rect(b.base.x(),now.y(),b.base.w(),now.h());
                    b.baseH=s.page().height; b.vertical=rule;
                }
            });
        });
    }
    void interaction(Box b) {
        String[] labels=Arrays.stream(Action.values()).map(a->a.label).toArray(String[]::new);
        pick("点击动作",labels,b.action.ordinal(),i->{
            Action a=Action.values()[i];
            if (a.targetType==null) s.edit(()->b.bind(a,""));
            else if (a==Action.SLIDE) edge(b.edge,e->destination(b,a,e));
            else destination(b,a,b.edge);
        });
    }
    void edge(Edge current,Consumer<Edge> accept) {
        pick("面板从哪一边滑入",Arrays.stream(Edge.values()).map(e->e.label).toArray(String[]::new),
                current.ordinal(),i->accept.accept(Edge.values()[i]));
    }
    void destination(Box b,Action action,Edge edge) {
        Page origin=s.page();
        List<Page> targets=new ArrayList<>();
        List<String> labels=new ArrayList<>();
        int current=-1;
        String id=b==null?origin.edges.get(edge):b.target;
        for (Page p:s.doc.pages) {
            if (p.type!=action.targetType || p==origin) continue;
            if (p.id.equals(id)) current=labels.size();
            labels.add(p.name+"   ·   "+p.width+" × "+p.height); targets.add(p);
        }
        labels.add("＋ 新建"+action.targetType.label);
        if (b==null) labels.add("解除边缘绑定");
        pick(b==null?edge.label+"向内滑动":"选择"+action.targetType.label,
                labels.toArray(String[]::new),current,i->s.edit(()->{
                    if (i>targets.size()) { origin.edges.remove(edge); return; }
                    Page p=i==targets.size()?s.newTarget(action.targetType,edge):targets.get(i);
                    if (b==null) origin.edges.put(edge,p.id);
                    else { b.bind(action,p.id); b.edge=edge; }
                }));
    }
}
