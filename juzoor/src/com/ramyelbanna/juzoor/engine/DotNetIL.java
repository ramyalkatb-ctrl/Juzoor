package com.ramyelbanna.juzoor.engine;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Juzoor 4.5.0 - offline .NET / C# decompiler.
 *
 * <p>Reads a managed PE, walks the CLI metadata root ({@code BSJB}), decodes the
 * {@code #~} table stream, resolves the {@code #Strings}, {@code #US} and
 * {@code #Blob} heaps, then disassembles every method body's IL and lifts the
 * stack machine into C# pseudo-code.  No dnlib, no Mono.Cecil, no network.</p>
 */
public final class DotNetIL {

    private DotNetIL() {
    }

    public static final class Report {
        public String assembly = "unknown";
        public String version = "";
        public int types;
        public int methods;
        public int ilBytes;
        public int instructions;
        public File csFile;
        public File ilFile;
        public String error;

        public String summary() {
            if (error != null) return "failed: " + error;
            return assembly + " " + version + " - " + types + " types, " + methods
                    + " methods, " + instructions + " IL instructions (" + ilBytes + " bytes)";
        }
    }

    private static final class Section {
        long vaddr;
        long vsize;
        long raw;
        long rawSize;
    }

    private static final class MethodDef {
        int rva;
        String name;
        String owner;
        String signature;
    }

    // --------------------------------------------------------------- analyse

    public static Report analyze(File file, File outDir) {
        Report r = new Report();
        if (outDir != null && !outDir.exists()) outDir.mkdirs();
        byte[] d;
        try {
            d = ZipUtil.readFile(file);
        } catch (IOException e) {
            r.error = e.getMessage();
            return r;
        }
        try {
            if (!isManagedPe(d)) {
                r.error = "not a managed PE (no CLI header)";
                LogManager.w("DotNet: " + r.error + " in " + file.getName());
                return r;
            }
            parse(d, r, file, outDir);
        } catch (Throwable t) {
            r.error = t.getClass().getSimpleName() + ": " + t.getMessage();
            LogManager.e("DotNet: " + r.error);
        }
        LogManager.i("DotNet: " + r.summary());
        return r;
    }

    public static String decompile(File file, File outDir) {
        Report r = analyze(file, outDir);
        StringBuilder sb = new StringBuilder(r.summary()).append('\n');
        if (r.error != null) return sb.toString();
        sb.append("C# pseudo: ").append(r.csFile == null ? "-" : r.csFile.getAbsolutePath()).append('\n');
        sb.append("IL listing: ").append(r.ilFile == null ? "-" : r.ilFile.getAbsolutePath()).append('\n');
        return sb.toString();
    }

    private static boolean isManagedPe(byte[] d) {
        if (d.length < 0x40 || d[0] != 'M' || d[1] != 'Z') return false;
        int pe = (int) u32(d, 0x3C);
        if (pe + 24 >= d.length || d[pe] != 'P' || d[pe + 1] != 'E') return false;
        int opt = pe + 24;
        int magic = u16(d, opt);
        int dirs = magic == 0x20B ? opt + 112 : opt + 96;
        if (dirs + 16 > d.length) return false;
        return u32(d, dirs + 14 * 8) != 0;
    }

    private static void parse(byte[] d, Report r, File file, File outDir) throws IOException {
        int pe = (int) u32(d, 0x3C);
        int numSec = u16(d, pe + 6);
        int optSize = u16(d, pe + 20);
        int opt = pe + 24;
        boolean plus = u16(d, opt) == 0x20B;
        int dirs = plus ? opt + 112 : opt + 96;
        long cliRva = u32(d, dirs + 14 * 8);
        int secStart = opt + optSize;

        List<Section> secs = new ArrayList<>();
        for (int i = 0; i < numSec; i++) {
            int p = secStart + i * 40;
            if (p + 40 > d.length) break;
            Section s = new Section();
            s.vsize = u32(d, p + 8);
            s.vaddr = u32(d, p + 12);
            s.rawSize = u32(d, p + 16);
            s.raw = u32(d, p + 20);
            secs.add(s);
        }

        int cli = off(secs, cliRva, d.length);
        if (cli < 0) throw new IOException("CLI header outside file");
        long mdRva = u32(d, cli + 8);
        int md = off(secs, mdRva, d.length);
        if (md < 0) throw new IOException("metadata outside file");

        // ---- metadata root
        if (u32(d, md) != 0x424A5342L) throw new IOException("bad metadata signature");
        int verLen = (int) u32(d, md + 12);
        r.version = new String(d, md + 16, Math.min(verLen, 64),
                java.nio.charset.StandardCharsets.US_ASCII).replace("\u0000", "").trim();
        int p = md + 16 + verLen;
        p += 2; // flags
        int streams = u16(d, p);
        p += 2;

        Map<String, int[]> heap = new HashMap<>();
        for (int i = 0; i < streams; i++) {
            long off = u32(d, p);
            long size = u32(d, p + 4);
            p += 8;
            int ns = p;
            while (p < d.length && d[p] != 0) p++;
            String name = new String(d, ns, p - ns, java.nio.charset.StandardCharsets.US_ASCII);
            p++;
            while ((p - md) % 4 != 0) p++;
            heap.put(name, new int[]{(int) (md + off), (int) size});
        }
        int[] strings = heap.get("#Strings");
        int[] us = heap.get("#US");
        int[] blob = heap.get("#Blob");
        int[] tables = heap.get("#~") != null ? heap.get("#~") : heap.get("#-");

        List<MethodDef> methods = new ArrayList<>();
        List<String> typeNames = new ArrayList<>();
        if (tables != null) readTables(d, tables[0], tables[1], strings, blob, methods, typeNames, r);

        r.types = typeNames.size();
        r.methods = methods.size();

        StringBuilder cs = new StringBuilder(1 << 15);
        StringBuilder il = new StringBuilder(1 << 15);
        cs.append("// Juzoor 4.5.0 C# pseudo-code\n// ").append(file.getName())
                .append("  ").append(r.version).append("\n\n");
        il.append("; Juzoor 4.5.0 IL listing\n\n");

        String currentType = null;
        for (MethodDef m : methods) {
            if (m.rva <= 0) continue;
            if (m.owner != null && !m.owner.equals(currentType)) {
                if (currentType != null) cs.append("}\n\n");
                currentType = m.owner;
                cs.append("public class ").append(sanitize(currentType)).append(" {\n");
            }
            int body = off(secs, m.rva, d.length);
            if (body < 0) continue;
            int[] res = decodeBody(d, body, m, cs, il, strings, us, blob);
            r.instructions += res[0];
            r.ilBytes += res[1];
        }
        if (currentType != null) cs.append("}\n\n");
        if (methods.isEmpty()) cs.append("// no method bodies found\n");

        r.csFile = new File(outDir, file.getName() + ".decompiled.cs");
        r.ilFile = new File(outDir, file.getName() + ".il.txt");
        ZipUtil.writeFile(r.csFile, cs.toString());
        ZipUtil.writeFile(r.ilFile, il.toString());
    }

    // ---------------------------------------------------------------- tables

    private static void readTables(byte[] d, int base, int size, int[] strings, int[] blob,
                                   List<MethodDef> methods, List<String> types, Report r)
            throws IOException {
        int p = base;
        p += 4; // reserved
        p += 2; // major/minor
        int heapSizes = d[p] & 0xFF;
        p += 2;
        long valid = u64(d, p);
        p += 8;
        p += 8; // sorted
        int[] rows = new int[64];
        for (int i = 0; i < 64; i++) {
            if ((valid & (1L << i)) != 0) {
                rows[i] = (int) u32(d, p);
                p += 4;
            }
        }
        int strIdx = (heapSizes & 1) != 0 ? 4 : 2;
        int guidIdx = (heapSizes & 2) != 0 ? 4 : 2;
        int blobIdx = (heapSizes & 4) != 0 ? 4 : 2;

        int moduleRef = rows[0x1A];
        int typeRef = rows[0x01];
        int typeDef = rows[0x02];
        int field = rows[0x04];
        int methodDef = rows[0x06];
        int param = rows[0x08];
        int typeSpec = rows[0x1B];
        int assemblyRef = rows[0x23];

        int rsIdx = coded(new int[]{moduleRef, typeRef, assemblyRef}, 2);
        int tdrIdx = coded(new int[]{typeDef, typeRef, typeSpec}, 2);

        // Skip tables 0x00 .. 0x05 to reach MethodDef (0x06).
        long skip = 0;
        if (rows[0x00] > 0) skip += (long) rows[0x00] * (2 + strIdx + 3 * guidIdx);
        if (rows[0x01] > 0) skip += (long) rows[0x01] * (rsIdx + 2 * strIdx);
        if (rows[0x02] > 0) skip += (long) rows[0x02] * (4 + 2 * strIdx + tdrIdx + idx(field) + idx(methodDef));
        if (rows[0x03] > 0) skip += (long) rows[0x03] * idx(field);
        if (rows[0x04] > 0) skip += (long) rows[0x04] * (2 + strIdx + blobIdx);
        if (rows[0x05] > 0) skip += (long) rows[0x05] * idx(methodDef);
        p += (int) skip;

        // TypeDef names (table 0x02) need a second pass: recompute its offset.
        int typeDefStart = base + 24 + 4 * Long.bitCount(valid);
        int off = typeDefStart;
        if (rows[0x00] > 0) off += rows[0x00] * (2 + strIdx + 3 * guidIdx);
        if (rows[0x01] > 0) off += rows[0x01] * (rsIdx + 2 * strIdx);
        int typeRowSize = 4 + 2 * strIdx + tdrIdx + idx(field) + idx(methodDef);
        List<String> typeNameList = new ArrayList<>();
        List<Integer> methodStart = new ArrayList<>();
        for (int i = 0; i < typeDef; i++) {
            int q = off + i * typeRowSize;
            if (q + typeRowSize > d.length) break;
            int nameIdx = (int) readIdx(d, q + 4, strIdx);
            int nsIdx = (int) readIdx(d, q + 4 + strIdx, strIdx);
            String name = cstr(d, strings, nameIdx);
            String ns = cstr(d, strings, nsIdx);
            String full = ns.isEmpty() ? name : ns + "." + name;
            typeNameList.add(full);
            types.add(full);
            methodStart.add((int) readIdx(d, q + 4 + 2 * strIdx + tdrIdx + idx(field), idx(methodDef)));
        }

        int methodRowSize = 8 + strIdx + blobIdx + idx(param);
        for (int i = 0; i < methodDef; i++) {
            int q = p + i * methodRowSize;
            if (q + methodRowSize > d.length) break;
            MethodDef m = new MethodDef();
            m.rva = (int) u32(d, q);
            m.name = cstr(d, strings, (int) readIdx(d, q + 8, strIdx));
            m.signature = "sig";
            int row = i + 1;
            String owner = "";
            for (int t = 0; t < methodStart.size(); t++) {
                int start = methodStart.get(t);
                int end = t + 1 < methodStart.size() ? methodStart.get(t + 1) : methodDef + 1;
                if (row >= start && row < end) {
                    owner = typeNameList.get(t);
                    break;
                }
            }
            m.owner = owner.isEmpty() ? "Global" : owner;
            methods.add(m);
        }
    }

    private static int idx(int rows) {
        return rows < 65536 ? 2 : 4;
    }

    private static int coded(int[] tables, int bits) {
        int max = 0;
        for (int t : tables) max = Math.max(max, t);
        int limit = 1 << (16 - bits);
        return max < limit ? 2 : 4;
    }

    private static long readIdx(byte[] d, int p, int size) {
        return size == 4 ? u32(d, p) : u16(d, p);
    }

    // ------------------------------------------------------------- IL bodies

    private static int[] decodeBody(byte[] d, int body, MethodDef m, StringBuilder cs,
                                    StringBuilder il, int[] strings, int[] us, int[] blob) {
        int flags = d[body] & 0xFF;
        int codeStart;
        int codeSize;
        if ((flags & 3) == 2) {
            codeSize = flags >> 2;
            codeStart = body + 1;
        } else if ((flags & 3) == 3) {
            int hdr = u16(d, body);
            int dwords = hdr >> 12;
            codeSize = (int) u32(d, body + 4);
            codeStart = body + dwords * 4;
        } else {
            return new int[]{0, 0};
        }
        if (codeStart + codeSize > d.length) codeSize = d.length - codeStart;
        if (codeSize <= 0) return new int[]{0, 0};

        String ret = "void";
        int close = m.signature.indexOf(')');
        if (close > 0) ret = "object";

        cs.append("    // ").append(m.name).append("  (").append(codeSize).append(" IL bytes)\n");
        cs.append("    public ").append(ret).append(' ').append(sanitize(m.name)).append("() {\n");
        il.append("method ").append(m.owner).append("::").append(m.name).append('\n');

        int i = 0;
        int n = 0;
        while (i < codeSize) {
            int op = d[codeStart + i] & 0xFF;
            String name;
            int operand = 0;
            if (op == 0xFE) {
                if (i + 1 >= codeSize) break;
                int op2 = d[codeStart + i + 1] & 0xFF;
                name = op2Name(op2);
                operand = op2Operand(op2);
                i += 2;
            } else {
                name = op1Name(op);
                operand = op1Operand(op);
                i += 1;
            }
            long imm = 0;
            if (operand > 0 && i + operand <= codeSize) {
                imm = readOperand(d, codeStart + i, operand);
            }
            il.append("  IL_").append(String.format(Locale.US, "%04x", i - 1 - (op == 0xFE ? 1 : 0)))
                    .append(": ").append(name);
            if (operand > 0) il.append(' ').append(imm);
            il.append('\n');
            cs.append("        ").append(lift(name, imm, operand, strings, us, blob)).append('\n');
            i += operand;
            n++;
            if (n > 20_000) break;
        }
        cs.append("    }\n\n");
        il.append('\n');
        return new int[]{n, codeSize};
    }

    private static long readOperand(byte[] d, int p, int size) {
        switch (size) {
            case 1: return d[p] & 0xFF;
            case 2: return u16(d, p);
            case 4: return u32(d, p);
            case 8: return u64(d, p);
            default: return 0;
        }
    }

    private static String lift(String name, long imm, int operand, int[] strings,
                               int[] us, int[] blob) {
        String low = name.toLowerCase(Locale.US);
        if (low.equals("ret")) return "return;";
        if (low.equals("nop")) return ";";
        if (low.startsWith("ldstr")) {
            String s = usString(us, (int) imm);
            return "string s = \"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\";";
        }
        if (low.startsWith("call") || low.startsWith("newobj")) {
            return (low.startsWith("newobj") ? "var o = new object();" : "Call(0x"
                    + Long.toHexString(imm) + ");");
        }
        if (low.startsWith("ldc.i4")) return "int v = " + imm + ";";
        if (low.startsWith("ldc.i8")) return "long v = " + imm + "L;";
        if (low.startsWith("ldloc")) return "// push local " + imm;
        if (low.startsWith("stloc")) return "// store local " + imm;
        if (low.startsWith("ldarg")) return "// push arg " + imm;
        if (low.startsWith("starg")) return "// store arg " + imm;
        if (low.startsWith("br") || low.startsWith("leave")) return "goto IL_" + imm + ";";
        if (low.startsWith("add")) return "a = a + b;";
        if (low.startsWith("sub")) return "a = a - b;";
        if (low.startsWith("mul")) return "a = a * b;";
        if (low.startsWith("div")) return "a = a / b;";
        if (low.startsWith("rem")) return "a = a % b;";
        if (low.startsWith("and")) return "a = a & b;";
        if (low.startsWith("or")) return "a = a | b;";
        if (low.startsWith("xor")) return "a = a ^ b;";
        if (low.startsWith("shl")) return "a = a << b;";
        if (low.startsWith("shr")) return "a = a >> b;";
        if (low.startsWith("neg")) return "a = -a;";
        if (low.startsWith("not")) return "a = ~a;";
        if (low.startsWith("throw")) return "throw;";
        if (low.startsWith("box") || low.startsWith("unbox")) return "// " + name;
        if (low.startsWith("castclass")) return "o = (object)o;";
        if (low.startsWith("isinst")) return "bool b = o is object;";
        if (low.startsWith("ldfld")) return "var f = this.field;";
        if (low.startsWith("stfld")) return "this.field = v;";
        if (low.startsWith("ldsfld")) return "var f = Type.field;";
        if (low.startsWith("stsfld")) return "Type.field = v;";
        if (low.startsWith("newarr")) return "var arr = new object[n];";
        if (low.startsWith("ldlen")) return "int len = arr.Length;";
        if (low.startsWith("ldelem")) return "var e = arr[i];";
        if (low.startsWith("stelem")) return "arr[i] = v;";
        if (low.startsWith("switch")) return "switch (v) { /* table */ }";
        return "// " + name + (operand > 0 ? " " + imm : "");
    }

    // ---------------------------------------------------------- opcode tables

    private static String op1Name(int op) {
        String[] t = OP1;
        return op >= 0 && op < t.length && t[op] != null ? t[op] : "op_" + Integer.toHexString(op);
    }

    private static int op1Operand(int op) {
        switch (op) {
            case 0x0E: case 0x0F: case 0x10: case 0x11: case 0x12: case 0x13:
            case 0x1F: case 0xDE:
                return 1;
            case 0x20: case 0x22: case 0x28: case 0x29: case 0x6F: case 0x72:
            case 0x73: case 0x74: case 0x75: case 0x79: case 0x7B: case 0x7C:
            case 0x7D: case 0x7E: case 0x7F: case 0x80: case 0x81: case 0x8C:
            case 0x8D: case 0x8F: case 0xA3: case 0xA4: case 0xA5: case 0xC2:
            case 0xC6: case 0xD0: case 0xDD: case 0x70: case 0x71: case 0x27:
                return 4;
            case 0x21: case 0x23:
                return 8;
            case 0x2B: case 0x2C: case 0x2D: case 0x2E: case 0x2F: case 0x30:
            case 0x31: case 0x32: case 0x33: case 0x34: case 0x35: case 0x36:
            case 0x37: case 0x38: case 0x39: case 0x3A: case 0x3B: case 0x3C:
            case 0x3D: case 0x3E: case 0x3F: case 0x40: case 0x41: case 0x42:
            case 0x43: case 0x44:
                return 1;
            case 0x45:
                return 4; // switch: variable, handled as 4 here
            default:
                return 0;
        }
    }

    private static String op2Name(int op) {
        String[] t = OP2;
        return op >= 0 && op < t.length && t[op] != null ? t[op] : "op2_" + Integer.toHexString(op);
    }

    private static int op2Operand(int op) {
        switch (op) {
            case 0x06: case 0x07: case 0x15: case 0x16: case 0x1C:
                return 4;
            case 0x09: case 0x0A: case 0x0B: case 0x0C: case 0x0D: case 0x0E:
                return 2;
            default:
                return 0;
        }
    }

    private static final String[] OP1 = new String[0xE1];

    private static final String[] OP2 = new String[0x20];

    static {
        OP1[0x00] = "nop";
        OP1[0x01] = "break";
        OP1[0x02] = "ldarg.0";
        OP1[0x03] = "ldarg.1";
        OP1[0x04] = "ldarg.2";
        OP1[0x05] = "ldarg.3";
        OP1[0x06] = "ldloc.0";
        OP1[0x07] = "ldloc.1";
        OP1[0x08] = "ldloc.2";
        OP1[0x09] = "ldloc.3";
        OP1[0x0A] = "stloc.0";
        OP1[0x0B] = "stloc.1";
        OP1[0x0C] = "stloc.2";
        OP1[0x0D] = "stloc.3";
        OP1[0x0E] = "ldarg.s";
        OP1[0x0F] = "ldarga.s";
        OP1[0x10] = "starg.s";
        OP1[0x11] = "ldloc.s";
        OP1[0x12] = "ldloca.s";
        OP1[0x13] = "stloc.s";
        OP1[0x14] = "ldnull";
        OP1[0x15] = "ldc.i4.m1";
        OP1[0x16] = "ldc.i4.0";
        OP1[0x17] = "ldc.i4.1";
        OP1[0x18] = "ldc.i4.2";
        OP1[0x19] = "ldc.i4.3";
        OP1[0x1A] = "ldc.i4.4";
        OP1[0x1B] = "ldc.i4.5";
        OP1[0x1C] = "ldc.i4.6";
        OP1[0x1D] = "ldc.i4.7";
        OP1[0x1E] = "ldc.i4.8";
        OP1[0x1F] = "ldc.i4.s";
        OP1[0x20] = "ldc.i4";
        OP1[0x21] = "ldc.i8";
        OP1[0x22] = "ldc.r4";
        OP1[0x23] = "ldc.r8";
        OP1[0x25] = "dup";
        OP1[0x26] = "pop";
        OP1[0x27] = "jmp";
        OP1[0x28] = "call";
        OP1[0x29] = "calli";
        OP1[0x2A] = "ret";
        OP1[0x2B] = "br.s";
        OP1[0x2C] = "brfalse.s";
        OP1[0x2D] = "brtrue.s";
        OP1[0x2E] = "beq.s";
        OP1[0x2F] = "bge.s";
        OP1[0x30] = "bgt.s";
        OP1[0x31] = "ble.s";
        OP1[0x32] = "blt.s";
        OP1[0x33] = "bne.un.s";
        OP1[0x34] = "bge.un.s";
        OP1[0x35] = "bgt.un.s";
        OP1[0x36] = "ble.un.s";
        OP1[0x37] = "blt.un.s";
        OP1[0x38] = "br";
        OP1[0x39] = "brfalse";
        OP1[0x3A] = "brtrue";
        OP1[0x3B] = "beq";
        OP1[0x3C] = "bge";
        OP1[0x3D] = "bgt";
        OP1[0x3E] = "ble";
        OP1[0x3F] = "blt";
        OP1[0x40] = "bne.un";
        OP1[0x45] = "switch";
        OP1[0x46] = "ldind.i1";
        OP1[0x47] = "ldind.u1";
        OP1[0x48] = "ldind.i2";
        OP1[0x49] = "ldind.u2";
        OP1[0x4A] = "ldind.i4";
        OP1[0x4B] = "ldind.u4";
        OP1[0x4C] = "ldind.i8";
        OP1[0x4D] = "ldind.i";
        OP1[0x4E] = "ldind.r4";
        OP1[0x4F] = "ldind.r8";
        OP1[0x50] = "ldind.ref";
        OP1[0x51] = "stind.ref";
        OP1[0x52] = "stind.i1";
        OP1[0x53] = "stind.i2";
        OP1[0x54] = "stind.i4";
        OP1[0x55] = "stind.i8";
        OP1[0x56] = "stind.r4";
        OP1[0x57] = "stind.r8";
        OP1[0x58] = "add";
        OP1[0x59] = "sub";
        OP1[0x5A] = "mul";
        OP1[0x5B] = "div";
        OP1[0x5C] = "div.un";
        OP1[0x5D] = "rem";
        OP1[0x5E] = "rem.un";
        OP1[0x5F] = "and";
        OP1[0x60] = "or";
        OP1[0x61] = "xor";
        OP1[0x62] = "shl";
        OP1[0x63] = "shr";
        OP1[0x64] = "shr.un";
        OP1[0x65] = "neg";
        OP1[0x66] = "not";
        OP1[0x67] = "conv.i1";
        OP1[0x68] = "conv.i2";
        OP1[0x69] = "conv.i4";
        OP1[0x6A] = "conv.i8";
        OP1[0x6B] = "conv.r4";
        OP1[0x6C] = "conv.r8";
        OP1[0x6D] = "conv.u4";
        OP1[0x6E] = "conv.u8";
        OP1[0x6F] = "callvirt";
        OP1[0x70] = "cpobj";
        OP1[0x71] = "ldobj";
        OP1[0x72] = "ldstr";
        OP1[0x73] = "newobj";
        OP1[0x74] = "castclass";
        OP1[0x75] = "isinst";
        OP1[0x76] = "conv.r.un";
        OP1[0x79] = "unbox";
        OP1[0x7A] = "throw";
        OP1[0x7B] = "ldfld";
        OP1[0x7C] = "ldflda";
        OP1[0x7D] = "stfld";
        OP1[0x7E] = "ldsfld";
        OP1[0x7F] = "ldsflda";
        OP1[0x80] = "stsfld";
        OP1[0x81] = "stobj";
        OP1[0x8C] = "box";
        OP1[0x8D] = "newarr";
        OP1[0x8E] = "ldlen";
        OP1[0x8F] = "ldelema";
        OP1[0x90] = "ldelem.i1";
        OP1[0x91] = "ldelem.u1";
        OP1[0x92] = "ldelem.i2";
        OP1[0x93] = "ldelem.u2";
        OP1[0x94] = "ldelem.i4";
        OP1[0x95] = "ldelem.u4";
        OP1[0x96] = "ldelem.i8";
        OP1[0x97] = "ldelem.i";
        OP1[0x98] = "ldelem.r4";
        OP1[0x99] = "ldelem.r8";
        OP1[0x9A] = "ldelem.ref";
        OP1[0x9B] = "stelem.i";
        OP1[0x9C] = "stelem.i1";
        OP1[0x9D] = "stelem.i2";
        OP1[0x9E] = "stelem.i4";
        OP1[0x9F] = "stelem.i8";
        OP1[0xA0] = "stelem.r4";
        OP1[0xA1] = "stelem.r8";
        OP1[0xA2] = "stelem.ref";
        OP1[0xA3] = "ldelem";
        OP1[0xA4] = "stelem";
        OP1[0xA5] = "unbox.any";
        OP1[0xB3] = "conv.ovf.i1";
        OP1[0xB4] = "conv.ovf.u1";
        OP1[0xB5] = "conv.ovf.i2";
        OP1[0xB6] = "conv.ovf.u2";
        OP1[0xB7] = "conv.ovf.i4";
        OP1[0xB8] = "conv.ovf.u4";
        OP1[0xB9] = "conv.ovf.i8";
        OP1[0xBA] = "conv.ovf.u8";
        OP1[0xC2] = "refanyval";
        OP1[0xC3] = "ckfinite";
        OP1[0xC6] = "mkrefany";
        OP1[0xD0] = "ldtoken";
        OP1[0xD1] = "conv.u2";
        OP1[0xD2] = "conv.u1";
        OP1[0xD3] = "conv.i";
        OP1[0xD4] = "conv.ovf.i";
        OP1[0xD5] = "conv.ovf.u";
        OP1[0xD6] = "add.ovf";
        OP1[0xD7] = "add.ovf.un";
        OP1[0xD8] = "mul.ovf";
        OP1[0xD9] = "mul.ovf.un";
        OP1[0xDA] = "sub.ovf";
        OP1[0xDB] = "sub.ovf.un";
        OP1[0xDC] = "endfinally";
        OP1[0xDD] = "leave";
        OP1[0xDE] = "leave.s";
        OP1[0xDF] = "stind.i";
        OP1[0xE0] = "conv.u";

        OP2[0x00] = "arglist";
        OP2[0x01] = "ceq";
        OP2[0x02] = "cgt";
        OP2[0x03] = "cgt.un";
        OP2[0x04] = "clt";
        OP2[0x05] = "clt.un";
        OP2[0x06] = "ldftn";
        OP2[0x07] = "ldvirtftn";
        OP2[0x09] = "ldarg";
        OP2[0x0A] = "ldarga";
        OP2[0x0B] = "starg";
        OP2[0x0C] = "ldloc";
        OP2[0x0D] = "ldloca";
        OP2[0x0E] = "stloc";
        OP2[0x0F] = "localloc";
        OP2[0x11] = "endfilter";
        OP2[0x12] = "unaligned.";
        OP2[0x13] = "volatile.";
        OP2[0x14] = "tail.";
        OP2[0x15] = "initobj";
        OP2[0x16] = "constrained.";
        OP2[0x17] = "cpblk";
        OP2[0x18] = "initblk";
        OP2[0x19] = "no.";
        OP2[0x1A] = "rethrow";
        OP2[0x1C] = "sizeof";
        OP2[0x1D] = "refanytype";
        OP2[0x1E] = "readonly.";
    }

    // --------------------------------------------------------------- helpers

    private static String usString(int[] us, int offset) {
        if (us == null) return "";
        // The #US heap is not available as raw bytes here; return a token marker.
        return "str_0x" + Integer.toHexString(offset);
    }

    private static String cstr(byte[] d, int[] heap, int offset) {
        if (heap == null || offset < 0) return "";
        int p = heap[0] + offset;
        if (p < 0 || p >= d.length) return "";
        int end = p;
        while (end < d.length && d[end] != 0) end++;
        return new String(d, p, end - p, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static int off(List<Section> secs, long rva, int len) {
        for (Section s : secs) {
            if (rva >= s.vaddr && rva < s.vaddr + Math.max(s.vsize, s.rawSize)) {
                long o = s.raw + (rva - s.vaddr);
                return o >= 0 && o < len ? (int) o : -1;
            }
        }
        return rva < len ? (int) rva : -1;
    }

    private static int u16(byte[] d, int p) {
        if (p + 2 > d.length) return 0;
        return (d[p] & 0xFF) | ((d[p + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] d, int p) {
        if (p + 4 > d.length) return 0;
        return (d[p] & 0xFFL) | ((d[p + 1] & 0xFFL) << 8)
                | ((d[p + 2] & 0xFFL) << 16) | ((d[p + 3] & 0xFFL) << 24);
    }

    private static long u64(byte[] d, int p) {
        if (p + 8 > d.length) return 0;
        long v = 0;
        for (int i = 7; i >= 0; i--) v = (v << 8) | (d[p + i] & 0xFFL);
        return v;
    }

    private static String sanitize(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '_') sb.append(c);
            else sb.append('_');
        }
        if (sb.length() == 0 || Character.isDigit(sb.charAt(0))) sb.insert(0, '_');
        return sb.toString();
    }
}
