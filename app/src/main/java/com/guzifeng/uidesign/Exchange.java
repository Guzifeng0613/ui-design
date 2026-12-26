package com.guzifeng.uidesign;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import static com.guzifeng.uidesign.Design.*;

/** Only data is read back. Never extract files to disk or render imported HTML. */
final class Exchange {
    private static final String MARKER = "<!--FRAMEPAD_DATA-->";
    private static final int MAX_HTML = 32 * 1024 * 1024;
    private Exchange() {}

    static String html(String template, String json) throws IOException {
        int i = template.indexOf(MARKER);
        if (i < 0 || i != template.lastIndexOf(MARKER)) throw new IOException("预览模板不完整");
        String safe = json.replace("&", "\\u0026").replace("<", "\\u003c").replace(">", "\\u003e")
                .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        String result = template.substring(0,i) + safe + template.substring(i + MARKER.length());
        if (result.getBytes(StandardCharsets.UTF_8).length > MAX_HTML) throw new IOException("预览内容过大");
        return result;
    }
    static void write(OutputStream output, String template, String json) throws IOException {
        String html = html(template,json);
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(output))) {
            entry(zip,"design.json",json);
            entry(zip,"index.html",html);
        }
    }
    private static void entry(ZipOutputStream zip, String name, String s) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(946684800000L);
        zip.putNextEntry(e);
        zip.write(s.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
    static Project read(InputStream input) throws IOException {
        byte[] json = null;
        boolean seenHtml = false;
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null;) {
                switch (e.getName()) {
                    case "design.json" -> {
                        if (json != null) throw new IOException("设计文件重复");
                        json = bounded(zip,MAX_BYTES,false);
                    }
                    case "index.html" -> {
                        if (seenHtml) throw new IOException("预览文件重复");
                        seenHtml = true;
                        bounded(zip, MAX_HTML,true);
                    }
                    default -> throw new IOException("压缩包有未知文件");
                }
                zip.closeEntry();
            }
        }
        if (json == null) throw new IOException("压缩包缺少 design.json");
        return ProjectCodec.decode(new String(json, StandardCharsets.UTF_8));
    }
    static byte[] bounded(InputStream input, int limit, boolean discard) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int total = 0;
        for (int n; (n = input.read(buf)) != -1;) {
            total += n;
            if (total > limit) throw new IOException("文件超过容量限制");
            if (!discard) bytes.write(buf,0,n);
        }
        return bytes.toByteArray();
    }
}
