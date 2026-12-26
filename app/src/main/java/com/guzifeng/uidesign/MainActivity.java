package com.guzifeng.uidesign;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.window.OnBackInvokedDispatcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import static com.guzifeng.uidesign.Design.*;
import static com.guzifeng.uidesign.WirePainter.*;

/** Native-only application. The HTML runtime is a file-export asset, never a WebView. */
public final class MainActivity extends Activity {
    private static final int OPEN=40, SAVE=41;
    private final Pencil pencil=new Pencil(this::pencilTap);
    private Store store;
    private Widgets ui;
    private FrameLayout root;
    private View page;
    private Session session;
    private EditorUi editor;
    private PreviewCanvas presentation;
    private int revision, request;
    private String pendingExport, exportId;
    private boolean portrait;
    private Toast message;
    private String failedId, failedJson;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store=new Store(this); ui=new Widgets(this);
        root=new FrameLayout(this);
        root.setBackgroundColor(WHITE);
        root.setOnApplyWindowInsetsListener((view,insets)->{
            Insets safe=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                    | WindowInsets.Type.ime() | WindowInsets.Type.mandatorySystemGestures());
            view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(root);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        if (state!=null) exportId=state.getString("exportId");
        String id=state==null?null:state.getString("project");
        if (id==null) home();
        else {
            show(loading("正在恢复画布…"));
            int token=++request;
            task(()->store.load(id),doc->{
                if (token!=request) return;
                startProject(doc,false);
                String current=state.getString("current");
                if (doc.page(current)!=null) session.current=current;
                session.snap=state.getBoolean("snap",true);
                session.fingerDraw=state.getBoolean("finger",false); editor.sync();
            },e->{home(); error(e);});
        }
    }
    @Override protected void onResume() { super.onResume(); pencil.attach(this); }
    @Override protected void onPause() {
        pencil.detach(this);
        if (editor!=null) editor.canvas.cancel();
        super.onPause();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return pencil.key(event) || super.dispatchKeyEvent(event);
    }
    private void pencilTap() {
        if (editor!=null && !portrait && presentation==null && hasWindowFocus()) editor.togglePencil();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        if (session!=null) {
            out.putString("project",session.doc.id); out.putString("current",session.current);
            out.putBoolean("snap",session.snap); out.putBoolean("finger",session.fingerDraw);
        }
        out.putString("exportId",exportId); super.onSaveInstanceState(out);
    }
    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (editor!=null) {
            if (presentation==null) {
                if (config.screenWidthDp<750 && editor.panel.getVisibility()==View.VISIBLE)
                    editor.collapse.performClick();
                editor.canvas.cancel();
            }
            show(page);
        } else if (page!=null) home();
    }
    private void show(View view) {
        page=view;
        root.removeAllViews();
        android.graphics.Rect bounds=getWindowManager().getCurrentWindowMetrics().getBounds();
        portrait=bounds.width()<=bounds.height();
        if (portrait) {
            LinearLayout prompt=ui.column(); prompt.setGravity(Gravity.CENTER);
            ui.pad(prompt,26,20); prompt.setBackgroundColor(Widgets.SURFACE);
            ui.add(prompt,ui.text("框绘   /   FramePad",15,BLUE,true),Widgets.WRAP,48);
            ui.add(prompt,ui.text("请将平板横放",26,INK,true),Widgets.WRAP,54);
            ui.add(prompt,ui.paragraph("旋转设备或将窗口拉宽后继续，当前画布会保留。"),Widgets.WRAP,Widgets.WRAP);
            root.addView(prompt);
        } else root.addView(view);
        root.requestApplyInsets();
    }
    private TextView loading(String label) {
        TextView wait=ui.text(label,16,Widgets.MUTED,false); wait.setGravity(Gravity.CENTER); return wait;
    }
    private void back() {
        if (presentation!=null) { if (!presentation.back()) exitPreview(); }
        else if (session!=null) home();
        else finish();
    }
    void home() {
        if (failedJson!=null && session!=null && session.doc.id.equals(failedId)) {
            new AlertDialog.Builder(this).setMessage("自动保存未完成。可重试，或留在画布导出 ZIP 备份。")
                    .setPositiveButton("重试",(d,i)->save()).setNegativeButton("留在画布",null).show();
            return;
        }
        ++revision;
        session=null; editor=null; presentation=null;
        int token=++request;
        show(loading("正在读取本地项目…"));
        task(store::list,entries->{if (request==token) show(new Gallery(this).create(entries));},this::error);
    }
    void openProject(String id) {
        int token=++request;
        task(()->store.load(id),doc->{if(request==token) startProject(doc,false);},this::error);
    }
    void deleteProject(Store.Entry entry) {
        ui.confirm("永久删除本地项目「"+entry.name()+"」？此操作无法撤销。",()->{
            int token=++request;
            task(()->{ store.delete(entry.id()); return true; },ok->{if(request==token) home();},this::error);
        });
    }
    void sample() {
        int token=++request;
        task(()->ProjectCodec.decode(asset("example.json")),doc->{
            if (token==request) { doc.id=id(); startProject(doc,true); }
        },this::error);
    }
    void startProject(Project doc,boolean create) {
        ++request; ++revision;
        presentation=null;
        session=new Session(doc);
        editor=new EditorUi(this,session,getResources().getConfiguration().screenWidthDp);
        session.onChange=()->{
            editor.sync(); save();
        };
        show(editor.root);
        if (create) save();
    }
    private void save() {
        String json=session.json(), key=session.doc.id;
        int ticket=++revision;
        editor.saved.setText("保存中…"); editor.saved.setTextColor(Widgets.MUTED);
        task(()->{ store.save(key,json); return true; },ok->{
            if (key.equals(failedId)) { failedJson=null; failedId=null; }
            if (ticket==revision && editor!=null) {
                editor.saved.setText("已保存");
                editor.saved.setOnClickListener(null);
            }
        },e->{
            if (ticket!=revision && session!=null && session.doc.id.equals(key)) return;
            failedId=key; failedJson=json;
            if (session!=null && key.equals(session.doc.id)) {
                editor.saved.setText("保存失败 · 重试"); editor.saved.setTextColor(0xffba3f40);
                editor.saved.setOnClickListener(v->save());
                toast("自动保存失败，请重试或导出 ZIP");
            } else {
                new AlertDialog.Builder(this).setMessage("上一次保存失败，是否恢复内存中的草稿？")
                        .setPositiveButton("恢复",(dialog,which)->startProject(ProjectCodec.decode(json),true))
                        .setNegativeButton("取消",null).show();
            }
        });
    }
    void preview() {
        editor.canvas.cancel();
        LinearLayout shell=ui.column(); shell.setBackgroundColor(WHITE);
        shell.setMotionEventSplittingEnabled(false);
        LinearLayout top=ui.add(shell,ui.row(),Widgets.FILL,56); ui.pad(top,14,0);
        ui.add(top,ui.button("‹  返回",this::back),Widgets.WRAP,40); ui.space(top,14);
        TextView title=ui.add(top,ui.title("原型预览"),0,Widgets.FILL,1);
        ui.add(top,ui.button("从首页播放",()->previewFromStart(shell,title)),Widgets.WRAP,40);
        ui.space(top,8); ui.add(top,ui.primary("结束预览",this::exitPreview),Widgets.WRAP,40);
        presentation=new PreviewCanvas(this,session.doc,session.page(),title::setText);
        ui.add(shell,presentation,Widgets.FILL,0,1); show(shell);
    }
    private void previewFromStart(LinearLayout shell,TextView title) {
        shell.removeView(presentation);
        presentation=new PreviewCanvas(this,session.doc,session.doc.page(session.doc.start),title::setText);
        ui.add(shell,presentation,Widgets.FILL,0,1);
    }
    private void exitPreview() { presentation=null; show(editor.root); editor.sync(); }
    void help() {
        new AlertDialog.Builder(this).setTitle("画布快捷操作")
                .setMessage("用笔拖出矩形，或选预设后轻点放置。双击笔身切换绘制和选择，笔尾擦除。\n\n"+
                        "选择框后拖动内部移动，拖四角缩放。单指平移，双指缩放。离笔后 1.5 秒内忽略手指，防止误触。\n\n"+
                        "标注工具可在任意位置添加提示词。用选择工具点空白，设置页面提示与边缘手势。\n\n"+
                        "预览时从白色画布的边缘向内滑，反向滑关闭。长按或悬停查看提示。导出的 ZIP 可以重新导入。")
                .setPositiveButton("知道了",null).show();
    }

    void importProject() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/zip","application/x-zip-compressed","application/octet-stream"});
        launch(intent,OPEN);
    }
    void exportProject() {
        pendingExport=session.json(); exportId=session.doc.id;
        String name=session.doc.name.replaceAll("[^\\p{L}\\p{N} _.-]","_");
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(Intent.EXTRA_TITLE,name+".zip");
        launch(intent,SAVE);
    }
    private void launch(Intent intent,int code) {
        try { startActivityForResult(intent,code); }
        catch (ActivityNotFoundException e) { toast("没有可用的系统文件选择器"); }
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if (result!=RESULT_OK || data==null || data.getData()==null) {
            if (code==SAVE) {pendingExport=null; exportId=null;}
            return;
        }
        Uri uri=data.getData();
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) { toast("请选择系统文档"); return; }
        if (code==OPEN) {
            int token=++request;
            task(()->{
                try (InputStream in=getContentResolver().openInputStream(uri)) {
                    if (in==null) throw new IOException("无法读取所选 ZIP");
                    Project doc=Exchange.read(in);
                    doc.id=id();
                    if (doc.name.length()<=75) doc.name+=" · 导入";
                    return doc;
                }
            },doc->{if(request==token) {startProject(doc,true); toast("已作为新项目导入");}},this::error);
        } else if (code==SAVE) {
            String json=pendingExport,key=exportId; pendingExport=null; exportId=null;
            task(()->{
                String content=json!=null?json:ProjectCodec.encode(store.load(key));
                String template=asset("preview.html");
                try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                    if (out==null) throw new IOException("无法写入文件");
                    Exchange.write(out,template,content);
                }
                return true;
            },ok->toast("已导出 ZIP · index.html 和 design.json"),this::error);
        }
    }
    private String asset(String name) throws IOException {
        try (InputStream in=getAssets().open(name)) {
            return new String(Exchange.bounded(in,MAX_BYTES,false),StandardCharsets.UTF_8);
        }
    }
    private <T> void task(Callable<T> work,Consumer<T> done,Consumer<Exception> failed) {
        Store.IO.execute(()->{
            try {
                T result=work.call();
                runOnUiThread(()->{if (!isDestroyed() && !isFinishing()) safe(()->done.accept(result));});
            } catch (Exception e) {
                runOnUiThread(()->{if (!isDestroyed() && !isFinishing()) failed.accept(e);});
            }
        });
    }
    void safe(Runnable work) {
        try { work.run(); }
        catch (IllegalArgumentException e) { if (editor!=null) editor.sync(); error(e); }
    }
    private void error(Exception ex) {
        String detail=ex.getMessage();
        toast("操作未完成 · "+(detail==null?"请检查文件和可用空间":detail));
    }
    void toast(String text) {
        if (message!=null) message.cancel();
        message=Toast.makeText(this,text,Toast.LENGTH_SHORT); message.show();
    }
}
