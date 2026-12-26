package com.guzifeng.uidesign;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

/** All positions use logical canvas pixels, independent of editor zoom and display density. */
final class Design {
    static final int MIN_SIZE = 48, MAX_SIZE = 8192;
    static final int MAX_PAGES = 100, MAX_BOXES = 3000, MAX_TEXT = 4000;
    static final int MAX_BYTES = 8 * 1024 * 1024;
    static final int VERSION = 1;

    enum Mode { DRAW, SELECT, NOTE, PAN }
    enum PageType {
        SCREEN("页面"), DIALOG("弹窗"), PANEL("滑窗");
        final String label;
        PageType(String label) { this.label = label; }
    }
    enum Edge {
        LEFT("左侧"), RIGHT("右侧"), TOP("顶部"), BOTTOM("底部");
        final String label;
        Edge(String label) { this.label = label; }
        boolean horizontal() { return this == LEFT || this == RIGHT; }
    }
    enum Action {
        NONE("无动作", null), GO("跳转页面", PageType.SCREEN), BACK("返回上一页", null),
        OPEN("显示弹窗", PageType.DIALOG), SLIDE("滑出面板", PageType.PANEL), CLOSE("关闭浮层", null);
        final String label;
        final PageType targetType;
        Action(String label, PageType targetType) { this.label = label; this.targetType = targetType; }
    }
    enum Kind {
        BOX("容器框", 168, 108), TEXT("文字", 134, 36), IMAGE("图片", 160, 112),
        BUTTON("按钮", 120, 44), FIELD("输入框", 220, 46), SEARCH("搜索框", 250, 46),
        ROW("列表项", 280, 60), CARD("卡片", 208, 124), AVATAR("头像", 54, 54),
        CHECK("复选框", 120, 40), TOGGLE("开关", 124, 40), RADIO("单选框", 108, 40),
        TABS("选项卡", 260, 46), HEADER("标题栏", 340, 56), NAV("底部导航", 340, 64),
        DIVIDER("分隔线", 200, 8), LINK("跳转键", 124, 46), POPUP("弹窗键", 124, 46),
        DRAWER("滑窗键", 124, 46), RETURN("返回键", 88, 42), DISMISS("关闭键", 88, 42),
        HOTSPOT("透明热区", 108, 60), TIP("悬停提示", 110, 40), NOTE("位置标注", 36, 36);
        final String label;
        final int width, height;
        Kind(String label, int width, int height) {
            this.label = label; this.width = width; this.height = height;
        }
        Action action() {
            return switch (this) {
                case LINK -> Action.GO;
                case POPUP -> Action.OPEN;
                case DRAWER -> Action.SLIDE;
                case RETURN -> Action.BACK;
                case DISMISS -> Action.CLOSE;
                default -> Action.NONE;
            };
        }
    }
    enum Rule {
        SCALE("按比例"), START("靠左 / 上"), END("靠右 / 下"), CENTER("居中偏移"), STRETCH("两端拉伸");
        final String label;
        Rule(String label) { this.label = label; }
        String label(boolean horizontal) {
            if (this == START) return horizontal ? "贴左" : "贴上";
            if (this == END) return horizontal ? "贴右" : "贴下";
            return label;
        }
        Span resolve(float pos, float size, float base, float next) {
            float p = pos, n = size;
            switch (this) {
                case SCALE -> { p = pos * next / base; n = size * next / base; }
                case END -> p += next - base;
                case CENTER -> p += (next - base) / 2;
                case STRETCH -> n += next - base;
                case START -> { }
            }
            n = clamp(n, 1, next);
            return new Span(clamp(p, 0, next - n), n);
        }
    }
    record Span(float pos, float size) {}
    record Rect(float x, float y, float w, float h) {
        float right() { return x + w; }
        float bottom() { return y + h; }
        boolean has(float a, float b) { return a >= x && a <= right() && b >= y && b <= bottom(); }
        Rect moved(float dx, float dy, int width, int height) {
            return new Rect(clamp(x + dx, 0, width - w), clamp(y + dy, 0, height - h), w, h);
        }
        static Rect corners(float x1, float y1, float x2, float y2) {
            return new Rect(Math.min(x1,x2), Math.min(y1,y2), Math.abs(x1-x2), Math.abs(y1-y2));
        }
    }
    static float clamp(float a, float lo, float hi) { return Math.max(lo, Math.min(hi, a)); }
    static String id() { return "f" + UUID.randomUUID().toString().replace("-", ""); }

    static final class Box {
        String id = id(), label = "", prompt = "", hint = "", target = "";
        Kind kind;
        boolean locked;
        Rule horizontal = Rule.SCALE, vertical = Rule.SCALE;
        Action action;
        Edge edge = Edge.LEFT;
        int baseW, baseH;
        Rect base;
        Box(Kind k, Rect rect, Page page) {
            kind = k;
            action = k.action();
            label = switch (k) {
                case BOX, IMAGE, AVATAR, DIVIDER, HOTSPOT, NOTE -> "";
                case TABS -> "全部 | 收藏 | 最近";
                case NAV -> "首页 | 消息 | 我的";
                case RETURN -> "返回";
                case DISMISS -> "关闭";
                default -> k.label;
            };
            anchor(rect, page);
        }
        void anchor(Rect r, Page page) { base = r; baseW = page.width; baseH = page.height; }
        Rect at(Page page) { return at(page.width, page.height); }
        Rect at(int width, int height) {
            Span x = horizontal.resolve(base.x, base.w, baseW, width);
            Span y = vertical.resolve(base.y, base.h, baseH, height);
            return new Rect(x.pos, y.pos, x.size, y.size);
        }
        void bind(Action a, String dest) { action = a; target = dest; }
        String title() { return !label.isBlank() ? label : kind.label; }
        String tooltip() { return !hint.isBlank() ? hint : prompt; }
        Box duplicate(Page p) {
            Box copy = new Box(kind, at(p).moved(16,16,p.width,p.height), p);
            copy.prompt = prompt; copy.label = label; copy.hint = hint;
            copy.horizontal = horizontal; copy.vertical = vertical; copy.edge = edge;
            copy.bind(action, target);
            return copy;
        }
    }
    static final class Page {
        String id = id(), name, prompt = "";
        int width, height;
        PageType type;
        final List<Box> boxes = new ArrayList<>();
        final EnumMap<Edge, String> edges = new EnumMap<>(Edge.class);
        Page(PageType type, String name, int w, int h) {
            this.type = type; this.name = name; width = w; height = h;
        }
        Box find(String key) {
            for (Box b : boxes) if (b.id.equals(key)) return b;
            return null;
        }
        Box hit(float x, float y, boolean preview) {
            for (int i = boxes.size() - 1; i >= 0; --i) {
                Box b = boxes.get(i);
                if (preview && (b.kind == Kind.NOTE ||
                        (b.action == Action.NONE && b.tooltip().isBlank()))) continue;
                if (b.at(this).has(x,y)) return b;
            }
            return null;
        }
    }
    static final class Project {
        String id = id(), name, start;
        final List<Page> pages = new ArrayList<>();
        Project(String name) { this.name = name; }
        Project(String name, int w, int h) {
            this(name);
            Page page = new Page(PageType.SCREEN, "首页", w,h);
            pages.add(page); start = page.id;
        }
        Page page(String key) {
            for (Page p : pages) if (p.id.equals(key)) return p;
            return null;
        }
        int count() {
            int count = 0;
            for (Page p : pages) count += p.boxes.size();
            return count;
        }
        void remove(Page target) {
            if (target.id.equals(start)) throw new IllegalArgumentException("请先设置其他首页");
            pages.remove(target);
            for (Page p : pages) {
                p.edges.values().removeIf(target.id::equals);
                for (Box b : p.boxes) if (b.target.equals(target.id)) b.bind(Action.NONE, "");
            }
        }
    }
}
