package com.guzifeng.uidesign;

import java.util.ArrayDeque;
import static com.guzifeng.uidesign.Design.*;

/** Host-testable input decisions and navigation, separate from Android event dispatch. */
final class Interaction {
    static final int COOLDOWN_MS = 1500, DEBOUNCE_MS = 350;
    static final float PALM_MM = 9;
    static boolean isPalm(int tool, float major, float dpi) {
        // ColorOS can send an additional OEM palm tool, not exposed in the public SDK.
        return tool == 7 || (major > 0 && dpi > 0 && major * 25.4f / dpi >= PALM_MM);
    }
    /** A pointer-up can only commit its own gesture. Canceling a palm must not erase a valid pen. */
    enum Decision { START, IGNORE, CANCEL, PINCH, FINISH }
    static Decision down(boolean active, boolean directOwner, boolean inPinch, boolean held,
                         boolean stylus, boolean mouse, boolean palm, boolean cooling, int count) {
        if (stylus) return Decision.START;
        if (active && directOwner) return Decision.IGNORE;
        if (palm) return active ? Decision.CANCEL : Decision.IGNORE;
        if (cooling && !mouse) return Decision.IGNORE;
        if (active) return inPinch || held || mouse ? Decision.IGNORE : Decision.PINCH;
        if (count!=1 && !mouse) return Decision.IGNORE;
        return Decision.START;
    }
    static Decision up(int id,int primary,int secondary,boolean canceled) {
        if (primary<0 || (id!=primary && id!=secondary)) return Decision.IGNORE;
        return canceled || secondary>=0 ? Decision.CANCEL : Decision.FINISH;
    }

    static Edge inward(float x, float y, float dx, float dy, float w, float h, float band, float distance) {
        if (Math.abs(dx) > Math.abs(dy) * 1.25f && Math.abs(dx) >= distance) {
            if (dx > 0 && x <= band) return Edge.LEFT;
            if (dx < 0 && x >= w - band) return Edge.RIGHT;
        }
        if (Math.abs(dy) > Math.abs(dx) * 1.25f && Math.abs(dy) >= distance) {
            if (dy > 0 && y <= band) return Edge.TOP;
            if (dy < 0 && y >= h - band) return Edge.BOTTOM;
        }
        return null;
    }
    static boolean outward(Edge edge, float dx, float dy, float min) {
        if (edge == null) return false;
        float primary = edge.horizontal() ? dx : dy;
        float other = edge.horizontal() ? dy : dx;
        if (edge == Edge.LEFT || edge == Edge.TOP) primary = -primary;
        return primary >= min && primary > Math.abs(other)*1.25f;
    }
    static final class Preview {
        private final Project doc;
        private final ArrayDeque<String> stack = new ArrayDeque<>();
        Page screen, overlay;
        Edge edge;
        Preview(Project project, Page page) {
            doc = project;
            screen = page.type == PageType.SCREEN ? page : doc.page(doc.start);
            if (screen != page) show(page, Edge.LEFT);
        }
        void show(Page p, Edge e) { overlay = p; edge = p.type == PageType.PANEL ? e : null; }
        void close() { overlay = null; edge = null; }
        boolean back() {
            if (overlay != null) { close(); return true; }
            if (stack.isEmpty()) return false;
            screen = doc.page(stack.removeLast()); return true;
        }
        void swipe(Edge e) {
            if (overlay == null && e != null && screen.edges.containsKey(e))
                show(doc.page(screen.edges.get(e)),e);
        }
        void trigger(Box box) {
            if (box == null) return;
            switch (box.action) {
                case GO -> {
                    close();
                    if (!screen.id.equals(box.target)) {
                        if (stack.size() == 100) stack.removeFirst();
                        stack.addLast(screen.id);
                        screen = doc.page(box.target);
                    }
                }
                case OPEN, SLIDE -> show(doc.page(box.target),box.edge);
                case BACK -> back();
                case CLOSE -> close();
                case NONE -> { }
            }
        }
        Rect overlayBounds() {
            float w = screen.width, h = screen.height;
            float ow = Math.min(overlay.width,w), oh = Math.min(overlay.height,h);
            if (edge == null) return new Rect((w-ow)/2, (h-oh)/2,ow,oh);
            return switch (edge) {
                case LEFT -> new Rect(0,0,ow,h);
                case RIGHT -> new Rect(w-ow,0,ow,h);
                case TOP -> new Rect(0,0,w,oh);
                case BOTTOM -> new Rect(0,h-oh,w,oh);
            };
        }
    }
    static final class Viewport {
        float scale = 1, x, y, fit = 1;
        float canvasX(float px) { return (px-x)/scale; }
        float canvasY(float py) { return (py-y)/scale; }
        void reset(float viewW,float viewH,float padding,Page p) {
            fit = Math.max(.001f,Math.min((viewW-2*padding)/p.width,(viewH-2*padding)/p.height));
            scale = fit;
            x = (viewW-scale*p.width)/2; y = (viewH-scale*p.height)/2;
        }
        void zoom(float oldX,float oldY,float newX,float newY,float ratio) {
            float cx = canvasX(oldX), cy = canvasY(oldY);
            scale = clamp(scale*ratio,fit*.35f,Math.max(12f,fit*10f));
            x = newX - cx*scale; y = newY - cy*scale;
        }
        void constrain(float viewW,float viewH,float margin, Page p) {
            x = clamp(x, Math.min(0,margin-p.width*scale),viewW-margin);
            y = clamp(y, Math.min(0,margin-p.height*scale),viewH-margin);
        }
    }
}
