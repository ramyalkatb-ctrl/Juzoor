package com.ramyelbanna.juzoor.engine;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.zip.Adler32;

/**
 * Juzoor 5.9.0 - byte-precise package rewriting for a side-by-side clone.
 *
 * <p>Android decides whether an APK may replace an installed app by its
 * package name and signing certificate.  A modded copy is signed with
 * Juzoor's key, so it can never update the original without an uninstall.
 * The safe alternative is a real clone: give the copy a new package name
 * while keeping every byte length identical, so the binary manifest, DEX
 * string table and resource table can be edited in place without rebuilding
 * (and possibly breaking) any of them.</p>
 *
 * <p>This class only touches well-understood structures:</p>
 * <ul>
 *   <li>the manifest package-identity attributes (not component class names);</li>
 *   <li>DEX {@code string_data_item} dotted package identities;</li>
 *   <li>the {@code resources.arsc} global string pool and package header.</li>
 * </ul>
 *
 * <p>Every replacement is length-preserving (package names are ASCII) and
 * boundary-aware, so {@code com.foo} is not rewritten inside
 * {@code com.foobar}.  DEX checksums and SHA-1 signatures are refreshed after
 * a rewrite.</p>
 */
public final class BinaryPatcher {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int RES_STRING_POOL_TYPE = 0x0001;
    private static final int RES_TABLE_TYPE = 0x0002;
    private static final int RES_TABLE_PACKAGE_TYPE = 0x0200;

    private BinaryPatcher() {
    }

    /* ------------------------------------------------------------------ */
    /* Public entry points                                                */
    /* ------------------------------------------------------------------ */

    /**
     * Renames package identities in a binary manifest and expands relative
     * component class names (".MainActivity") to the original package before
     * the package attribute changes. Android resolves a leading-dot name
     * against the manifest package at parse time, so leaving it relative after
     * a clone would point at a class that does not exist in the DEX.
     */
    public static byte[] renameManifest(byte[] data, String from, String to) {
        if (data == null || !sameLength(from, to)) return data;
        try {
            return rewriteManifest(data, from, to);
        } catch (Throwable ignored) {
            return data;
        }
    }

    /** Renames the package inside a {@code resources.arsc} table. */
    public static byte[] renameResources(byte[] data, String from, String to) {
        if (data == null || !sameLength(from, to)) return data;
        if (data.length < 12 || u16(data, 0) != RES_TABLE_TYPE) return data;
        int headerSize = u16(data, 2);
        int pos = headerSize;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int chunkHeader = u16(data, pos + 2);
            int size = i32(data, pos + 4);
            if (size < 8 || pos + size > data.length) break;
            if (type == RES_STRING_POOL_TYPE) {
                editPool(data, pos, from, to, false);
            } else if (type == RES_TABLE_PACKAGE_TYPE && chunkHeader >= 0x120
                    && pos + 0x120 <= data.length
                    && from.equals(readPackageName(data, pos))) {
                // The package name is a fixed 128-char UTF-16 field at +12.
                for (int i = 0; i < 256; i++) data[pos + 12 + i] = 0;
                byte[] name = utf16(to);
                System.arraycopy(name, 0, data, pos + 12,
                        Math.min(name.length, 256));
            }
            pos += size;
        }
        return data;
    }

    /** Renames every matching string in a DEX string table. */
    public static byte[] renameDex(byte[] data, String from, String to) {
        if (data == null || !sameLength(from, to) || !isDex(data)) return data;
        int count = editDex(data, from, to, false);
        if (count > 0) fixDex(data);
        return data;
    }

    /** Counts package-identity attributes in a manifest without changing it. */
    public static int countManifest(byte[] data, String from) {
        return editManifest(data, from, null, true);
    }

    /** Counts matching strings in a resource table without changing it. */
    public static int countResources(byte[] data, String from) {
        if (data == null || from == null || from.isEmpty()) return 0;
        if (data.length < 12 || u16(data, 0) != RES_TABLE_TYPE) return 0;
        int headerSize = u16(data, 2);
        int count = 0;
        int pos = headerSize;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int chunkHeader = u16(data, pos + 2);
            int size = i32(data, pos + 4);
            if (size < 8 || pos + size > data.length) break;
            if (type == RES_STRING_POOL_TYPE) {
                count += editPool(data, pos, from, null, true);
            } else if (type == RES_TABLE_PACKAGE_TYPE && chunkHeader >= 0x120
                    && pos + 0x120 <= data.length && from.equals(readPackageName(data, pos))) {
                count++;
            }
            pos += size;
        }
        return count;
    }

    /** Counts matching strings in a DEX string table without changing it. */
    public static int countDex(byte[] data, String from) {
        if (data == null || !isDex(data)) return 0;
        return editDex(data, from, null, true);
    }

    /** Counts package occurrences in an in-memory byte array. */
    public static int countBytes(byte[] data, String from) {
        if (data == null || from == null || from.isEmpty()) return 0;
        return countBytes(data, from.getBytes(UTF8));
    }

    /**
     * Counts package references in an arbitrary file.  The scan is streamed;
     * only the ASCII package and its slash form are searched for.
     */
    public static int countFile(File file, String from) {
        if (file == null || !file.isFile() || from == null || from.isEmpty()) return 0;
        byte[] dot = from.getBytes(UTF8);
        byte[] slash = from.replace('.', '/').getBytes(UTF8);
        BufferedInputStream in = null;
        int count = 0;
        try {
            in = new BufferedInputStream(new FileInputStream(file), 1 << 16);
            byte[] buffer = new byte[1 << 16];
            byte[] carry = new byte[0];
            int n;
            while ((n = in.read(buffer)) > 0) {
                byte[] chunk = new byte[carry.length + n];
                System.arraycopy(carry, 0, chunk, 0, carry.length);
                System.arraycopy(buffer, 0, chunk, carry.length, n);
                count += countBytes(chunk, dot);
                count += countBytes(chunk, slash);
                int keep = Math.min(chunk.length,
                        Math.max(dot.length, slash.length) - 1);
                if (keep < 0) keep = 0;
                carry = new byte[keep];
                System.arraycopy(chunk, chunk.length - keep, carry, 0, keep);
            }
        } catch (Throwable ignored) {
            return count;
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) { }
        }
        return count;
    }

    /* ------------------------------------------------------------------ */
    /* String pool editing                                                */
    /* ------------------------------------------------------------------ */

    /* ------------------------------------------------------------------ */
    /* Manifest rewriting with string-pool rebuild                        */
    /* ------------------------------------------------------------------ */

    private static byte[] rewriteManifest(byte[] data, String from, String to) {
        int poolStart = findStringPool(data);
        if (poolStart < 0) return data;
        StringPool pool;
        try {
            pool = new StringPool(data, poolStart);
        } catch (Throwable ignored) {
            return data;
        }
        int count = pool.size();
        String[] values = new String[count];
        for (int i = 0; i < count; i++) values[i] = pool.get(i);
        boolean changed = false;
        boolean needRebuild = false;
        int pos = 8;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int size = i32(data, pos + 4);
            if (size < 8 || pos + size > data.length) break;
            if (type == 0x0102) {
                int nameIndex = i32(data, pos + 20);
                String element = nameIndex >= 0 && nameIndex < count
                        ? values[nameIndex] : "";
                int attrStart = u16(data, pos + 24);
                int attrSize = u16(data, pos + 26);
                int attrCount = u16(data, pos + 28);
                if (attrSize < 20) attrSize = 20;
                int base = pos + 16 + attrStart;
                for (int i = 0; i < attrCount; i++) {
                    int a = base + i * attrSize;
                    if (a + 20 > data.length) break;
                    int attrNameIndex = i32(data, a + 4);
                    String attribute = attrNameIndex >= 0 && attrNameIndex < count
                            ? values[attrNameIndex] : "";
                    int raw = i32(data, a + 8);
                    int dataType = data[a + 15] & 0xff;
                    int valueIndex = raw >= 0 ? raw
                            : (dataType == 0x03 ? i32(data, a + 16) : -1);
                    if (valueIndex < 0 || valueIndex >= count) continue;
                    String value = values[valueIndex];
                    if (isPackageAttribute(element, attribute)) {
                        String next = replaceForm(value, from, to, false);
                        if (!next.equals(value)) {
                            values[valueIndex] = next;
                            changed = true;
                        }
                    } else if (isRelativeClassNameAttribute(element, attribute)
                            && value.startsWith(".")) {
                        // The DEX class is still in the original package, so
                        // make the component explicit before the package moves.
                        values[valueIndex] = from + value;
                        changed = true;
                        needRebuild = true;
                    }
                }
            }
            pos += size;
        }
        if (!changed) return data;
        if (!needRebuild) {
            // No length change is required; the cheaper in-place editor keeps
            // every other byte of the manifest untouched.
            editManifest(data, from, to, false);
            return data;
        }
        return rebuildPool(data, poolStart, values);
    }

    private static boolean isRelativeClassNameAttribute(String element, String attribute) {
        if ("parentActivityName".equals(attribute)
                || "targetActivity".equals(attribute)
                || "backupAgent".equals(attribute)
                || "manageSpaceActivity".equals(attribute)
                || "appComponentFactory".equals(attribute)) {
            return true;
        }
        if (!"name".equals(attribute)) return false;
        return "activity".equals(element) || "service".equals(element)
                || "receiver".equals(element) || "provider".equals(element)
                || "application".equals(element) || "instrumentation".equals(element);
    }

    private static byte[] rebuildPool(byte[] data, int poolStart, String[] values) {
        int oldSize = i32(data, poolStart + 4);
        int oldStyleCount = i32(data, poolStart + 12);
        // The rebuilt pool is no longer guaranteed to be sorted.
        int flags = i32(data, poolStart + 16) & ~1;
        int oldStylesStart = i32(data, poolStart + 20);
        if (oldSize <= 0 || poolStart + oldSize > data.length) return data;
        boolean utf8 = (flags & 0x100) != 0;
        int header = 28;
        int count = values.length;
        int stringsStart = header + count * 4;
        ByteArrayOutputStream strings = new ByteArrayOutputStream();
        int[] offsets = new int[count];
        for (int i = 0; i < count; i++) {
            offsets[i] = strings.size();
            String value = values[i] == null ? "" : values[i];
            if (utf8) {
                byte[] encoded = mutf8(value);
                writeUleb(strings, value.length());
                writeUleb(strings, encoded.length);
                strings.write(encoded, 0, encoded.length);
                strings.write(0);
            } else {
                writeU16Length(strings, value.length());
                for (int c = 0; c < value.length(); c++) {
                    char ch = value.charAt(c);
                    strings.write(ch & 0xff);
                    strings.write((ch >> 8) & 0xff);
                }
                strings.write(0);
                strings.write(0);
            }
        }
        while ((stringsStart + strings.size()) % 4 != 0) strings.write(0);
        int newStylesStart = 0;
        int styleBytes = 0;
        if (oldStyleCount > 0 && oldStylesStart > 0 && oldStylesStart < oldSize) {
            newStylesStart = stringsStart + strings.size();
            styleBytes = oldSize - oldStylesStart;
        }
        int newSize = stringsStart + strings.size() + styleBytes;
        java.nio.ByteBuffer pool = java.nio.ByteBuffer.allocate(newSize)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        pool.putShort((short) RES_STRING_POOL_TYPE);
        pool.putShort((short) header);
        pool.putInt(newSize);
        pool.putInt(count);
        pool.putInt(oldStyleCount);
        pool.putInt(flags);
        pool.putInt(stringsStart);
        pool.putInt(newStylesStart);
        for (int offset : offsets) pool.putInt(offset);
        pool.put(strings.toByteArray());
        if (styleBytes > 0) {
            pool.put(data, poolStart + oldStylesStart, styleBytes);
        }
        byte[] newPool = pool.array();
        java.nio.ByteBuffer out = java.nio.ByteBuffer.allocate(
                data.length - oldSize + newPool.length);
        out.put(data, 0, poolStart);
        out.put(newPool);
        out.put(data, poolStart + oldSize, data.length - poolStart - oldSize);
        byte[] result = out.array();
        int total = result.length;
        result[4] = (byte) (total & 0xff);
        result[5] = (byte) ((total >> 8) & 0xff);
        result[6] = (byte) ((total >> 16) & 0xff);
        result[7] = (byte) ((total >> 24) & 0xff);
        return result;
    }

    private static int findStringPool(byte[] data) {
        if (data == null || data.length < 8 || u16(data, 0) != 0x0003) return -1;
        int pos = 8;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int size = i32(data, pos + 4);
            if (size < 8 || pos + size > data.length) return -1;
            if (type == RES_STRING_POOL_TYPE) return pos;
            pos += size;
        }
        return -1;
    }

    private static void writeUleb(ByteArrayOutputStream out, int value) {
        int v = value;
        do {
            int b = v & 0x7f;
            v >>>= 7;
            if (v != 0) b |= 0x80;
            out.write(b);
        } while (v != 0);
    }

    private static void writeU16Length(ByteArrayOutputStream out, int length) {
        if (length > 0x7fff) {
            // First u16: high bit marks the long form, low 15 bits are the
            // high half of the UTF-16 length. Second u16: low half.
            int high = 0x8000 | ((length >> 16) & 0x7fff);
            out.write(high & 0xff);
            out.write((high >> 8) & 0xff);
            out.write(length & 0xff);
            out.write((length >> 8) & 0xff);
        } else {
            out.write(length & 0xff);
            out.write((length >> 8) & 0xff);
        }
    }

    /** Modified UTF-8 as used by DEX/AXML string pools. */
    private static byte[] mutf8(String value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(value.length() * 3);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == 0) {
                out.write(0xc0);
                out.write(0x80);
            } else if (c < 0x80) {
                out.write(c);
            } else if (c < 0x800) {
                out.write(0xc0 | (c >> 6));
                out.write(0x80 | (c & 0x3f));
            } else {
                out.write(0xe0 | (c >> 12));
                out.write(0x80 | ((c >> 6) & 0x3f));
                out.write(0x80 | (c & 0x3f));
            }
        }
        return out.toByteArray();
    }

    /* ------------------------------------------------------------------ */
    /* Manifest attribute-aware editing                                   */
    /* ------------------------------------------------------------------ */

    /**
     * Rewrites only package-identity attributes in AndroidManifest.xml:
     * package, authorities, targetPackage, taskAffinity, sharedUserId,
     * permission names and process names. Component class names
     * ({@code android:name} on activity/service/provider/receiver) are left
     * untouched, because Android resolves them independently of the package.
     */
    private static int editManifest(byte[] data, String from, String to,
                                    boolean countOnly) {
        if (data == null || from == null || from.isEmpty()) return 0;
        if (data.length < 8 || u16(data, 0) != 0x0003) return 0;
        int poolStart = -1;
        int pos = 8;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int size = i32(data, pos + 4);
            if (size < 8 || pos + size > data.length) break;
            if (type == RES_STRING_POOL_TYPE) {
                poolStart = pos;
                break;
            }
            pos += size;
        }
        if (poolStart < 0) return 0;
        StringPool pool;
        try {
            pool = new StringPool(data, poolStart);
        } catch (Throwable ignored) {
            return 0;
        }
        int replaced = 0;
        pos = 8;
        while (pos + 8 <= data.length) {
            int type = u16(data, pos);
            int size = i32(data, pos + 4);
            if (size < 8 || pos + size > data.length) break;
            if (type == 0x0102) { // RES_XML_START_ELEMENT_TYPE
                int nameIndex = i32(data, pos + 20);
                String element = nameIndex >= 0 && nameIndex < pool.size()
                        ? pool.get(nameIndex) : "";
                int attrStart = u16(data, pos + 24);
                int attrSize = u16(data, pos + 26);
                int attrCount = u16(data, pos + 28);
                if (attrSize < 20) attrSize = 20;
                int base = pos + 16 + attrStart;
                for (int i = 0; i < attrCount; i++) {
                    int a = base + i * attrSize;
                    if (a + 20 > data.length) break;
                    int attrNameIndex = i32(data, a + 4);
                    String attribute = attrNameIndex >= 0 && attrNameIndex < pool.size()
                            ? pool.get(attrNameIndex) : "";
                    int raw = i32(data, a + 8);
                    int dataType = data[a + 15] & 0xff;
                    int valueIndex = raw >= 0 ? raw
                            : (dataType == 0x03 ? i32(data, a + 16) : -1);
                    if (valueIndex < 0 || valueIndex >= pool.size()) continue;
                    if (!isPackageAttribute(element, attribute)) continue;
                    String value = pool.get(valueIndex);
                    if (!hasMatch(value, from)) continue;
                    if (countOnly) {
                        replaced++;
                        continue;
                    }
                    String rewritten = replaceForm(value, from, to, false);
                    if (!rewritten.equals(value)
                            && writePoolString(data, poolStart, valueIndex, rewritten)) {
                        replaced++;
                    }
                }
            }
            pos += size;
        }
        return replaced;
    }

    private static boolean isPackageAttribute(String element, String attribute) {
        if ("manifest".equals(element) && "package".equals(attribute)) return true;
        if ("authorities".equals(attribute)
                || "targetPackage".equals(attribute)
                || "taskAffinity".equals(attribute)
                || "sharedUserId".equals(attribute)
                || "permission".equals(attribute)
                || "readPermission".equals(attribute)
                || "writePermission".equals(attribute)
                || "process".equals(attribute)) {
            return true;
        }
        // Permission declarations and <queries><package> names are package
        // identities; activity/service/provider names are class names.
        return "name".equals(attribute)
                && ("permission".equals(element) || "uses-permission".equals(element)
                || "uses-permission-sdk-23".equals(element)
                || "permission-group".equals(element) || "permission-tree".equals(element)
                || "package".equals(element));
    }

    /** Writes a same-length replacement into one string-pool entry. */
    private static boolean writePoolString(byte[] data, int poolStart, int index,
                                           String value) {
        try {
            int headerSize = u16(data, poolStart + 2);
            int size = i32(data, poolStart + 4);
            int count = i32(data, poolStart + 8);
            int flags = i32(data, poolStart + 16);
            int stringsStart = i32(data, poolStart + 20);
            if (index < 0 || index >= count || headerSize <= 0 || stringsStart <= 0
                    || poolStart + size > data.length) return false;
            boolean utf8 = (flags & 0x100) != 0;
            int offset = i32(data, poolStart + headerSize + index * 4);
            int segment = poolStart + stringsStart + offset;
            int dataEnd = poolStart + size;
            int prefix = utf8 ? utf8Prefix(data, segment) : utf16Prefix(data, segment);
            if (prefix < 0 || segment + prefix >= dataEnd) return false;
            byte[] encoded = utf8 ? value.getBytes(UTF8) : utf16(value);
            int room = dataEnd - (segment + prefix);
            if (encoded.length + (utf8 ? 1 : 2) > room) return false;
            System.arraycopy(encoded, 0, data, segment + prefix, encoded.length);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Rewrites every string in one ResStringPool chunk.  {@code to == null}
     * means "count only".  The replacement must encode to the same byte
     * length, which is guaranteed for equal-length ASCII package names.
     */
    private static int editPool(byte[] data, int start, String from, String to,
                                boolean countOnly) {
        try {
            StringPool pool = new StringPool(data, start);
            int headerSize = u16(data, start + 2);
            int size = i32(data, start + 4);
            int count = i32(data, start + 8);
            int flags = i32(data, start + 16);
            int stringsStart = i32(data, start + 20);
            if (count <= 0 || headerSize <= 0 || stringsStart <= 0
                    || start + size > data.length) return 0;
            boolean utf8 = (flags & 0x100) != 0;
            int dataStart = start + stringsStart;
            int dataEnd = start + size;
            int replaced = 0;
            for (int i = 0; i < count; i++) {
                int offset = i32(data, start + headerSize + i * 4);
                if (offset < 0) continue;
                int segment = dataStart + offset;
                if (segment <= 0 || segment >= dataEnd) continue;
                String value = pool.get(i);
                if (!hasDexMatch(value, from)) continue;
                if (countOnly) {
                    replaced++;
                    continue;
                }
                String next = rewriteDexValue(value, from, to);
                if (next == null || next.equals(value)) continue;
                int prefix = utf8 ? utf8Prefix(data, segment) : utf16Prefix(data, segment);
                if (prefix < 0 || prefix >= dataEnd) continue;
                byte[] encoded = utf8 ? next.getBytes(UTF8) : utf16(next);
                int room = dataEnd - (segment + prefix);
                if (encoded.length + (utf8 ? 1 : 2) > room) continue;
                if (!countOnly) System.arraycopy(encoded, 0, data, segment + prefix,
                        encoded.length);
                replaced++;
            }
            return replaced;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /* ------------------------------------------------------------------ */
    /* DEX editing                                                        */
    /* ------------------------------------------------------------------ */

    private static int editDex(byte[] data, String from, String to, boolean countOnly) {
        int size = i32(data, 56);
        int off = i32(data, 60);
        if (size <= 0 || off <= 0 || off + size * 4 > data.length) return 0;
        int replaced = 0;
        for (int i = 0; i < size; i++) {
            int dataOff = i32(data, off + i * 4);
            if (dataOff <= 0 || dataOff >= data.length) continue;
            int p = dataOff;
            int shift = 0;
            while (p < data.length) {
                int b = data[p++] & 0xff;
                if ((b & 0x80) == 0) break;
                shift += 7;
                if (shift > 35) break;
            }
            int valueStart = p;
            int end = valueStart;
            while (end < data.length && data[end] != 0) end++;
            if (end <= valueStart) continue;
            String value = new String(data, valueStart, end - valueStart, UTF8);
            if (!hasDexMatch(value, from)) continue;
            if (countOnly) {
                replaced++;
                continue;
            }
            String next = rewriteDexValue(value, from, to);
            if (next == null || next.equals(value)) continue;
            byte[] encoded = next.getBytes(UTF8);
            if (encoded.length != end - valueStart) continue;
            if (!countOnly) System.arraycopy(encoded, 0, data, valueStart, encoded.length);
            replaced++;
        }
        return replaced;
    }

    /** Refreshes the DEX Adler-32 checksum and SHA-1 signature after a patch. */
    public static void fixDex(byte[] data) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            sha1.update(data, 32, data.length - 32);
            byte[] signature = sha1.digest();
            System.arraycopy(signature, 0, data, 12, Math.min(20, signature.length));
            Adler32 adler = new Adler32();
            adler.update(data, 12, data.length - 12);
            long value = adler.getValue();
            data[8] = (byte) (value & 0xff);
            data[9] = (byte) ((value >> 8) & 0xff);
            data[10] = (byte) ((value >> 16) & 0xff);
            data[11] = (byte) ((value >> 24) & 0xff);
        } catch (Throwable ignored) {
            // A modified DEX is still installable on Android, but keeping the
            // checksum correct makes external tools trust the file too.
        }
    }

    /* ------------------------------------------------------------------ */
    /* Package-name boundary logic                                        */
    /* ------------------------------------------------------------------ */

    private static boolean hasDexMatch(String value, String from) {
        if (value == null || from == null || from.isEmpty()) return false;
        if (value.startsWith(from + ".")) {
            String suffix = value.substring(from.length() + 1);
            if (!suffix.isEmpty() && Character.isUpperCase(suffix.charAt(0))) {
                return false;
            }
        }
        return findForm(value, from, false);
    }

    private static String rewriteDexValue(String value, String from, String to) {
        if (value == null || from == null || to == null) return value;
        if (value.startsWith(from + ".")) {
            String suffix = value.substring(from.length() + 1);
            if (!suffix.isEmpty() && Character.isUpperCase(suffix.charAt(0))) {
                return value;
            }
        }
        return replaceForm(value, from, to, false);
    }

    static String rewriteValue(String value, String from, String to) {
        if (value == null || value.isEmpty() || from == null || from.isEmpty() || to == null) {
            return null;
        }
        // Only the dotted package identity is rewritten. Class descriptors
        // use slashes and must keep their original names: Android resolves a
        // component by its class name, which is independent of the manifest
        // package. Renaming descriptors would break reflection and native
        // symbol lookups for no benefit.
        return replaceForm(value, from, to, false);
    }

    private static boolean hasMatch(String value, String from) {
        if (value == null || from == null || from.isEmpty()) return false;
        return findForm(value, from, false);
    }

    private static boolean findForm(String value, String from, boolean slash) {
        int index = 0;
        while (true) {
            int hit = value.indexOf(from, index);
            if (hit < 0) return false;
            int end = hit + from.length();
            if (isBoundaryBefore(value, hit, slash) && isBoundaryAfter(value, end, slash)) {
                return true;
            }
            index = hit + 1;
        }
    }

    private static String replaceForm(String value, String from, String to, boolean slash) {
        if (value == null || from == null || from.isEmpty()) return value;
        if (value.indexOf(from) < 0) return value;
        StringBuilder out = new StringBuilder(value.length());
        int index = 0;
        boolean changed = false;
        while (true) {
            int hit = value.indexOf(from, index);
            if (hit < 0) {
                out.append(value, index, value.length());
                break;
            }
            int end = hit + from.length();
            if (isBoundaryBefore(value, hit, slash) && isBoundaryAfter(value, end, slash)) {
                out.append(value, index, hit);
                if (to != null) out.append(to);
                else out.append(from);
                changed = true;
                index = end;
            } else {
                out.append(value, index, hit + 1);
                index = hit + 1;
            }
        }
        return changed ? out.toString() : value;
    }

    private static boolean isBoundaryBefore(String value, int index, boolean slash) {
        if (index <= 0) return true;
        char previous = value.charAt(index - 1);
        if (slash && previous == 'L') return true;
        return !isNameChar(previous);
    }

    private static boolean isBoundaryAfter(String value, int index, boolean slash) {
        if (index >= value.length()) return true;
        char next = value.charAt(index);
        if (slash) {
            return next == '/' || next == ';' || next == '$';
        }
        return !isNameChar(next) || next == '$' || next == ';';
    }

    private static boolean isNameChar(char value) {
        return Character.isLetterOrDigit(value) || value == '_' || value == '$';
    }

    /* ------------------------------------------------------------------ */
    /* Small binary helpers                                               */
    /* ------------------------------------------------------------------ */

    private static boolean sameLength(String from, String to) {
        return from != null && to != null && !from.isEmpty()
                && from.length() == to.length();
    }

    private static boolean isDex(byte[] data) {
        return data != null && data.length >= 112 && data[0] == 'd' && data[1] == 'e'
                && data[2] == 'x' && data[3] == '\n';
    }

    private static int utf8Prefix(byte[] data, int offset) {
        // ResStringPool UTF-8 entries store the UTF-16 length and then the
        // UTF-8 byte length before the bytes themselves.
        int first = data[offset] & 0xff;
        int firstSize = (first & 0x80) != 0 ? 2 : 1;
        int second = data[offset + firstSize] & 0xff;
        int secondSize = (second & 0x80) != 0 ? 2 : 1;
        return firstSize + secondSize;
    }

    private static int utf16Prefix(byte[] data, int offset) {
        int first = u16(data, offset);
        return (first & 0x8000) != 0 ? 4 : 2;
    }

    private static String readPackageName(byte[] data, int packageStart) {
        StringBuilder text = new StringBuilder(128);
        for (int i = 0; i < 128; i++) {
            char c = (char) u16(data, packageStart + 12 + i * 2);
            if (c == 0) break;
            text.append(c);
        }
        return text.toString();
    }

    private static int countBytes(byte[] data, byte[] pattern) {
        if (pattern.length == 0 || data.length < pattern.length) return 0;
        int count = 0;
        int limit = data.length - pattern.length;
        for (int i = 0; i <= limit; i++) {
            boolean match = true;
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                count++;
                i += pattern.length - 1;
            }
        }
        return count;
    }

    private static byte[] utf16(String value) {
        byte[] data = new byte[value.length() * 2];
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            data[i * 2] = (byte) (c & 0xff);
            data[i * 2 + 1] = (byte) ((c >> 8) & 0xff);
        }
        return data;
    }

    private static int u16(byte[] data, int offset) {
        if (offset < 0 || offset + 1 >= data.length) return 0;
        return (data[offset] & 0xff) | ((data[offset + 1] & 0xff) << 8);
    }

    private static int i32(byte[] data, int offset) {
        if (offset < 0 || offset + 3 >= data.length) return 0;
        return (data[offset] & 0xff) | ((data[offset + 1] & 0xff) << 8)
                | ((data[offset + 2] & 0xff) << 16) | ((data[offset + 3] & 0xff) << 24);
    }
}
