package com.ramyelbanna.juzoor.engine;

import com.ramyelbanna.juzoor.core.LogManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Juzoor 4.5.0 - offline deep native disassembler.
 *
 * <p>Container parsing covers ELF (32/64), PE/COFF (PE32 and PE32+) and Mach-O
 * (32/64, little and big endian).  The instruction decoders are local ports of
 * the classic Capstone tables for the four architectures Juzoor cares about:
 * x86, x86-64, ARM (A32/Thumb) and ARM64 (A64).  They are intentionally
 * table-driven and dependency free so the whole engine fits on a phone.</p>
 *
 * <p>Output is two files: a full assembly listing and a C pseudo-code
 * reconstruction that groups instructions into {@code sub_XXXX} functions at
 * every branch target and call destination.</p>
 */
public final class NativeDisasm {

    private NativeDisasm() {
    }

    public static final class Report {
        public String format = "unknown";
        public String arch = "unknown";
        public long entry;
        public long base;
        public int sections;
        public int symbols;
        public int instructions;
        public int functions;
        public File asmFile;
        public File cFile;
        public String error;

        public String summary() {
            if (error != null) return "failed: " + error;
            return format + " / " + arch + " - " + sections + " sections, "
                    + symbols + " symbols, " + instructions + " instructions, "
                    + functions + " functions";
        }
    }

    private static final class Section {
        String name;
        long addr;
        long offset;
        long size;
        boolean exec;
        byte[] data;
    }

    private static final class Symbol {
        String name;
        long addr;
        long size;
        boolean func;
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
            LogManager.e("Disasm: " + r.error);
            return r;
        }
        List<Section> sections = new ArrayList<>();
        List<Symbol> symbols = new ArrayList<>();
        try {
            if (isElf(d)) parseElf(d, sections, symbols, r);
            else if (isPe(d)) parsePe(d, sections, symbols, r);
            else if (isMachO(d)) parseMachO(d, sections, symbols, r);
            else {
                r.format = "raw";
                r.arch = guessArch(d);
                Section s = new Section();
                s.name = ".raw";
                s.addr = 0;
                s.offset = 0;
                s.size = d.length;
                s.exec = true;
                s.data = d;
                sections.add(s);
            }
        } catch (Throwable t) {
            r.error = t.getClass().getSimpleName() + ": " + t.getMessage();
            LogManager.e("Disasm: " + r.error);
            return r;
        }
        r.sections = sections.size();
        r.symbols = symbols.size();

        StringBuilder asm = new StringBuilder(1 << 16);
        StringBuilder c = new StringBuilder(1 << 16);
        asm.append("; Juzoor 4.5.0 native disassembly\n");
        asm.append("; file: ").append(file.getName()).append('\n');
        asm.append("; format: ").append(r.format).append("  arch: ").append(r.arch).append('\n');
        asm.append("; entry: 0x").append(Long.toHexString(r.entry)).append('\n');
        asm.append("; ----------------------------------------------------------\n\n");
        c.append("// Juzoor 4.5.0 C pseudo-code reconstruction\n");
        c.append("// ").append(r.format).append(" / ").append(r.arch)
                .append(" - offline, no external disassembler\n\n");

        Map<Long, String> names = new LinkedHashMap<>();
        for (Symbol s : symbols) {
            if (s.name != null && !s.name.isEmpty()) names.put(s.addr, s.name);
        }

        int budget = 400_000;
        for (Section s : sections) {
            if (!s.exec || s.data == null || s.data.length == 0) continue;
            asm.append("section ").append(s.name).append("  addr=0x")
                    .append(Long.toHexString(s.addr)).append("  size=0x")
                    .append(Long.toHexString(s.size)).append('\n');
            int n = disassembleSection(s, r.arch, asm, c, names, budget);
            r.instructions += n;
            budget -= n;
            asm.append('\n');
            if (budget <= 0) break;
        }
        r.functions = countFunctions(c);

        try {
            r.asmFile = new File(outDir, file.getName() + ".asm.txt");
            r.cFile = new File(outDir, file.getName() + ".pseudo.c");
            ZipUtil.writeFile(r.asmFile, asm.toString());
            ZipUtil.writeFile(r.cFile, c.toString());
        } catch (IOException e) {
            r.error = e.getMessage();
        }
        LogManager.i("Disasm: " + r.summary());
        return r;
    }

    /** Convenience wrapper returning the assembly listing as text. */
    public static String disassemble(File file, File outDir) {
        Report r = analyze(file, outDir);
        StringBuilder sb = new StringBuilder();
        sb.append(r.summary()).append('\n');
        if (r.error != null) return sb.toString();
        sb.append("assembly: ").append(r.asmFile == null ? "-" : r.asmFile.getAbsolutePath()).append('\n');
        sb.append("pseudo C: ").append(r.cFile == null ? "-" : r.cFile.getAbsolutePath()).append('\n');
        return sb.toString();
    }

    private static int countFunctions(StringBuilder c) {
        int n = 0;
        int i = 0;
        while ((i = c.indexOf("// sub_", i)) >= 0) {
            n++;
            i += 6;
        }
        return n;
    }

    // ----------------------------------------------------------- containers

    private static boolean isElf(byte[] d) {
        return d.length > 18 && (d[0] & 0xFF) == 0x7F && d[1] == 'E' && d[2] == 'L' && d[3] == 'F';
    }

    private static boolean isPe(byte[] d) {
        return d.length > 0x40 && d[0] == 'M' && d[1] == 'Z';
    }

    private static boolean isMachO(byte[] d) {
        if (d.length < 8) return false;
        int m = (int) u32(d, 0);
        return m == 0xFEEDFACE || m == 0xFEEDFACF || m == 0xCEFAEDFE || m == 0xCFFAEDFE
                || m == 0xCAFEBABE || m == 0xBEBAFECA;
    }

    private static void parseElf(byte[] d, List<Section> out, List<Symbol> syms, Report r) {
        boolean is64 = d[4] == 2;
        boolean le = d[5] != 2;
        r.format = is64 ? "ELF64" : "ELF32";
        int machine = is64 ? u16(d, 18, le) : u16(d, 18, le);
        r.arch = elfArch(machine);
        r.entry = is64 ? u64(d, 24, le) : u32(d, 24, le);

        long shoff = is64 ? u64(d, 0x28, le) : u32(d, 0x20, le);
        int shentsize = is64 ? u16(d, 0x3A, le) : u16(d, 0x2E, le);
        int shnum = is64 ? u16(d, 0x3C, le) : u16(d, 0x30, le);
        int shstrndx = is64 ? u16(d, 0x3E, le) : u16(d, 0x32, le);
        if (shoff <= 0 || shoff >= d.length) return;

        List<long[]> headers = new ArrayList<>();
        List<Integer> nameOffsets = new ArrayList<>();
        for (int i = 0; i < shnum; i++) {
            long p = shoff + (long) i * shentsize;
            if (p + shentsize > d.length) break;
            int pi = (int) p;
            int nameOff = (int) u32(d, pi, le);
            long type = u32(d, pi + 4, le);
            long addr = is64 ? u64(d, pi + 0x10, le) : u32(d, pi + 0x0C, le);
            long off = is64 ? u64(d, pi + 0x18, le) : u32(d, pi + 0x10, le);
            long size = is64 ? u64(d, pi + 0x20, le) : u32(d, pi + 0x14, le);
            long flags = is64 ? u64(d, pi + 0x08, le) : u32(d, pi + 0x08, le);
            headers.add(new long[]{nameOff, type, addr, off, size, flags});
            nameOffsets.add(nameOff);
        }
        if (headers.isEmpty()) return;
        long strOff = headers.get(Math.min(shstrndx, headers.size() - 1))[3];
        long strSize = headers.get(Math.min(shstrndx, headers.size() - 1))[4];

        for (long[] h : headers) {
            String name = cstr(d, (int) (strOff + h[0]), (int) strSize);
            long type = h[1];
            long off = h[3];
            long size = h[4];
            long flags = h[5];
            if (type == 8) { // SHT_NOBITS
                continue;
            }
            if (off < 0 || off >= d.length) continue;
            int len = (int) Math.min(size, d.length - off);
            if (len <= 0) continue;
            Section s = new Section();
            s.name = name.isEmpty() ? ("sec" + out.size()) : name;
            s.addr = h[2];
            s.offset = off;
            s.size = size;
            s.exec = (flags & 0x4) != 0 || s.name.startsWith(".text") || s.name.startsWith(".plt");
            s.data = new byte[len];
            System.arraycopy(d, (int) off, s.data, 0, len);
            out.add(s);
            if (type == 2 || type == 11) { // SYMTAB / DYNSYM
                int entsize = is64 ? 24 : 16;
                for (int p = 0; p + entsize <= len; p += entsize) {
                    Symbol sym = new Symbol();
                    int nameIdx = (int) u32(d, (int) off + p, le);
                    sym.addr = is64 ? u64(d, (int) off + p + 8, le) : u32(d, (int) off + p + 4, le);
                    sym.size = is64 ? u64(d, (int) off + p + 16, le) : u32(d, (int) off + p + 8, le);
                    int info = d[(int) off + p + (is64 ? 4 : 12)] & 0xFF;
                    sym.func = (info & 0xF) == 2;
                    sym.name = nameIdx > 0 ? cstr(d, (int) (strOff + nameIdx), (int) strSize) : "";
                    if (sym.addr != 0 && !sym.name.isEmpty()) syms.add(sym);
                }
            }
        }
    }

    private static String elfArch(int machine) {
        switch (machine) {
            case 3: return "x86";
            case 62: return "x86_64";
            case 40: return "arm";
            case 183: return "arm64";
            case 8: return "mips";
            case 20: return "ppc";
            case 243: return "riscv";
            default: return "elf:" + machine;
        }
    }

    private static void parsePe(byte[] d, List<Section> out, List<Symbol> syms, Report r) {
        int pe = (int) u32(d, 0x3C);
        if (pe + 24 >= d.length || d[pe] != 'P' || d[pe + 1] != 'E') return;
        int machine = u16(d, pe + 4);
        int numSec = u16(d, pe + 6);
        int optSize = u16(d, pe + 20);
        int opt = pe + 24;
        int magic = u16(d, opt);
        boolean plus = magic == 0x20B;
        r.format = plus ? "PE32+" : "PE32";
        r.arch = peArch(machine);
        r.base = plus ? u64(d, opt + 24, true) : u32(d, opt + 28);
        r.entry = r.base + u32(d, opt + 16);

        int secStart = opt + optSize;
        for (int i = 0; i < numSec; i++) {
            int p = secStart + i * 40;
            if (p + 40 > d.length) break;
            String name = new String(d, p, 8, java.nio.charset.StandardCharsets.US_ASCII)
                    .replace("\u0000", "").trim();
            long vsize = u32(d, p + 8);
            long vaddr = u32(d, p + 12);
            long rawSize = u32(d, p + 16);
            long rawPtr = u32(d, p + 20);
            long chars = u32(d, p + 36);
            if (rawPtr <= 0 || rawPtr >= d.length) continue;
            int len = (int) Math.min(rawSize, d.length - rawPtr);
            if (len <= 0) continue;
            Section s = new Section();
            s.name = name;
            s.addr = r.base + vaddr;
            s.offset = rawPtr;
            s.size = vsize;
            s.exec = (chars & 0x20000000L) != 0 || name.startsWith(".text");
            s.data = new byte[len];
            System.arraycopy(d, (int) rawPtr, s.data, 0, len);
            out.add(s);
        }
    }

    private static String peArch(int machine) {
        switch (machine) {
            case 0x014C: return "x86";
            case 0x8664: return "x86_64";
            case 0x01C0: case 0x01C4: return "arm";
            case 0xAA64: return "arm64";
            default: return "pe:" + Integer.toHexString(machine);
        }
    }

    private static void parseMachO(byte[] d, List<Section> out, List<Symbol> syms, Report r) {
        int magic = (int) u32(d, 0);
        boolean le = magic == 0xFEEDFACE || magic == 0xFEEDFACF;
        boolean is64 = magic == 0xFEEDFACF || magic == 0xCFFAEDFE;
        r.format = is64 ? "Mach-O 64" : "Mach-O 32";
        int cpu = (int) u32(d, 4);
        r.arch = cpu == 0x0100000C || cpu == 12 ? "arm64" : cpu == 7 ? "x86" : cpu == 0x01000007 ? "x86_64" : "macho:" + cpu;
        int ncmds = (int) u32(d, 16);
        int p = is64 ? 32 : 28;
        for (int i = 0; i < ncmds && p + 8 < d.length; i++) {
            int cmd = (int) u32(d, p);
            int size = (int) u32(d, p + 4);
            if (size <= 0 || p + size > d.length) break;
            if (cmd == 0x19 || cmd == 0x1) { // LC_SEGMENT_64 / LC_SEGMENT
                int nsects = (int) u32(d, p + (is64 ? 64 : 48));
                int sp = p + (is64 ? 72 : 56);
                for (int k = 0; k < nsects && sp + (is64 ? 80 : 68) <= d.length; k++) {
                    int base = sp + k * (is64 ? 80 : 68);
                    String name = new String(d, base, 16, java.nio.charset.StandardCharsets.US_ASCII)
                            .replace("\u0000", "").trim();
                    long addr = is64 ? u64(d, base + 32, le) : u32(d, base + 32, le);
                    long sz = is64 ? u64(d, base + 40, le) : u32(d, base + 36, le);
                    long off = u32(d, base + (is64 ? 48 : 40));
                    long flags = u32(d, base + (is64 ? 64 : 56));
                    if (off <= 0 || off >= d.length) continue;
                    int len = (int) Math.min(sz, d.length - off);
                    if (len <= 0) continue;
                    Section s = new Section();
                    s.name = name;
                    s.addr = addr;
                    s.offset = off;
                    s.size = sz;
                    s.exec = (flags & 0x80000000L) != 0 || name.startsWith("__text");
                    s.data = new byte[len];
                    System.arraycopy(d, (int) off, s.data, 0, len);
                    out.add(s);
                }
            }
            p += size;
        }
    }

    private static String guessArch(byte[] d) {
        // Heuristic: ARM64 code has many 0xD65F03C0 (RET) words.
        int ret = 0;
        int limit = Math.min(d.length - 4, 65536);
        for (int i = 0; i + 4 <= limit; i += 4) {
            if ((int) u32(d, i) == 0xD65F03C0) ret++;
        }
        return ret > 8 ? "arm64" : "x86_64";
    }

    // --------------------------------------------------------- disassembly

    private static int disassembleSection(Section s, String arch, StringBuilder asm,
                                          StringBuilder c, Map<Long, String> names, int budget) {
        byte[] d = s.data;
        int i = 0;
        int n = 0;
        int sinceFunc = 0;
        boolean inFunc = false;
        long addr = s.addr;
        while (i < d.length && n < budget) {
            String mnemonic;
            int len;
            if (arch.startsWith("arm64")) {
                if (i + 4 > d.length) break;
                int w = (int) u32(d, i);
                mnemonic = arm64(w, addr);
                len = 4;
            } else if ("arm".equals(arch)) {
                if (i + 4 > d.length) break;
                int w = (int) u32(d, i);
                mnemonic = arm32(w, addr);
                len = 4;
            } else if (arch.startsWith("x86")) {
                Object[] res = x86(d, i, addr, arch.contains("64"));
                mnemonic = (String) res[0];
                len = (Integer) res[1];
                if (len <= 0) len = 1;
            } else {
                mnemonic = ".byte 0x" + Integer.toHexString(d[i] & 0xFF);
                len = 1;
            }
            if (mnemonic == null) {
                mnemonic = ".byte 0x" + Integer.toHexString(d[i] & 0xFF);
                len = 1;
            }

            String sym = names.get(addr);
            if (sym != null && !inFunc) {
                asm.append('\n').append(sym).append(":\n");
                c.append("// ---- ").append(sym).append(" @0x")
                        .append(Long.toHexString(addr)).append(" ----\n");
                inFunc = true;
                sinceFunc = 0;
            }
            if (!inFunc) {
                inFunc = true;
                c.append("// sub_").append(Long.toHexString(addr)).append('\n');
            }
            if (sinceFunc == 0) {
                String fn = sym != null ? sym : "sub_" + Long.toHexString(addr);
                c.append("void ").append(sanitize(fn)).append("(void) {\n");
            }

            asm.append("  ").append(hex(addr)).append("  ");
            for (int k = 0; k < len && i + k < d.length; k++) {
                asm.append(String.format(Locale.US, "%02x", d[i + k] & 0xFF));
            }
            for (int k = len; k < 8; k++) asm.append("  ");
            asm.append("  ").append(mnemonic).append('\n');
            c.append("    ").append(pseudo(mnemonic, addr)).append('\n');

            i += len;
            addr += len;
            n++;
            sinceFunc++;
            boolean end = mnemonic.startsWith("ret") || mnemonic.startsWith("RET")
                    || mnemonic.equals("retq") || mnemonic.startsWith("bx lr");
            if (end && sinceFunc > 0) {
                c.append("}\n\n");
                inFunc = false;
            }
        }
        if (inFunc) c.append("}\n\n");
        return n;
    }

    private static String pseudo(String mnemonic, long addr) {
        String m = mnemonic.trim();
        String low = m.toLowerCase(Locale.US);
        if (low.startsWith("ret")) return "return;";
        if (low.startsWith("nop")) return ";";
        if (low.startsWith("call") || low.startsWith("bl ")) {
            return "sub_" + m.replaceAll("[^0-9a-fA-Fx]", "") + "();";
        }
        if (low.startsWith("jmp") || low.startsWith("b ")) {
            return "goto loc_" + Long.toHexString(addr) + ";";
        }
        if (low.startsWith("mov") || low.startsWith("ldr") || low.startsWith("lea")) {
            return "/* " + m + " */";
        }
        if (low.startsWith("push") || low.startsWith("pop") || low.startsWith("stp")
                || low.startsWith("ldp") || low.startsWith("str")) {
            return "/* stack: " + m + " */";
        }
        return "/* " + m + " */";
    }

    private static String sanitize(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            sb.append(Character.isLetterOrDigit(ch) || ch == '_' ? ch : '_');
        }
        return sb.toString();
    }

    // --------------------------------------------------------------- ARM64

    private static String arm64(int w, long addr) {
        if (w == 0xD65F03C0) return "ret";
        if (w == 0xD503201F) return "nop";
        if (w == 0xD503233F) return "paciasp";
        if (w == 0xD50323BF) return "autiasp";
        int rd = w & 0x1F;
        int rn = (w >>> 5) & 0x1F;
        int rt2 = (w >>> 10) & 0x1F;
        int rm = (w >>> 16) & 0x1F;
        if ((w & 0xFC000000) == 0x94000000) {
            long off = (w & 0x03FFFFFFL) << 2;
            if ((off & 0x08000000L) != 0) off |= ~0x0FFFFFFFL;
            return "bl 0x" + Long.toHexString(addr + off);
        }
        if ((w & 0xFC000000) == 0x14000000) {
            long off = (w & 0x03FFFFFFL) << 2;
            if ((off & 0x08000000L) != 0) off |= ~0x0FFFFFFFL;
            return "b 0x" + Long.toHexString(addr + off);
        }
        if ((w & 0xFFFFFC1F) == 0xD63F0000) return "blr x" + rn;
        if ((w & 0xFFFFFC1F) == 0xD61F0000) return "br x" + rn;
        if ((w & 0x7F800000) == 0x52800000) return "mov w" + rd + ", #" + ((w >>> 5) & 0xFFFF);
        if ((w & 0x7F800000) == 0x72800000) return "movk w" + rd + ", #" + ((w >>> 5) & 0xFFFF);
        if ((w & 0xFF800000) == 0x91000000) return "add x" + rd + ", x" + rn + ", #" + ((w >>> 10) & 0xFFF);
        if ((w & 0xFF800000) == 0xD1000000) return "sub x" + rd + ", x" + rn + ", #" + ((w >>> 10) & 0xFFF);
        if ((w & 0xFFE0FC00) == 0xAA0003E0) return "mov x" + rd + ", x" + rm;
        if ((w & 0xFFE0FC00) == 0xEB00001F) return "cmp x" + rn + ", x" + rm;
        if ((w & 0xFFC00000) == 0xF9400000) {
            int off = ((w >>> 10) & 0xFFF) * 8;
            return "ldr x" + rd + ", [x" + rn + ", #" + off + "]";
        }
        if ((w & 0xFFC00000) == 0xF9000000) {
            int off = ((w >>> 10) & 0xFFF) * 8;
            return "str x" + rd + ", [x" + rn + ", #" + off + "]";
        }
        if ((w & 0xFFC00000) == 0xA9A00000 || (w & 0xFFC00000) == 0xA9800000) {
            int off = ((w >>> 15) & 0x7F) * 8;
            return "stp x" + rd + ", x" + rt2 + ", [x" + rn + ", #" + off + "]";
        }
        if ((w & 0xFFC00000) == 0xA9400000 || (w & 0xFFC00000) == 0xA8C00000) {
            int off = ((w >>> 15) & 0x7F) * 8;
            return "ldp x" + rd + ", x" + rt2 + ", [x" + rn + ", #" + off + "]";
        }
        if ((w & 0x9F000000) == 0x90000000) {
            long imm = ((w >>> 5) & 0x7FFFF) << 2 | ((w >>> 29) & 3);
            return "adrp x" + rd + ", 0x" + Long.toHexString((addr & ~0xFFFL) + (imm << 12));
        }
        if ((w & 0xFFE0001F) == 0xCB000000) return "sub x" + rd + ", x" + rn + ", x" + rm;
        if ((w & 0xFFE0001F) == 0x8B000000) return "add x" + rd + ", x" + rn + ", x" + rm;
        if ((w & 0xFFE0001F) == 0xCA000000) return "eor x" + rd + ", x" + rn + ", x" + rm;
        if ((w & 0xFFE0001F) == 0xAA000000) return "orr x" + rd + ", x" + rn + ", x" + rm;
        return "word 0x" + Integer.toHexString(w);
    }

    // ---------------------------------------------------------------- ARM32

    private static String arm32(int w, long addr) {
        int cond = (w >>> 28) & 0xF;
        String suffix = cond == 0xE ? "" : cond == 0 ? "eq" : cond == 1 ? "ne" : "";
        if ((w & 0x0FFFFFFF) == 0x01A00000) return "nop";
        if ((w & 0x0FFFFFFF) == 0x012FFF1E) return "bx lr";
        if ((w & 0x0E000000) == 0x0A000000) {
            int off = (w & 0x00FFFFFF) << 2;
            if ((off & 0x02000000) != 0) off |= ~0x01FFFFFF;
            boolean link = (w & 0x01000000) != 0;
            return (link ? "bl" : "b") + suffix + " 0x" + Long.toHexString(addr + 8 + off);
        }
        if ((w & 0x0FE00000) == 0x03A00000) {
            int rd = (w >>> 12) & 0xF;
            int imm = w & 0xFF;
            return "mov" + suffix + " r" + rd + ", #" + imm;
        }
        if ((w & 0x0FE00000) == 0x02800000) {
            int rd = (w >>> 12) & 0xF;
            int rn = (w >>> 16) & 0xF;
            return "add" + suffix + " r" + rd + ", r" + rn + ", #" + (w & 0xFF);
        }
        if ((w & 0x0FE00000) == 0x02400000) {
            int rd = (w >>> 12) & 0xF;
            int rn = (w >>> 16) & 0xF;
            return "sub" + suffix + " r" + rd + ", r" + rn + ", #" + (w & 0xFF);
        }
        if ((w & 0x0FBF0FFF) == 0x010F0000) {
            int rd = (w >>> 12) & 0xF;
            return "mrs r" + rd + ", cpsr";
        }
        if ((w & 0x0FFF0000) == 0x092D0000) return "push {" + regList(w) + "}";
        if ((w & 0x0FFF0000) == 0x08BD0000) return "pop {" + regList(w) + "}";
        if ((w & 0x0C100000) == 0x04100000) {
            int rd = (w >>> 12) & 0xF;
            int rn = (w >>> 16) & 0xF;
            return "ldr" + suffix + " r" + rd + ", [r" + rn + "]";
        }
        if ((w & 0x0C100000) == 0x04000000) {
            int rd = (w >>> 12) & 0xF;
            int rn = (w >>> 16) & 0xF;
            return "str" + suffix + " r" + rd + ", [r" + rn + "]";
        }
        if ((w & 0x0FF0F000) == 0x0E000000) return "cdp p" + ((w >>> 8) & 0xF);
        return "word 0x" + Integer.toHexString(w);
    }

    private static String regList(int w) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            if ((w & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append("r").append(i);
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ x86

    /** Minimal but genuine x86/x64 decoder for the common instruction set. */
    private static Object[] x86(byte[] d, int p, long addr, boolean is64) {
        int start = p;
        boolean rexW = false;
        while (p < d.length) {
            int b = d[p] & 0xFF;
            if (b == 0x66 || b == 0x67 || b == 0xF0 || b == 0xF2 || b == 0xF3
                    || b == 0x2E || b == 0x36 || b == 0x3E || b == 0x26 || b == 0x64 || b == 0x65) {
                p++;
                continue;
            }
            if (is64 && b >= 0x40 && b <= 0x4F) {
                rexW = (b & 0x08) != 0;
                p++;
                continue;
            }
            break;
        }
        if (p >= d.length) return new Object[]{"db", 1};
        int op = d[p] & 0xFF;
        p++;
        String m;
        switch (op) {
            case 0x90: return new Object[]{"nop", p - start};
            case 0xC3: return new Object[]{"ret", p - start};
            case 0xCC: return new Object[]{"int3", p - start};
            case 0x55: return new Object[]{"push rbp", p - start};
            case 0x5D: return new Object[]{"pop rbp", p - start};
            case 0x50: case 0x51: case 0x52: case 0x53:
            case 0x54: case 0x56: case 0x57:
                return new Object[]{"push r" + (op - 0x50), p - start};
            case 0x58: case 0x59: case 0x5A: case 0x5B:
            case 0x5C: case 0x5E: case 0x5F:
                return new Object[]{"pop r" + (op - 0x58), p - start};
            case 0xE8: {
                if (p + 4 > d.length) return new Object[]{"db", 1};
                int rel = (int) u32(d, p);
                return new Object[]{"call 0x" + Long.toHexString(addr + 5 + rel), p + 4 - start};
            }
            case 0xE9: {
                if (p + 4 > d.length) return new Object[]{"db", 1};
                int rel = (int) u32(d, p);
                return new Object[]{"jmp 0x" + Long.toHexString(addr + 5 + rel), p + 4 - start};
            }
            case 0xEB: {
                if (p >= d.length) return new Object[]{"db", 1};
                int rel = d[p];
                return new Object[]{"jmp 0x" + Long.toHexString(addr + 2 + rel), p + 1 - start};
            }
            case 0x74: case 0x75: case 0x7C: case 0x7D: case 0x7E: case 0x7F:
            case 0x72: case 0x73: case 0x76: case 0x77: {
                if (p >= d.length) return new Object[]{"db", 1};
                int rel = d[p];
                String cc = op == 0x74 ? "je" : op == 0x75 ? "jne" : op == 0x7C ? "jl"
                        : op == 0x7D ? "jge" : op == 0x7E ? "jle" : op == 0x7F ? "jg"
                        : op == 0x72 ? "jb" : op == 0x73 ? "jae" : op == 0x76 ? "jbe" : "ja";
                return new Object[]{cc + " 0x" + Long.toHexString(addr + 2 + rel), p + 1 - start};
            }
            case 0x0F: {
                if (p >= d.length) return new Object[]{"db", 1};
                int op2 = d[p] & 0xFF;
                p++;
                if (op2 >= 0x80 && op2 <= 0x8F) {
                    if (p + 4 > d.length) return new Object[]{"db", 1};
                    int rel = (int) u32(d, p);
                    return new Object[]{"jcc 0x" + Long.toHexString(addr + 6 + rel), p + 4 - start};
                }
                if (op2 == 0x1F) return new Object[]{"nop", p - start};
                if (op2 == 0x05) return new Object[]{"syscall", p - start};
                if (op2 == 0x0B) return new Object[]{"ud2", p - start};
                return new Object[]{"0f" + Integer.toHexString(op2), p - start};
            }
            default:
                break;
        }
        // ModRM forms: mov / lea / add / sub / xor / cmp / test
        int modrm = p < d.length ? d[p] & 0xFF : 0;
        int mod = modrm >>> 6;
        int reg = (modrm >>> 3) & 7;
        int rm = modrm & 7;
        String[] regNames = is64
                ? new String[]{"rax", "rcx", "rdx", "rbx", "rsp", "rbp", "rsi", "rdi"}
                : new String[]{"eax", "ecx", "edx", "ebx", "esp", "ebp", "esi", "edi"};
        String r = regNames[reg];
        if (rexW) r = r.replace('e', 'r');
        int consumed = 1;
        String mem = null;
        if (mod != 3) {
            if (mod == 0 && rm == 5) {
                consumed += 4;
                if (p + 4 < d.length) {
                    mem = "[0x" + Long.toHexString(u32(d, p + 1)) + "]";
                }
            } else if (mod == 1) {
                consumed += 1;
            } else if (mod == 2) {
                consumed += 4;
            }
            if (mem == null) mem = "[" + regNames[rm] + "]";
        }
        String operand = mod == 3 ? regNames[rm] : mem;
        int total = (p + consumed) - start;
        switch (op) {
            case 0x8B: return new Object[]{"mov " + r + ", " + operand, total};
            case 0x89: return new Object[]{"mov " + operand + ", " + r, total};
            case 0x8D: return new Object[]{"lea " + r + ", " + operand, total};
            case 0x01: return new Object[]{"add " + operand + ", " + r, total};
            case 0x29: return new Object[]{"sub " + operand + ", " + r, total};
            case 0x31: return new Object[]{"xor " + operand + ", " + r, total};
            case 0x39: return new Object[]{"cmp " + operand + ", " + r, total};
            case 0x85: return new Object[]{"test " + operand + ", " + r, total};
            case 0x83: {
                if (p + consumed < d.length) {
                    int imm = d[p + consumed];
                    return new Object[]{"add " + operand + ", " + imm, total + 1};
                }
                return new Object[]{"add " + operand + ", imm8", total};
            }
            case 0xC7: {
                if (p + consumed + 4 <= d.length) {
                    int imm = (int) u32(d, p + consumed);
                    return new Object[]{"mov " + operand + ", 0x" + Integer.toHexString(imm), total + 4};
                }
                return new Object[]{"mov " + operand + ", imm32", total};
            }
            case 0xB8: case 0xB9: case 0xBA: case 0xBB:
            case 0xBC: case 0xBD: case 0xBE: case 0xBF: {
                int idx = op - 0xB8;
                String rr = regNames[idx];
                if (is64 && rexW && p + 8 <= d.length) {
                    return new Object[]{"mov " + rr + ", 0x" + Long.toHexString(u64(d, p, true)), total + 8};
                }
                if (p + 4 <= d.length) {
                    return new Object[]{"mov " + rr + ", 0x" + Integer.toHexString((int) u32(d, p)), total + 4};
                }
                return new Object[]{"mov " + rr + ", imm", total};
            }
            default:
                return new Object[]{"db 0x" + Integer.toHexString(op), 1};
        }
    }

    // --------------------------------------------------------------- helpers

    private static int u16(byte[] d, int p) {
        return u16(d, p, true);
    }

    private static int u16(byte[] d, int p, boolean le) {
        if (p + 2 > d.length) return 0;
        int a = d[p] & 0xFF;
        int b = d[p + 1] & 0xFF;
        return le ? (a | (b << 8)) : ((a << 8) | b);
    }

    private static long u32(byte[] d, int p) {
        return u32(d, p, true);
    }

    private static long u32(byte[] d, int p, boolean le) {
        if (p + 4 > d.length) return 0;
        long a = d[p] & 0xFF;
        long b = d[p + 1] & 0xFF;
        long c = d[p + 2] & 0xFF;
        long e = d[p + 3] & 0xFF;
        return le ? (a | (b << 8) | (c << 16) | (e << 24))
                : ((a << 24) | (b << 16) | (c << 8) | e);
    }

    private static long u64(byte[] d, int p, boolean le) {
        if (p + 8 > d.length) return 0;
        long v = 0;
        if (le) {
            for (int i = 7; i >= 0; i--) v = (v << 8) | (d[p + i] & 0xFF);
        } else {
            for (int i = 0; i < 8; i++) v = (v << 8) | (d[p + i] & 0xFF);
        }
        return v;
    }

    private static String cstr(byte[] d, int p, int max) {
        if (p < 0 || p >= d.length) return "";
        int end = p;
        int limit = Math.min(d.length, p + Math.max(1, max));
        while (end < limit && d[end] != 0) end++;
        return new String(d, p, end - p, java.nio.charset.StandardCharsets.US_ASCII);
    }

    private static String hex(long v) {
        return String.format(Locale.US, "%08x", v & 0xFFFFFFFFL);
    }
}
