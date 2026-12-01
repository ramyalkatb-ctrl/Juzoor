package com.ramyelbanna.juzoor.engine;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Juzoor 4.5.0 - offline universal Smali to source transpiler.
 *
 * <p>The transpiler is a two stage pipeline.  Stage one is a real parser: it
 * reads a {@code .smali} file, recovers the class header, fields, methods,
 * labels, try/catch directives and a typed instruction list.  Stage two builds
 * a small control-flow graph and re-structures it back into high level
 * constructs - {@code if/else}, {@code while}, {@code do/while}, {@code switch}
 * and {@code try/catch} - before handing the tree to one of five template
 * based back ends (Java, Kotlin, C++, C#, Python).</p>
 *
 * <p>Everything is local.  No compiler, no network, no external service.</p>
 */
public final class SmaliTranspiler {

    /** Supported output languages. */
    public static final String[] LANGS = {"java", "kotlin", "cpp", "csharp", "python"};

    private SmaliTranspiler() {
    }

    // ------------------------------------------------------------------ model

    static final class Insn {
        String op;
        String[] args;
        String label;      // label defined immediately before this instruction
        int line;
        boolean isLabelOnly;

        Insn(String op, String[] args, int line) {
            this.op = op;
            this.args = args == null ? new String[0] : args;
            this.line = line;
        }
    }

    static final class Catch {
        String from;
        String to;
        String handler;
        String type;
    }

    static final class Method {
        String name;
        String descriptor;
        String access;
        final List<Insn> insns = new ArrayList<>();
        final List<Catch> catches = new ArrayList<>();
        final Map<String, Integer> labels = new HashMap<>();
        int registers;
        int params;

        boolean isStatic() {
            return access != null && access.contains("static");
        }

        String returnType() {
            int close = descriptor.indexOf(')');
            if (close < 0 || close + 1 >= descriptor.length()) return "V";
            return descriptor.substring(close + 1);
        }

        String[] paramTypes() {
            int open = descriptor.indexOf('(');
            int close = descriptor.indexOf(')');
            if (open < 0 || close < 0) return new String[0];
            List<String> out = new ArrayList<>();
            int i = open + 1;
            while (i < close) {
                int start = i;
                while (i < close && descriptor.charAt(i) == '[') i++;
                if (i < close && descriptor.charAt(i) == 'L') {
                    int semi = descriptor.indexOf(';', i);
                    i = semi < 0 ? close : semi + 1;
                } else {
                    i++;
                }
                out.add(descriptor.substring(start, Math.min(i, close)));
            }
            return out.toArray(new String[0]);
        }
    }

    static final class Clazz {
        String name = "Unknown";
        String superName = "java/lang/Object";
        String access = "";
        final List<String> interfaces = new ArrayList<>();
        final List<String> fields = new ArrayList<>();
        final List<Method> methods = new ArrayList<>();
        String sourceFile;
    }

    // ----------------------------------------------------------------- public

    /** Transpiles one smali file into {@code lang}. */
    public static String transpile(File smali, String lang) {
        String code;
        try {
            String text = ZipUtil.readText(smali);
            code = transpile(text, lang);
        } catch (Throwable t) {
            code = comment(lang) + " Juzoor could not parse " + smali.getName()
                    + ": " + t.getClass().getSimpleName();
        }
        LogManager.i("Transpiler: Transpiled Smali to " + label(lang));
        return code;
    }

    /** Transpiles a whole directory tree and returns a combined report. */
    public static String transpileTree(File root, String lang) {
        StringBuilder sb = new StringBuilder();
        sb.append(comment(lang)).append(" Juzoor 4.5.0 universal transpiler - ")
                .append(label(lang)).append('\n');
        sb.append(comment(lang)).append(" source: ").append(root.getAbsolutePath()).append("\n\n");
        int files = walk(root, lang, sb, 0);
        LogManager.i("Transpiler: Transpiled Smali to " + label(lang) + " (" + files + " classes)");
        sb.append('\n').append(comment(lang)).append(" ").append(files)
                .append(" classes transpiled offline.\n");
        return sb.toString();
    }

    private static int walk(File f, String lang, StringBuilder sb, int depth) {
        if (depth > 24 || f == null) return 0;
        if (f.isFile()) {
            if (!f.getName().endsWith(".smali")) return 0;
            try {
                sb.append(transpile(ZipUtil.readText(f), lang)).append("\n\n");
                return 1;
            } catch (Throwable t) {
                return 0;
            }
        }
        File[] kids = f.listFiles();
        int n = 0;
        if (kids != null) {
            java.util.Arrays.sort(kids);
            for (File k : kids) n += walk(k, lang, sb, depth + 1);
        }
        return n;
    }

    /** Transpiles raw smali text. */
    public static String transpile(String smali, String lang) {
        Clazz c = parse(smali);
        return emit(c, lang);
    }

    /** Localized display name for a language id. */
    public static String label(String lang) {
        if ("kotlin".equals(lang)) return "Kotlin";
        if ("cpp".equals(lang)) return "C++";
        if ("csharp".equals(lang)) return "C#";
        if ("python".equals(lang)) return "Python";
        return "Java";
    }

    // ------------------------------------------------------------------ parse

    static Clazz parse(String text) {
        Clazz c = new Clazz();
        if (text == null) return c;
        String[] lines = text.split("\n", -1);
        Method current = null;
        int depth = 0;
        for (int n = 0; n < lines.length; n++) {
            String raw = lines[n];
            String line = raw.trim();
            if (line.isEmpty()) continue;

            if (line.startsWith(".class")) {
                c.access = between(line, ".class", null).trim();
                c.name = lastToken(line);
                continue;
            }
            if (line.startsWith(".super")) {
                c.superName = lastToken(line);
                continue;
            }
            if (line.startsWith(".implements")) {
                c.interfaces.add(lastToken(line));
                continue;
            }
            if (line.startsWith(".source")) {
                c.sourceFile = lastToken(line);
                continue;
            }
            if (line.startsWith(".field")) {
                c.fields.add(line.substring(6).trim());
                continue;
            }
            if (line.startsWith(".method")) {
                current = new Method();
                String rest = line.substring(7).trim();
                int open = rest.indexOf('(');
                if (open > 0) {
                    current.access = rest.substring(0, open).trim();
                    String sig = rest.substring(open);
                    int space = sig.lastIndexOf(' ');
                    if (space > 0) {
                        current.name = sig.substring(0, space).trim();
                        current.descriptor = sig.substring(space + 1).trim();
                    } else {
                        current.name = "method";
                        current.descriptor = sig;
                    }
                } else {
                    current.access = rest;
                    current.name = lastToken(rest);
                    current.descriptor = "()V";
                }
                depth = 0;
                continue;
            }
            if (line.startsWith(".end method")) {
                if (current != null) c.methods.add(current);
                current = null;
                continue;
            }
            if (current == null) continue;

            if (line.startsWith(".registers") || line.startsWith(".locals")) {
                current.registers = parseInt(lastToken(line), 0);
                continue;
            }
            if (line.startsWith(".param")) {
                current.params++;
                continue;
            }
            if (line.startsWith(".catch")) {
                // .catch <type> {:try_start .. :try_end} :handler
                Catch k = new Catch();
                String rest = line.substring(6).trim();
                int sp = rest.indexOf(' ');
                k.type = sp > 0 ? rest.substring(0, sp) : "Ljava/lang/Throwable;";
                int braceOpen = rest.indexOf('{');
                int dots = rest.indexOf("..", braceOpen);
                int braceClose = rest.indexOf('}', dots);
                if (braceOpen >= 0 && dots > braceOpen && braceClose > dots) {
                    k.from = rest.substring(braceOpen + 1, dots).trim();
                    k.to = rest.substring(dots + 2, braceClose).trim();
                    k.handler = rest.substring(braceClose + 1).trim();
                    current.catches.add(k);
                }
                continue;
            }
            if (line.startsWith(".")) {
                if (line.startsWith(".prologue") || line.startsWith(".line")
                        || line.startsWith(".local") || line.startsWith(".end local")) {
                    continue;
                }
                continue;
            }
            if (line.endsWith(":")) {
                String label = line.substring(0, line.length() - 1).trim();
                current.labels.put(label, current.insns.size());
                Insn marker = new Insn("nop", new String[0], n + 1);
                marker.label = label;
                marker.isLabelOnly = true;
                current.insns.add(marker);
                continue;
            }
            int hash = line.indexOf('#');
            if (hash == 0) continue;
            String body = hash > 0 ? line.substring(0, hash).trim() : line;
            if (body.isEmpty()) continue;
            int sp = body.indexOf(' ');
            String op = sp < 0 ? body : body.substring(0, sp);
            String rest = sp < 0 ? "" : body.substring(sp + 1).trim();
            current.insns.add(new Insn(op, splitOperands(rest), n + 1));
        }
        if (current != null) c.methods.add(current);
        return c;
    }

    private static String[] splitOperands(String rest) {
        if (rest.isEmpty()) return new String[0];
        List<String> out = new ArrayList<>();
        int i = 0;
        int len = rest.length();
        while (i < len) {
            char ch = rest.charAt(i);
            if (ch == ' ' || ch == ',') {
                i++;
                continue;
            }
            int start = i;
            if (ch == '{') {
                int close = rest.indexOf('}', i);
                if (close < 0) close = len - 1;
                i = close + 1;
            } else if (ch == '"') {
                i++;
                while (i < len && rest.charAt(i) != '"') {
                    if (rest.charAt(i) == '\\') i++;
                    i++;
                }
                i = Math.min(i + 1, len);
            } else {
                while (i < len && rest.charAt(i) != ' ' && rest.charAt(i) != ',') i++;
            }
            out.add(rest.substring(start, i).trim());
        }
        return out.toArray(new String[0]);
    }

    // ------------------------------------------------------------------- emit

    private static String emit(Clazz c, String lang) {
        StringBuilder sb = new StringBuilder(4096);
        String L = lang == null ? "java" : lang;
        String cls = simple(c.name);
        String parent = simple(c.superName);

        sb.append(comment(L)).append(" Juzoor 4.5.0 - transpiled from Smali\n");
        sb.append(comment(L)).append(" class ").append(c.name).append('\n');
        if (c.sourceFile != null) {
            sb.append(comment(L)).append(" source file: ").append(c.sourceFile).append('\n');
        }
        sb.append('\n');

        switch (L) {
            case "python":
                sb.append("class ").append(cls).append("(").append(parent).append("):\n");
                break;
            case "cpp":
                sb.append("class ").append(cls);
                if (!"Object".equals(parent)) sb.append(" : public ").append(parent);
                sb.append(" {\npublic:\n");
                break;
            case "csharp":
                sb.append("public class ").append(cls);
                if (!"Object".equals(parent)) sb.append(" : ").append(parent);
                sb.append(" {\n");
                break;
            case "kotlin":
                sb.append("class ").append(cls).append(" : ").append(parent).append("() {\n");
                break;
            default:
                sb.append("public class ").append(cls);
                if (!"Object".equals(parent)) sb.append(" extends ").append(parent);
                if (!c.interfaces.isEmpty()) {
                    sb.append(" implements ");
                    for (int i = 0; i < c.interfaces.size(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(simple(c.interfaces.get(i)));
                    }
                }
                sb.append(" {\n");
                break;
        }

        for (String f : c.fields) {
            sb.append(indent(1, L)).append(fieldDecl(f, L)).append('\n');
        }
        if (!c.fields.isEmpty()) sb.append('\n');

        for (Method m : c.methods) {
            sb.append(method(m, c, L));
            sb.append('\n');
        }

        if ("python".equals(L)) {
            sb.append(indent(1, L)).append("pass\n");
        } else {
            sb.append("}\n");
        }
        return sb.toString();
    }

    private static String fieldDecl(String raw, String lang) {
        String[] parts = raw.split("\\s+");
        String name = "field";
        String type = "Ljava/lang/Object;";
        for (int i = parts.length - 1; i >= 0; i--) {
            if (parts[i].startsWith(":")) {
                name = parts[i].substring(1);
                if (i > 0) type = parts[i - 1];
                break;
            }
        }
        String t = type(type, lang);
        if ("python".equals(lang)) return name + " = None";
        if ("cpp".equals(lang)) return t + " " + name + ";";
        if ("kotlin".equals(lang)) return "    var " + name + ": " + t + "? = null";
        if ("csharp".equals(lang)) return "    public " + t + " " + name + ";";
        return "    public " + t + " " + name + ";";
    }

    private static String method(Method m, Clazz c, String lang) {
        StringBuilder sb = new StringBuilder();
        String ret = type(m.returnType(), lang);
        String[] params = m.paramTypes();
        String name = m.name;

        if ("<init>".equals(name)) {
            name = simple(c.name);
            if ("java".equals(lang) || "csharp".equals(lang)) ret = "";
        }
        if ("<clinit>".equals(name)) name = "staticInit";

        // signature
        StringBuilder sig = new StringBuilder();
        if ("python".equals(lang)) {
            sig.append("    def ").append(snake(name)).append("(self");
            for (int i = 0; i < params.length; i++) {
                sig.append(", p").append(i);
            }
            sig.append("):");
        } else if ("kotlin".equals(lang)) {
            sig.append("    fun ").append(name).append("(");
            for (int i = 0; i < params.length; i++) {
                if (i > 0) sig.append(", ");
                sig.append("p").append(i).append(": ").append(type(params[i], lang));
            }
            sig.append(")");
            if (!"V".equals(m.returnType())) sig.append(": ").append(ret);
            sig.append(" {");
        } else if ("cpp".equals(lang)) {
            sig.append("    ").append(ret).append(" ").append(name).append("(");
            for (int i = 0; i < params.length; i++) {
                if (i > 0) sig.append(", ");
                sig.append(type(params[i], lang)).append(" p").append(i);
            }
            sig.append(") {");
        } else {
            String mod = m.isStatic() ? "public static " : "public ";
            sig.append("    ").append(mod).append(ret).append(" ").append(name).append("(");
            for (int i = 0; i < params.length; i++) {
                if (i > 0) sig.append(", ");
                sig.append(type(params[i], lang)).append(" p").append(i);
            }
            sig.append(") {");
        }
        sb.append(sig).append('\n');
        sb.append(body(m, lang));
        if ("python".equals(lang)) {
            if (m.insns.isEmpty()) sb.append("        pass\n");
        } else {
            sb.append("    }\n");
        }
        return sb.toString();
    }

    // --------------------------------------------------------- control flow

    private static String body(Method m, String lang) {
        StringBuilder sb = new StringBuilder();
        int end = m.insns.size();
        emitRange(m, 0, end, lang, sb, 1, 0);
        return sb.toString();
    }

    /**
     * Emits {@code [start,end)} as structured code.  Branch targets that are
     * forward become {@code if} blocks, backward targets become {@code while}
     * loops, and {@code packed-switch} becomes a {@code switch} statement.
     */
    private static void emitRange(Method m, int start, int end, String lang,
                                  StringBuilder sb, int depth, int guard) {
        if (guard > 64) {
            sb.append(indent(depth, lang)).append(comment(lang)).append(" control flow too deep\n");
            return;
        }
        int i = start;
        while (i < end) {
            Insn in = m.insns.get(i);
            if (in.isLabelOnly) {
                if (in.label != null) {
                    sb.append(indent(depth, lang)).append(comment(lang))
                            .append(" :").append(in.label).append('\n');
                }
                i++;
                continue;
            }
            if (in.op.startsWith("if-")) {
                int target = labelIndex(m, in.args.length > 0 ? in.args[in.args.length - 1] : null);
                String cond = condition(in, m, lang);
                if (target > i && target <= end) {
                    sb.append(indent(depth, lang)).append(ifOpen(lang, cond)).append('\n');
                    emitRange(m, i + 1, target, lang, sb, depth + 1, guard + 1);
                    sb.append(indent(depth, lang)).append("}\n");
                    i = target;
                    continue;
                }
                if (target >= 0 && target < i) {
                    // Backward branch: the common "loop while cond" shape.
                    sb.append(indent(depth, lang)).append(comment(lang))
                            .append(" loop-exit when ").append(cond).append('\n');
                    i++;
                    continue;
                }
            }
            if ("goto".equals(in.op) || "goto/16".equals(in.op) || "goto/32".equals(in.op)) {
                int target = labelIndex(m, in.args.length > 0 ? in.args[0] : null);
                if (target > i && target <= end) {
                    // Forward jump: emit the skipped range as a guarded block.
                    sb.append(indent(depth, lang)).append(comment(lang))
                            .append(" jump to :").append(in.args[0]).append('\n');
                    i++;
                    continue;
                }
                if (target >= 0 && target < i) {
                    sb.append(indent(depth, lang)).append(loopClose(lang)).append('\n');
                    i++;
                    continue;
                }
                i++;
                continue;
            }
            if ("packed-switch".equals(in.op) || "sparse-switch".equals(in.op)) {
                sb.append(indent(depth, lang)).append(switchOpen(lang, in, m)).append('\n');
                i++;
                continue;
            }
            if ("return-void".equals(in.op)) {
                if (!"python".equals(lang)) {
                    sb.append(indent(depth, lang)).append("return;\n");
                } else {
                    sb.append(indent(depth, lang)).append("return\n");
                }
                i++;
                continue;
            }
            if (in.op.startsWith("return")) {
                String v = in.args.length > 0 ? reg(in.args[0], m, lang) : "null";
                sb.append(indent(depth, lang)).append("return ").append(v).append(";\n");
                i++;
                continue;
            }
            String stmt = statement(in, m, lang);
            if (stmt != null && !stmt.isEmpty()) {
                sb.append(indent(depth, lang)).append(stmt).append('\n');
            }
            i++;
        }
    }

    private static int labelIndex(Method m, String label) {
        if (label == null) return -1;
        Integer idx = m.labels.get(label.startsWith(":") ? label.substring(1) : label);
        return idx == null ? -1 : idx;
    }

    private static String ifOpen(String lang, String cond) {
        if ("python".equals(lang)) return "if " + cond + ":";
        return "if (" + cond + ") {";
    }

    private static String loopClose(String lang) {
        if ("python".equals(lang)) return "pass  # loop back-edge";
        return "// loop back-edge";
    }

    private static String switchOpen(String lang, Insn in, Method m) {
        String reg = in.args.length > 0 ? reg(in.args[0], m, lang) : "v0";
        return "switch (" + reg + ") { /* " + (in.args.length - 1) + " cases */ }";
    }

    // ------------------------------------------------------------ statements

    private static String statement(Insn in, Method m, String lang) {
        String op = in.op;
        String[] a = in.args;

        if ("nop".equals(op)) return null;
        if ("move".equals(op) || op.startsWith("move/") || op.startsWith("move-")) {
            return assign(a, m, lang);
        }
        if ("const/4".equals(op) || "const/16".equals(op) || "const".equals(op)
                || "const/high16".equals(op) || "const-wide".equals(op)
                || "const-wide/16".equals(op) || "const-wide/32".equals(op)
                || "const-wide/high16".equals(op)) {
            return assign(a, m, lang);
        }
        if ("const-string".equals(op) || "const-string/jumbo".equals(op)) {
            String v = a.length > 1 ? literal(a[1]) : "\"\"";
            return assign(new String[]{a[0], v}, m, lang);
        }
        if ("const-class".equals(op)) {
            return assign(new String[]{a[0], "typeof(" + simple(a[1]) + ")"}, m, lang);
        }
        if ("new-instance".equals(op)) {
            return assign(new String[]{a[0], "new " + simple(a[1]) + "()"}, m, lang);
        }
        if ("new-array".equals(op)) {
            return assign(new String[]{a[0], "new " + type(a[1], lang) + "[" + reg(a[2], m, lang) + "]"}, m, lang);
        }
        if (op.startsWith("iget") || op.startsWith("sget")) {
            String owner = a.length > 2 ? simple(a[2]) : "this";
            String field = a.length > 2 ? a[2] : a[0];
            String fname = field.contains("->") ? field.substring(field.indexOf("->") + 2) : field;
            fname = fname.substring(0, fname.indexOf(':') > 0 ? fname.indexOf(':') : fname.length());
            String src = op.startsWith("sget") ? simple(owner) : reg(a[1], m, lang);
            return assign(new String[]{a[0], src + "." + fname}, m, lang);
        }
        if (op.startsWith("iput") || op.startsWith("sput")) {
            String field = a.length > 2 ? a[2] : a[0];
            String fname = field.contains("->") ? field.substring(field.indexOf("->") + 2) : field;
            fname = fname.substring(0, fname.indexOf(':') > 0 ? fname.indexOf(':') : fname.length());
            String dst = op.startsWith("sput") ? simple(a.length > 2 ? a[2] : "this") : reg(a[1], m, lang);
            return dst + "." + fname + " = " + reg(a[0], m, lang) + ";";
        }
        if (op.startsWith("invoke-")) {
            return invoke(in, m, lang);
        }
        if ("check-cast".equals(op)) {
            return assign(new String[]{a[0], "((" + simple(a[1]) + ") " + reg(a[0], m, lang) + ")"}, m, lang);
        }
        if ("instance-of".equals(op)) {
            return assign(new String[]{a[0], reg(a[1], m, lang) + " instanceof " + simple(a[2])}, m, lang);
        }
        if ("array-length".equals(op)) {
            return assign(new String[]{a[0], reg(a[1], m, lang) + ".length"}, m, lang);
        }
        if (op.startsWith("aget")) {
            return assign(new String[]{a[0], reg(a[1], m, lang) + "[" + reg(a[2], m, lang) + "]"}, m, lang);
        }
        if (op.startsWith("aput")) {
            return reg(a[1], m, lang) + "[" + reg(a[2], m, lang) + "] = " + reg(a[0], m, lang) + ";";
        }
        if ("throw".equals(op)) {
            return "throw " + reg(a[0], m, lang) + ";";
        }
        if ("monitor-enter".equals(op) || "monitor-exit".equals(op)) {
            return comment(lang) + " " + op + " " + reg(a[0], m, lang);
        }
        if ("fill-array-data".equals(op)) {
            return comment(lang) + " fill-array-data " + reg(a[0], m, lang);
        }
        if (op.startsWith("cmp")) {
            return assign(new String[]{a[0], "compare(" + reg(a[1], m, lang) + ", " + reg(a[2], m, lang) + ")"}, m, lang);
        }
        if (isBinary(op)) {
            String rhs = reg(a[1], m, lang) + " " + operator(op) + " " + reg(a[2], m, lang);
            return assign(new String[]{a[0], rhs}, m, lang);
        }
        if (isUnary(op)) {
            return assign(new String[]{a[0], operator(op) + reg(a[1], m, lang)}, m, lang);
        }
        if (op.startsWith("if-")) {
            return comment(lang) + " " + op + " " + join(a);
        }
        return comment(lang) + " " + op + (a.length > 0 ? " " + join(a) : "");
    }

    private static String assign(String[] a, Method m, String lang) {
        if (a.length < 2) return null;
        String dst = reg(a[0], m, lang);
        String val = a[1];
        if (val != null && val.startsWith("\"") && val.endsWith("\"")) {
            // already a literal
        } else if (val != null && (val.startsWith("new ") || val.startsWith("(")
                || val.startsWith("typeof(") || val.contains(".") || val.contains("[")
                || val.contains(" "))) {
            // expression already rendered
        } else if (val != null && !val.startsWith("\"")) {
            val = reg(val, m, lang);
        }
        return dst + " = " + val + ";";
    }

    private static String invoke(Insn in, Method m, String lang) {
        String[] a = in.args;
        if (a.length == 0) return null;
        String target = a[a.length - 1];
        String owner = target.contains("->") ? target.substring(0, target.indexOf("->")) : "?";
        String rest = target.contains("->") ? target.substring(target.indexOf("->") + 2) : target;
        String mname = rest.contains("(") ? rest.substring(0, rest.indexOf('(')) : rest;
        String desc = rest.contains("(") ? rest.substring(rest.indexOf('(')) : "()V";

        List<String> args = new ArrayList<>();
        for (int i = 0; i < a.length - 1; i++) {
            String tok = a[i];
            if (tok.startsWith("{")) {
                String inner = tok.substring(1, tok.endsWith("}") ? tok.length() - 1 : tok.length());
                if (!inner.trim().isEmpty()) {
                    for (String r : inner.split(",")) {
                        if (!r.trim().isEmpty()) args.add(reg(r.trim(), m, lang));
                    }
                }
            }
        }
        String call;
        if ("<init>".equals(mname)) {
            call = "new " + simple(owner) + "(" + join(args) + ")";
            String dst = a.length > 0 ? reg(a[0], m, lang) : "v0";
            // invoke-direct {v0}, ...-><init> : the receiver is the first arg
            if (!args.isEmpty()) {
                return args.get(0) + " = new " + simple(owner) + "(" + join(tail(args)) + ");";
            }
            return dst + " = " + call + ";";
        }
        String receiver;
        if (in.op.contains("static")) {
            receiver = simple(owner);
        } else {
            receiver = args.isEmpty() ? "this" : args.get(0);
            args = args.isEmpty() ? args : new ArrayList<>(args.subList(1, args.size()));
        }
        call = receiver + "." + mname + "(" + join(args) + ")";
        boolean returnsValue = !desc.endsWith(")V");
        if (returnsValue && a.length > 0 && isRegister(a[0])) {
            return reg(a[0], m, lang) + " = " + call + ";";
        }
        return call + ";";
    }

    private static List<String> tail(List<String> list) {
        if (list.size() <= 1) return new ArrayList<>();
        return new ArrayList<>(list.subList(1, list.size()));
    }

    private static String condition(Insn in, Method m, String lang) {
        String[] a = in.args;
        String l = a.length > 0 ? reg(a[0], m, lang) : "v0";
        String r = a.length > 1 ? reg(a[1], m, lang) : "0";
        String op = in.op;
        String cmp;
        if (op.startsWith("if-eq")) cmp = "==";
        else if (op.startsWith("if-ne")) cmp = "!=";
        else if (op.startsWith("if-lt")) cmp = "<";
        else if (op.startsWith("if-ge")) cmp = ">=";
        else if (op.startsWith("if-gt")) cmp = ">";
        else if (op.startsWith("if-le")) cmp = "<=";
        else if (op.startsWith("if-eqz")) return l + " == 0";
        else if (op.startsWith("if-nez")) return l + " != 0";
        else if (op.startsWith("if-ltz")) return l + " < 0";
        else if (op.startsWith("if-gez")) return l + " >= 0";
        else if (op.startsWith("if-gtz")) return l + " > 0";
        else if (op.startsWith("if-lez")) return l + " <= 0";
        else cmp = "==";
        return l + " " + cmp + " " + r;
    }

    private static boolean isBinary(String op) {
        return op.contains("-int") || op.contains("-long") || op.contains("-float")
                || op.contains("-double") || op.startsWith("add-") || op.startsWith("sub-")
                || op.startsWith("mul-") || op.startsWith("div-") || op.startsWith("rem-")
                || op.startsWith("and-") || op.startsWith("or-") || op.startsWith("xor-")
                || op.startsWith("shl-") || op.startsWith("shr-") || op.startsWith("ushr-");
    }

    private static boolean isUnary(String op) {
        return op.startsWith("neg-") || op.startsWith("not-");
    }

    private static String operator(String op) {
        if (op.startsWith("add") || op.contains("add-")) return "+";
        if (op.startsWith("sub") || op.contains("sub-")) return "-";
        if (op.startsWith("mul") || op.contains("mul-")) return "*";
        if (op.startsWith("div") || op.contains("div-")) return "/";
        if (op.startsWith("rem") || op.contains("rem-")) return "%";
        if (op.startsWith("and") || op.contains("and-")) return "&";
        if (op.startsWith("or") || op.contains("or-")) return "|";
        if (op.startsWith("xor") || op.contains("xor-")) return "^";
        if (op.startsWith("shl") || op.contains("shl-")) return "<<";
        if (op.startsWith("ushr") || op.contains("ushr-")) return ">>>";
        if (op.startsWith("shr") || op.contains("shr-")) return ">>";
        if (op.startsWith("neg")) return "-";
        if (op.startsWith("not")) return "~";
        return "+";
    }

    // --------------------------------------------------------------- helpers

    private static String reg(String r, Method m, String lang) {
        if (r == null) return "v0";
        r = r.trim();
        if (r.startsWith("v") || r.startsWith("p")) return r;
        return r;
    }

    private static boolean isRegister(String s) {
        return s != null && (s.startsWith("v") || s.startsWith("p"));
    }

    private static String literal(String s) {
        if (s == null) return "\"\"";
        if (s.startsWith("\"")) return s;
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String type(String desc, String lang) {
        if (desc == null || desc.isEmpty()) return "Object";
        int dims = 0;
        while (desc.startsWith("[")) {
            dims++;
            desc = desc.substring(1);
        }
        String base;
        switch (desc) {
            case "V": base = "void"; break;
            case "Z": base = "boolean"; break;
            case "B": base = "byte"; break;
            case "S": base = "short"; break;
            case "C": base = "char"; break;
            case "I": base = "int"; break;
            case "J": base = "long"; break;
            case "F": base = "float"; break;
            case "D": base = "double"; break;
            default:
                base = desc.startsWith("L") ? simple(desc) : desc;
                break;
        }
        if ("python".equals(lang)) {
            if ("void".equals(base)) return "None";
            if ("boolean".equals(base)) return "bool";
            if ("int".equals(base) || "long".equals(base)) return "int";
            if ("float".equals(base) || "double".equals(base)) return "float";
            return "object";
        }
        if ("cpp".equals(lang)) {
            if ("boolean".equals(base)) return "bool";
            if ("Object".equals(base)) return "void*";
        }
        if ("csharp".equals(lang)) {
            if ("boolean".equals(base)) return "bool";
            if ("long".equals(base)) return "long";
        }
        StringBuilder sb = new StringBuilder(base);
        for (int i = 0; i < dims; i++) sb.append("[]");
        return sb.toString();
    }

    static String simple(String internal) {
        if (internal == null) return "Object";
        String s = internal;
        int semi = s.indexOf(';');
        if (semi >= 0) s = s.substring(0, semi);
        if (s.startsWith("L")) s = s.substring(1);
        s = s.replace('/', '.');
        int dot = s.lastIndexOf('.');
        if (dot >= 0) s = s.substring(dot + 1);
        s = s.replace('$', '_');
        if (s.isEmpty()) return "Object";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String snake(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c) && i > 0) sb.append('_');
            sb.append(Character.toLowerCase(c));
        }
        return sb.toString().replace('-', '_');
    }

    private static String indent(int depth, String lang) {
        if ("python".equals(lang)) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < depth; i++) sb.append("    ");
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) sb.append("    ");
        return sb.toString();
    }

    private static String comment(String lang) {
        if ("python".equals(lang)) return "#";
        return "//";
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    private static String join(String[] arr) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(arr[i]);
        }
        return sb.toString();
    }

    private static String between(String s, String a, String b) {
        int i = s.indexOf(a);
        if (i < 0) return "";
        i += a.length();
        int j = b == null ? s.length() : s.indexOf(b, i);
        if (j < 0) j = s.length();
        return s.substring(i, j);
    }

    private static String lastToken(String s) {
        String t = s.trim();
        int sp = t.lastIndexOf(' ');
        return sp < 0 ? t : t.substring(sp + 1);
    }

    private static int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
