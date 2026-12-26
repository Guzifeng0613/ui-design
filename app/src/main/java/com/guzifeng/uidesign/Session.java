package com.guzifeng.uidesign;

import java.util.ArrayDeque;
import java.util.Deque;
import static com.guzifeng.uidesign.Design.*;

/** A gesture commits once on pointer-up. Pans, zooms, hover and page selection never enter history. */
final class Session {
    private record Snapshot(String json, String page, String selected) {}
    private static final int HISTORY_LIMIT = 60, HISTORY_CHARS = 8 * 1024 * 1024;
    private final Deque<Snapshot> past = new ArrayDeque<>(), future = new ArrayDeque<>();
    private int chars;
    private String json;
    Project doc;
    String current, selected = "";
    Kind preset = Kind.BOX;
    Mode mode = Mode.DRAW;
    boolean snap = true, fingerDraw = false;
    Runnable onChange = () -> {};
    Session(Project project) {
        doc = project; current = doc.start; json = ProjectCodec.encode(doc);
    }
    Page page() { return doc.page(current); }
    Box box() { return page().find(selected); }
    String json() { return json; }
    boolean canUndo() { return !past.isEmpty(); }
    boolean canRedo() { return !future.isEmpty(); }
    private Snapshot capture() { return new Snapshot(json, current, selected); }
    private void restore(Snapshot snap) {
        json = snap.json; doc = ProjectCodec.decode(json); current = snap.page; selected = snap.selected;
    }
    void undo() { travel(past,future); }
    void redo() { travel(future,past); }
    private void travel(Deque<Snapshot> from, Deque<Snapshot> to) {
        if (from.isEmpty()) return;
        Snapshot before = capture(), next = from.removeLast();
        chars += before.json.length() - next.json.length();
        to.addLast(before);
        restore(next); onChange.run();
    }
    void edit(Runnable change) {
        Snapshot before = capture();
        try {
            change.run();
            if (doc.pages.size() > MAX_PAGES || doc.count() > MAX_BOXES)
                throw new IllegalArgumentException("已达到项目容量上限");
            json = ProjectCodec.encode(doc);
        } catch (RuntimeException ex) {
            restore(before);
            throw ex;
        }
        if (before.json.equals(json)) return;
        while (!future.isEmpty()) chars -= future.removeLast().json.length();
        chars += before.json.length();
        past.addLast(before);
        while (past.size() > 1 && (past.size() > HISTORY_LIMIT || chars > HISTORY_CHARS))
            chars -= past.removeFirst().json.length();
        onChange.run();
    }
    void switchPage(String page) { current = page; selected = ""; }
    void remove(Box b) {
        if (!b.locked) edit(() -> { page().boxes.remove(b); selected = ""; });
    }
    /** Interactive presets create real editable destinations, keeping every saved graph complete. */
    Page newTarget(PageType type, Edge edge) {
        Page source = page();
        int w = source.width, h = source.height;
        if (type == PageType.SCREEN && source.type != PageType.SCREEN) {
            w = doc.page(doc.start).width; h = doc.page(doc.start).height;
        }
        if (type == PageType.DIALOG) {
            w = Math.min(420, Math.max(48, (int)(w*.8f)));
            h = Math.min(280, Math.max(48, (int)(h*.6f)));
        }
        if (type == PageType.PANEL) {
            if (edge.horizontal()) w = Math.max(48, Math.min(360, (int)(w*.75f)));
            else h = Math.max(48, Math.min(400, h/2));
        }
        Page p = new Page(type, type.label + " " + (doc.pages.size()+1), w,h);
        doc.pages.add(p);
        return p;
    }
    /** A fresh empty side drawer becomes a bottom/top sheet when its axis changes.
     * Never resize an existing design or a panel reused by another gesture. */
    void changeEdge(Box box,Edge next) {
        Page dest=doc.page(box.target);
        if (dest!=null && dest.type==PageType.PANEL && dest.boxes.isEmpty() && dest.prompt.isEmpty()
                && box.edge.horizontal()!=next.horizontal()) {
            boolean shared=false;
            for (Page p:doc.pages) {
                if (p.edges.containsValue(dest.id)) shared=true;
                for (Box other:p.boxes) if (other!=box && other.target.equals(dest.id)) shared=true;
            }
            if (!shared && dest.height==page().height && dest.width==Math.max(48,Math.min(360,(int)(page().width*.75f)))) {
                dest.width=page().width; dest.height=Math.max(48,Math.min(400,page().height/2));
            } else if (!shared && dest.width==page().width && dest.height==Math.max(48,Math.min(400,page().height/2))) {
                dest.height=page().height; dest.width=Math.max(48,Math.min(360,(int)(page().width*.75f)));
            }
        }
        box.edge=next;
    }
    void add(Box b) {
        edit(() -> {
            if (b.action.targetType != null && b.target.isEmpty())
                b.target = newTarget(b.action.targetType, b.edge).id;
            page().boxes.add(b); selected = b.id;
        });
    }
}
