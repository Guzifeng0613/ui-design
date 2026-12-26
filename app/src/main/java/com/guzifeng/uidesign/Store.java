package com.guzifeng.uidesign;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static com.guzifeng.uidesign.Design.*;

/** Single ordered queue shared across Activity recreation: old writes cannot overtake new writes. */
final class Store {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final File folder;
    Store(Context ctx) { folder = new File(ctx.getFilesDir(), "projects"); }
    private AtomicFile file(String id) {
        if (!id.matches("[a-zA-Z][a-zA-Z0-9_-]{0,63}")) throw new IllegalArgumentException("项目编号无效");
        return new AtomicFile(new File(folder, id + ".json"));
    }
    void save(String id, String json) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("无法创建项目目录");
        AtomicFile a = file(id);
        FileOutputStream out = a.startWrite();
        try {
            out.write(json.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
            a.finishWrite(out);
        } catch (IOException | RuntimeException e) {
            a.failWrite(out);
            throw e;
        }
    }
    Project load(String id) throws IOException {
        try (InputStream in = file(id).openRead()) {
            Project project = ProjectCodec.decode(new String(Exchange.bounded(in,MAX_BYTES,false),StandardCharsets.UTF_8));
            if (!project.id.equals(id)) throw new IOException("项目编号不匹配");
            return project;
        }
    }
    record Entry(String id, String name, int screens, int boxes, long modified, Page thumbnail) {}
    List<Entry> list() {
        ArrayList<Entry> result = new ArrayList<>();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".json"));
        if (files == null) return result;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        for (File f : files) {
            String id = f.getName().substring(0,f.getName().length()-5);
            try {
                Project doc = load(id);
                result.add(new Entry(id, doc.name, doc.pages.size(), doc.count(), f.lastModified(), doc.page(doc.start)));
            } catch (IOException | RuntimeException e) {
                result.add(new Entry(id, "无法读取的项目", 0,0,f.lastModified(),null));
            }
        }
        return result;
    }
    void delete(String id) throws IOException {
        AtomicFile a = file(id);
        a.delete();
        if (a.getBaseFile().exists()) throw new IOException("删除失败");
    }
}
