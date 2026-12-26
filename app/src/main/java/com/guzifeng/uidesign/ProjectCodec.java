package com.guzifeng.uidesign;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static com.guzifeng.uidesign.Design.*;

/** The same schema backs autosave, file exchange, HTML and undo. No Java object deserialization. */
final class ProjectCodec {
    private static final Pattern ID = Pattern.compile("[a-zA-Z][a-zA-Z0-9_-]{0,63}");
    private ProjectCodec() {}

    static String encode(Project doc) {
        try {
            JSONObject root = new JSONObject().put("format", "framepad").put("version", VERSION)
                    .put("id", doc.id).put("name", doc.name).put("startPageId", doc.start)
                    .put("unit", "px").put("origin", "top-left");
            JSONArray pages = new JSONArray();
            for (Page p : doc.pages) {
                JSONObject page = new JSONObject().put("id", p.id).put("name", p.name)
                        .put("type", p.type.name()).put("width", p.width).put("height", p.height)
                        .put("prompt", p.prompt);
                JSONObject edges = new JSONObject();
                for (Edge e : p.edges.keySet()) edges.put(e.name(), p.edges.get(e));
                page.put("edges", edges);
                JSONArray boxes = new JSONArray();
                for (Box b : p.boxes) {
                    JSONObject box = geometry(b.at(p)).put("id", b.id).put("pageId", p.id)
                            .put("kind", b.kind.name()).put("label", b.label)
                            .put("prompt", b.prompt).put("hint", b.hint).put("locked", b.locked)
                            .put("layout", geometry(b.base).put("canvasWidth", b.baseW)
                                    .put("canvasHeight", b.baseH).put("horizontal", b.horizontal.name())
                                    .put("vertical", b.vertical.name()))
                            .put("interaction", new JSONObject().put("action", b.action.name())
                                    .put("targetPageId", b.target).put("edge", b.edge.name())
                                    .put("description", b.action.label +
                                            (b.action == Action.SLIDE ? " · " + b.edge.label : "")));
                    boxes.put(box);
                }
                pages.put(page.put("boxes", boxes));
            }
            String s = root.put("pages", pages).toString();
            if (s == null || s.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
                throw new IllegalArgumentException("项目过大，请精简文字或拆分项目");
            return s;
        } catch (JSONException e) {
            throw new IllegalArgumentException("项目包含无效数值", e);
        }
    }

    private static JSONObject geometry(Rect r) throws JSONException {
        return new JSONObject().put("x", r.x()).put("y", r.y()).put("width", r.w()).put("height", r.h());
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
    private static String string(JSONObject obj, String key, int limit) throws JSONException {
        Object v = obj.get(key);
        check(v instanceof String && ((String)v).length() <= limit, "字段不合法或过长 · " + key);
        return (String) v;
    }
    private static String name(JSONObject obj) throws JSONException {
        String s = string(obj, "name", 80);
        check(!s.isBlank(), "名称不能为空");
        return s;
    }
    private static String id(JSONObject obj, Set<String> ids) throws JSONException {
        String s = string(obj, "id", 64);
        check(ID.matcher(s).matches() && ids.add(s), "ID 非法或重复");
        return s;
    }
    private static int dimension(JSONObject obj, String key) throws JSONException {
        double v = obj.getDouble(key);
        check(v == (int) v && v >= MIN_SIZE && v <= MAX_SIZE, "画布尺寸超出范围");
        return (int) v;
    }
    private static Rect rect(JSONObject obj, int w, int h) throws JSONException {
        Rect r = new Rect((float)obj.getDouble("x"), (float)obj.getDouble("y"),
                (float)obj.getDouble("width"), (float)obj.getDouble("height"));
        check(r.x() >= 0 && r.y() >= 0 && r.w() >= 1 && r.h() >= 1 &&
                r.right() <= w + 0.01f && r.bottom() <= h + 0.01f, "框坐标越界");
        return r;
    }
    private static void checkTarget(Project doc, String id, PageType type) {
        Page page = doc.page(id);
        check(page != null && page.type == type, "交互目标缺失或类型不符");
    }

    static Project decode(String source) {
        try {
            check(source.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES, "文件过大");
            // Limit nesting before Android's recursive JSON parser sees an external document.
            boolean quoted = false;
            int depth = 0;
            for (int i = 0; i < source.length(); i++) {
                char c = source.charAt(i);
                if (quoted && c == '\\') { i++; continue; }
                if (c == '"') quoted = !quoted;
                if (quoted) continue;
                if (c == '[' || c == '{') check(++depth <= 16, "JSON 嵌套过深");
                if (c == ']' || c == '}') check(--depth >= 0, "JSON 结构不完整");
            }
            check(depth == 0 && !quoted, "JSON 结构不完整");
            JSONObject obj = new JSONObject(source);
            check("framepad".equals(obj.getString("format")) && obj.getDouble("version") == VERSION
                    && "px".equals(obj.getString("unit")) && "top-left".equals(obj.getString("origin")),
                    "不支持的项目版本或坐标系");
            Set<String> ids = new HashSet<>();
            Project doc = new Project(name(obj));
            doc.id = id(obj, ids);
            doc.start = string(obj, "startPageId", 64);
            JSONArray pages = obj.getJSONArray("pages");
            check(pages.length() > 0 && pages.length() <= MAX_PAGES, "页面数超出范围");
            int count = 0;
            for (int i = 0; i < pages.length(); ++i) {
                JSONObject data = pages.getJSONObject(i);
                Page p = new Page(PageType.valueOf(data.getString("type")), name(data),
                        dimension(data, "width"), dimension(data, "height"));
                p.id = id(data, ids);
                p.prompt = string(data, "prompt", MAX_TEXT);
                doc.pages.add(p);
                JSONObject edges = data.getJSONObject("edges");
                for (Edge e : Edge.values()) {
                    if (edges.has(e.name())) p.edges.put(e, string(edges, e.name(), 64));
                }
                check(edges.length() == p.edges.size() && (p.type == PageType.SCREEN || p.edges.isEmpty()),
                        "边缘手势不合法");
                JSONArray boxes = data.getJSONArray("boxes");
                count += boxes.length();
                check(count <= MAX_BOXES, "组件过多");
                for (int j = 0; j < boxes.length(); ++j) {
                    JSONObject item = boxes.getJSONObject(j);
                    check(p.id.equals(item.getString("pageId")), "页面关联错误");
                    JSONObject layout = item.getJSONObject("layout"), act = item.getJSONObject("interaction");
                    int bw = dimension(layout,"canvasWidth"), bh = dimension(layout,"canvasHeight");
                    Box b = new Box(Kind.valueOf(item.getString("kind")), rect(layout,bw,bh), p);
                    b.baseW = bw; b.baseH = bh;
                    b.id = id(item, ids);
                    b.label = string(item,"label",256);
                    b.prompt = string(item,"prompt",MAX_TEXT);
                    b.hint = string(item,"hint",MAX_TEXT);
                    b.locked = item.getBoolean("locked");
                    b.horizontal = Rule.valueOf(layout.getString("horizontal"));
                    b.vertical = Rule.valueOf(layout.getString("vertical"));
                    b.bind(Action.valueOf(act.getString("action")), string(act,"targetPageId",64));
                    b.edge = Edge.valueOf(act.getString("edge"));
                    check(b.kind != Kind.NOTE || b.action == Action.NONE, "标注不能触发动作");
                    Rect given = rect(item,p.width,p.height), actual = b.at(p);
                    check(Math.abs(given.x()-actual.x()) < .02 && Math.abs(given.y()-actual.y()) < .02
                            && Math.abs(given.w()-actual.w()) < .02 && Math.abs(given.h()-actual.h()) < .02,
                            "坐标和布局约束不匹配");
                    p.boxes.add(b);
                }
            }
            checkTarget(doc, doc.start, PageType.SCREEN);
            for (Page p : doc.pages) {
                for (String target : p.edges.values()) checkTarget(doc, target, PageType.PANEL);
                for (Box b : p.boxes) {
                    if (b.action.targetType != null) checkTarget(doc, b.target, b.action.targetType);
                    else check(b.target.isEmpty(), "动作不应带有目标页");
                }
            }
            return doc;
        } catch (JSONException | StackOverflowError ex) {
            throw new IllegalArgumentException("无法读取项目 JSON", ex);
        }
    }
}
