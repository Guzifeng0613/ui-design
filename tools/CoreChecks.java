package com.guzifeng.uidesign;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static com.guzifeng.uidesign.Design.*;

public final class CoreChecks {
    static int checks;
    interface Operation { void run() throws Exception; }
    static void expect(boolean ok,String reason) {
        checks++;
        if (!ok) throw new AssertionError(reason);
    }
    static void near(float a,float b) { expect(Math.abs(a-b)<.01,a+" vs "+b); }
    static void rejects(Operation op,String reason) throws Exception {
        boolean rejected=false;
        try { op.run(); } catch (IllegalArgumentException | IOException e) { rejected=true; }
        expect(rejected,reason);
    }
    static void axes() {
        Rect drawn=Rect.corners(70,95,10,45);
        expect(drawn.equals(new Rect(10,45,60,50)),"reverse stroke");
        expect(drawn.moved(100,-80,160,160).equals(new Rect(100,0,60,50)),"clamp movement");
        expect(Rule.SCALE.resolve(10,20,100,200).equals(new Span(20,40)),"proportional");
        expect(Rule.END.resolve(10,20,100,200).equals(new Span(110,20)),"end");
        expect(Rule.START.resolve(10,20,100,200).equals(new Span(10,20)),"start");
        expect(Rule.CENTER.resolve(10,20,100,200).equals(new Span(60,20)),"center");
        expect(Rule.STRETCH.resolve(10,20,100,200).equals(new Span(10,120)),"stretch");
        var random=new Random(2026);
        for (Rule r: Rule.values()) for (int i=0;i<1000;i++) {
            int w=48+random.nextInt(8145),next=48+random.nextInt(8145);
            int x=random.nextInt(w),size=1+random.nextInt(w-x);
            Span result=r.resolve(x,size,w,next);
            expect(result.pos()>=0 && result.size()>=1 && result.pos()+result.size()<=next+.01,"bounds "+r);
        }
        var vp=new Interaction.Viewport();
        Page page=new Page(PageType.SCREEN,"画布",1440,900);
        vp.reset(1200,800,24,page);
        float x=vp.canvasX(510),y=vp.canvasY(405);
        vp.zoom(510,405,730,278,1.6f);
        near(x,vp.canvasX(730)); near(y,vp.canvasY(278));
        vp.zoom(730,278,510,405,1/1.6f);
        near(x,vp.canvasX(510)); near(y,vp.canvasY(405));
    }
    static void gestures(Project p) {
        expect(Interaction.isPalm(7,0,0),"OEM palm");
        expect(Interaction.isPalm(1,100,254),"10 mm palm");
        expect(!Interaction.isPalm(1,65,254),"6.5 mm fingertip");
        expect(!Interaction.isPalm(1,0,254),"unknown diameter");
        var ignore=Interaction.Decision.IGNORE;
        var cancel=Interaction.Decision.CANCEL;
        var start=Interaction.Decision.START;
        expect(Interaction.down(false,false,false,false,false,false,false,false,1)==start,"one finger");
        expect(Interaction.down(false,false,false,false,false,false,false,true,1)==ignore,"cooldown");
        expect(Interaction.down(true,true,false,false,false,false,true,true,2)==ignore,"palm during pen");
        expect(Interaction.down(true,true,false,false,false,false,false,false,2)==ignore,"finger during pen");
        expect(Interaction.down(true,false,false,false,false,false,true,false,2)==cancel,"palm during finger draw");
        expect(Interaction.down(true,false,false,false,false,false,false,false,2)==Interaction.Decision.PINCH,"two fingers");
        expect(Interaction.down(true,false,true,false,false,false,false,false,3)==ignore,"extra finger");
        expect(Interaction.down(true,false,true,false,true,false,false,true,3)==start,"pen takes over");
        expect(Interaction.down(false,false,false,false,false,true,false,true,1)==start,"mouse");
        expect(Interaction.up(32,12,-1,true)==ignore,"unrelated canceled pointer");
        expect(Interaction.up(12,12,32,false)==cancel,"pinch first released");
        expect(Interaction.up(32,12,32,false)==cancel,"pinch second released");
        expect(Interaction.up(12,12,-1,true)==cancel,"cancel on active pointer");
        expect(Interaction.up(12,12,-1,false)==Interaction.Decision.FINISH,"valid pointer up");
        var nav=new Interaction.Preview(p,p.page(p.start));
        expect(Interaction.inward(12,12,70,70,1024,684,24,38)==null,"diagonal swipe");
        expect(Interaction.inward(180,400,70,0,1024,684,24,38)==null,"not at edge");
        expect(Interaction.inward(1,400,12,0,1024,684,24,38)==null,"too short");
        for (Edge edge:Edge.values()) {
            float dx=edge==Edge.LEFT?80:edge==Edge.RIGHT?-80:0, dy=edge==Edge.TOP?80:edge==Edge.BOTTOM?-80:0;
            float x=dx>0?2:dx<0?1022:502, y=dy>0?2:dy<0?682:340;
            expect(Interaction.inward(x,y,dx,dy,1024,684,24,38)==edge,"inward "+edge);
            expect(Interaction.outward(edge,-dx,-dy,38),"outward "+edge);
            nav.swipe(edge);
            expect(nav.overlay==p.page(nav.screen.edges.get(edge)) && nav.edge==edge,"panel target");
            Rect r=nav.overlayBounds();
            if (edge.horizontal()) near(r.h(),684); else near(r.w(),1024);
            expect(nav.back() && nav.overlay==null,"panel back");
        }
        nav.trigger(nav.screen.find("save"));
        expect(nav.overlay.id.equals("plan") && nav.edge==null,"dialog");
        expect(nav.overlayBounds().equals(new Rect(332,232,360,220)),"center");
        nav.trigger(nav.overlay.find("confirm")); expect(nav.overlay==null,"dismiss");
        nav.trigger(nav.screen.hit(120,150,true)); expect(nav.screen.id.equals("route"),"hotspot");
        nav.trigger(nav.screen.find("return")); expect(nav.screen.id.equals("guide"),"back");
        expect(!nav.back(),"top");
    }
    static void history() {
        Session s=new Session(new Project("历史",400,600));
        String before=s.json();
        Box b=new Box(Kind.LINK,new Rect(32,22,64,48),s.page());
        s.add(b);
        String after=s.json();
        expect(s.doc.pages.size()==2 && s.doc.page(b.target)!=null,"new target");
        s.undo(); expect(s.json().equals(before),"undo");
        s.redo(); expect(s.json().equals(after) && s.box().id.equals(b.id),"redo and selection");
        s.edit(()->s.doc.remove(s.doc.page(b.target)));
        expect(s.box().action==Action.NONE && s.box().target.isEmpty(),"clean removed target");
        s.undo(); expect(s.doc.page(b.target)!=null,"undo cascading removal");
        s.edit(()->{ s.page().width=800; s.page().height=300; });
        expect(!s.canRedo(),"history branch");
        expect(s.box().at(s.page()).equals(new Rect(64,11,128,24)),"responsive");
        s.edit(()->{s.page().width=400; s.page().height=600;});
        expect(s.box().at(s.page()).equals(b.base),"resize round trip");
        s.edit(()->s.box().locked=true);
        s.remove(s.box()); expect(s.page().boxes.size()==1,"locked erase protection");
        Box drawer=new Box(Kind.DRAWER,new Rect(60,60,150,60),s.page());
        s.add(drawer);
        s.edit(()->s.changeEdge(drawer,Edge.BOTTOM));
        Page sheet=s.doc.page(drawer.target);
        expect(sheet.width==400 && sheet.height==300,"side panel becomes bottom sheet");
        s.edit(()->sheet.boxes.add(new Box(Kind.HEADER,new Rect(12,16,120,40),sheet)));
        s.edit(()->s.changeEdge(drawer,Edge.RIGHT));
        expect(sheet.width==400 && sheet.height==300,"keep configured panel geometry");
        for (int k=0;k<80;k++) { int i=k; s.edit(()->s.doc.name="项目"+i); }
        int n=0; while (s.canUndo()) {s.undo();n++;}
        expect(n==60,"bounded history");
    }
    static byte[] archive(String path,String data) throws IOException {
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try (var zip=new ZipOutputStream(buf)) {
            zip.putNextEntry(new ZipEntry(path)); zip.write(data.getBytes(StandardCharsets.UTF_8));
        }
        return buf.toByteArray();
    }
    static void exchange(String template,Project p,Path dir) throws Exception {
        String json=ProjectCodec.encode(p);
        expect(json.equals(ProjectCodec.encode(ProjectCodec.decode(json))),"JSON stable");
        Files.createDirectories(dir);
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        Exchange.write(buf,template,json);
        Files.write(dir.resolve("FramePad-demo.zip"),buf.toByteArray());
        Project restored=Exchange.read(new ByteArrayInputStream(buf.toByteArray()));
        expect(json.equals(ProjectCodec.encode(restored)),"ZIP read back");
        try (ZipFile file=new ZipFile(dir.resolve("FramePad-demo.zip").toFile())) {
            expect(file.size()==2,"two entries");
            for (String name:List.of("index.html","design.json")) {
                try (InputStream input=file.getInputStream(file.getEntry(name))) {
                    Files.write(dir.resolve(name),input.readAllBytes());
                }
            }
        }
        expect(Files.readString(dir.resolve("index.html")).equals(Exchange.html(template,json)),"HTML stable");
        JSONObject root=new JSONObject(json);
        JSONArray all=root.getJSONArray("pages");
        JSONObject guide=all.getJSONObject(0);
        JSONObject item=guide.getJSONArray("boxes").getJSONObject(0);
        item.put("x",50); rejects(()->ProjectCodec.decode(root.toString()),"bad geometry");
        item.put("x",36);item.put("id","guide");
        rejects(()->ProjectCodec.decode(root.toString()),"duplicate id");
        item.put("id","wordmark");guide.getJSONObject("edges").put("LEFT","plan");
        rejects(()->ProjectCodec.decode(root.toString()),"invalid destination type");
        guide.getJSONObject("edges").put("LEFT","cities");
        root.put("startPageId","missing"); rejects(()->ProjectCodec.decode(root.toString()),"dangling page");
        rejects(()->Exchange.read(new ByteArrayInputStream(archive("../design.json",json))),"unknown path");
        rejects(()->Exchange.read(new ByteArrayInputStream(archive("index.html",""))),"missing document");
        rejects(()->Exchange.read(new ByteArrayInputStream(archive("design.json","x".repeat(MAX_BYTES+1)))),"size");
        rejects(()->ProjectCodec.decode("[".repeat(500)+"]".repeat(500)),"nesting");
        rejects(()->Exchange.html("",json),"missing marker");
        String payload="</script><script>window.INJECTED=1</script><img onerror=alert(1)>&\u2028";
        p.name=payload; p.page(p.start).boxes.get(0).label=payload;
        String safe=Exchange.html(template,ProjectCodec.encode(p));
        expect(!safe.contains("</script><script>window.INJECTED"),"HTML escaping");
        Files.writeString(Path.of(".check/injection.html"),safe);
    }
    public static void main(String[] args) throws Exception {
        Path assets=Path.of("app/src/main/assets");
        Project p=ProjectCodec.decode(Files.readString(assets.resolve("example.json")));
        expect(p.pages.size()==7 && p.count()==59,"example");
        axes(); gestures(p); history();
        exchange(Files.readString(assets.resolve("preview.html")),p,Path.of("examples"));
        System.out.println("PASS "+checks+" core checks including 5,000 seeded geometry cases.");
    }
}
