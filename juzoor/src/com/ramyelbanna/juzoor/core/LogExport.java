package com.ramyelbanna.juzoor.core;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Juzoor 5.1.0 - renders the in-memory log as plain text, CSV, JSON or a
 * standalone HTML document.  The class has no Android dependency, so the escaping rules
 * are covered by normal JVM unit tests.
 */
public final class LogExport {

    public static final String TXT = "txt";
    public static final String CSV = "csv";
    public static final String JSON = "json";
    public static final String HTML = "html";
    /** Formats offered by Settings; HTML stays readable for old archives. */
    public static final String[] FORMATS = {TXT, CSV, JSON};

    /** Plain snapshot of one log line. */
    public static final class Entry {
        public final long time;
        public final String level;
        public final String message;

        public Entry(long time, String level, String message) {
            this.time = time;
            this.level = level == null ? "" : level;
            this.message = message == null ? "" : message;
        }
    }

    private LogExport() {
    }

    public static String id(String value) {
        if (CSV.equals(value)) return CSV;
        if (JSON.equals(value)) return JSON;
        if (HTML.equals(value)) return HTML;
        return TXT;
    }

    public static String extension(String value) {
        return id(value);
    }

    public static String mime(String value) {
        String id = id(value);
        if (CSV.equals(id)) return "text/csv";
        if (JSON.equals(id)) return "application/json";
        if (HTML.equals(id)) return "text/html";
        return "text/plain";
    }

    public static String format(String value, List<Entry> entries) {
        String id = id(value);
        if (CSV.equals(id)) return csv(entries);
        if (JSON.equals(id)) return json(entries);
        if (HTML.equals(id)) return html(entries);
        return text(entries);
    }

    private static String text(List<Entry> entries) {
        StringBuilder out = new StringBuilder();
        SimpleDateFormat ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        if (entries != null) {
            for (Entry entry : entries) {
                out.append('[').append(ts.format(new Date(entry.time))).append("] [")
                        .append(pad(entry.level)).append("] ").append(entry.message).append('\n');
            }
        }
        return out.toString();
    }

    private static String csv(List<Entry> entries) {
        StringBuilder out = new StringBuilder("time,level,message\n");
        SimpleDateFormat ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        if (entries != null) {
            for (Entry entry : entries) {
                out.append(csvEscape(ts.format(new Date(entry.time)))).append(',')
                        .append(csvEscape(entry.level)).append(',')
                        .append(csvEscape(entry.message)).append('\n');
            }
        }
        return out.toString();
    }

    private static String json(List<Entry> entries) {
        StringBuilder out = new StringBuilder("[\n");
        SimpleDateFormat ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        if (entries != null) {
            for (int i = 0; i < entries.size(); i++) {
                Entry entry = entries.get(i);
                out.append("  {\"time\":\"").append(jsonEscape(ts.format(new Date(entry.time))))
                        .append("\",\"level\":\"").append(jsonEscape(entry.level))
                        .append("\",\"message\":\"").append(jsonEscape(entry.message)).append("\"}");
                if (i + 1 < entries.size()) out.append(',');
                out.append('\n');
            }
        }
        return out.append("]\n").toString();
    }

    private static String html(List<Entry> entries) {
        StringBuilder out = new StringBuilder();
        SimpleDateFormat ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        out.append("<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<title>Juzoor logs</title><style>")
                .append("body{background:#121212;color:#e6e6e6;font:13px/1.5 monospace;margin:24px}")
                .append("table{border-collapse:collapse;width:100%}td,th{border-bottom:1px solid #333;")
                .append("padding:6px 8px;text-align:start;vertical-align:top}")
                .append("th{color:#d4af37;position:sticky;top:0;background:#121212}")
                .append(".ERROR{color:#ff6b6b}.WARN{color:#ffc857}.SUCCESS{color:#7ddba0}")
                .append(".DEBUG{color:#8a8a8a}</style></head><body><h1>Juzoor logs</h1>")
                .append("<table><thead><tr><th>Time</th><th>Level</th><th>Message</th></tr></thead><tbody>\n");
        if (entries != null) {
            for (Entry entry : entries) {
                out.append("<tr><td>").append(htmlEscape(ts.format(new Date(entry.time))))
                        .append("</td><td class=\"").append(htmlEscape(entry.level)).append("\">")
                        .append(htmlEscape(entry.level)).append("</td><td>")
                        .append(htmlEscape(entry.message)).append("</td></tr>\n");
            }
        }
        return out.append("</tbody></table></body></html>\n").toString();
    }

    private static String pad(String level) {
        StringBuilder sb = new StringBuilder(level);
        while (sb.length() < 7) sb.append(' ');
        return sb.toString();
    }

    static String csvEscape(String s) {
        if (s == null) return "";
        boolean quote = s.indexOf(',') >= 0 || s.indexOf('"') >= 0
                || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0;
        String value = s.replace("\"", "\"\"");
        return quote ? "\"" + value + "\"" : value;
    }

    static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format(Locale.US, "\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        return out.toString();
    }

    static String htmlEscape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&': out.append("&amp;"); break;
                case '<': out.append("&lt;"); break;
                case '>': out.append("&gt;"); break;
                case '"': out.append("&quot;"); break;
                case '\'': out.append("&#39;"); break;
                default: out.append(c);
            }
        }
        return out.toString();
    }
}
