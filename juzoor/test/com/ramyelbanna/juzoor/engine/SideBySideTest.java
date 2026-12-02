package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.zip.Adler32;

/** 5.9.0 regression tests for the side-by-side package rewriter. */
public class SideBySideTest {

    private static final String FROM = "com.example.game";
    private static final String TO = "com.example.jz1x";

    @Test
    public void suggestedCloneKeepsLengthAndIsAValidPackage() {
        Set<String> taken = new HashSet<>();
        taken.add(FROM);
        String clone = SideBySide.suggestClonePackage(FROM, taken);
        assertEquals(FROM.length(), clone.length());
        assertNotEquals(FROM, clone);
        assertTrue(clone, SideBySide.isPackageName(clone));
        taken.add(clone);
        String second = SideBySide.suggestClonePackage(FROM, taken);
        assertNotEquals(clone, second);
        assertTrue(second, SideBySide.isPackageName(second));
    }

    @Test
    public void manifestRewritesIdentityButNotComponentClassNames() {
        String className = FROM + ".MainActivity";
        String[] strings = {"manifest", "package", FROM, "provider", "authorities",
                FROM + ".files", "activity", "name", className, "other.value"};
        byte[] axml = axml(strings);
        assertEquals(2, BinaryPatcher.countManifest(axml, FROM));
        byte[] patched = BinaryPatcher.renameManifest(axml, FROM, TO);
        assertEquals(0, BinaryPatcher.countManifest(patched, FROM));
        String text = new String(patched, StandardCharsets.UTF_8);
        assertTrue(text.contains(TO));
        assertTrue(text.contains(TO + ".files"));
        // The activity class name must keep its original package: the DEX
        // still declares Lcom/example/game/MainActivity;.
        assertTrue(text.contains(className));
    }

    @Test
    public void relativeComponentNamesAreExpandedBeforeThePackageMoves() {
        String[] strings = {"manifest", "package", FROM, "activity", "name", ".MainActivity"};
        byte[] axml = axml(strings);
        byte[] patched = BinaryPatcher.renameManifest(axml, FROM, TO);
        String text = new String(patched, StandardCharsets.UTF_8);
        assertTrue(text.contains(TO));
        // Android expands ".MainActivity" against the manifest package. The
        // clone must keep the original absolute class, not clone.MainActivity.
        assertTrue(text.contains(FROM + ".MainActivity"));
        assertFalse(text.contains(TO + ".MainActivity"));
        assertEquals(0, BinaryPatcher.countManifest(patched, FROM));
    }

    @Test
    public void resourceTableRewritesStringPoolAndPackageHeader() {
        String[] strings = {FROM, FROM + ".provider", "unrelated"};
        byte[] arsc = arsc(strings);
        assertEquals(3, BinaryPatcher.countResources(arsc, FROM));
        byte[] patched = BinaryPatcher.renameResources(arsc, FROM, TO);
        assertEquals(0, BinaryPatcher.countResources(patched, FROM));
        String text = new String(patched, StandardCharsets.UTF_8);
        assertTrue(text.contains(TO));
        // The package header is a fixed 128-char UTF-16 field after the
        // 12-byte table header and the global string pool.
        int packageStart = 12 + utf8Pool(strings).length;
        assertEquals(TO, new String(patched, packageStart + 12,
                TO.length() * 2, StandardCharsets.UTF_16LE));
    }

    @Test
    public void dexRewritesClassDescriptorAndStringConstantAndChecksum() throws Exception {
        File original = buildDex();
        byte[] data = Files.readAllBytes(original.toPath());
        // The const-string literal contains the package; the class descriptor
        // deliberately keeps its original slash-form name.
        assertEquals(1, BinaryPatcher.countDex(data, FROM));
        byte[] patched = BinaryPatcher.renameDex(data, FROM, TO);
        assertEquals(0, BinaryPatcher.countDex(patched, FROM));

        File output = File.createTempFile("juzoor-side-by-side", ".dex");
        output.deleteOnExit();
        Files.write(output.toPath(), patched);
        DexBackedDexFile dex = DexFileFactory.loadDexFile(output, null);
        ClassDef cls = dex.getClasses().iterator().next();
        assertEquals("Lcom/example/game/Main;", cls.getType());
        boolean found = false;
        for (com.android.tools.smali.dexlib2.iface.Method method : cls.getVirtualMethods()) {
            for (com.android.tools.smali.dexlib2.iface.instruction.Instruction instruction
                    : method.getImplementation().getInstructions()) {
                if (instruction instanceof ReferenceInstruction
                        && ((ReferenceInstruction) instruction).getReference()
                        instanceof StringReference) {
                    String value = ((StringReference)
                            ((ReferenceInstruction) instruction).getReference()).getString();
                    assertEquals(TO, value);
                    found = true;
                }
            }
        }
        assertTrue("const-string was rewritten", found);

        Adler32 adler = new Adler32();
        adler.update(patched, 12, patched.length - 12);
        int expected = ByteBuffer.wrap(patched, 8, 4)
                .order(ByteOrder.LITTLE_ENDIAN).getInt();
        assertEquals(expected, (int) adler.getValue());
    }

    private static File buildDex() throws Exception {
        File file = File.createTempFile("juzoor-side-by-side-src", ".dex");
        file.deleteOnExit();
        ImmutableMethod method = new ImmutableMethod(
                "Lcom/example/game/Main;", "id",
                Collections.emptyList(), "Ljava/lang/String;",
                AccessFlags.PUBLIC.getValue() | AccessFlags.STATIC.getValue(),
                null, null,
                new ImmutableMethodImplementation(1,
                        java.util.Arrays.asList(
                                new ImmutableInstruction21c(Opcode.CONST_STRING, 0,
                                        new ImmutableStringReference(FROM)),
                                new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                        Collections.emptyList(), Collections.emptyList()));
        ImmutableClassDef cls = new ImmutableClassDef(
                "Lcom/example/game/Main;", AccessFlags.PUBLIC.getValue(),
                "Ljava/lang/Object;", null, null, null, null, null,
                Collections.<com.android.tools.smali.dexlib2.iface.Method>emptyList(),
                Collections.singletonList(method));
        final Set<ClassDef> classes = new LinkedHashSet<>();
        classes.add(cls);
        DexPool.writeTo(file.getAbsolutePath(), new com.android.tools.smali.dexlib2.iface.DexFile() {
            @Override
            public Set<? extends ClassDef> getClasses() {
                return classes;
            }

            @Override
            public Opcodes getOpcodes() {
                return Opcodes.getDefault();
            }
        });
        return file;
    }

    /** Minimal AXML: header + UTF-8 string pool + three elements. */
    private static byte[] axml(String[] strings) {
        if (strings.length == 6) {
            ByteArrayOutputStream chunks = new ByteArrayOutputStream();
            startElement(chunks, 0, new int[][]{{1, 2}}); // manifest/package
            startElement(chunks, 3, new int[][]{{4, 5}}); // activity/name
            return assemble(strings, chunks.toByteArray());
        }
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        startElement(chunks, 0, new int[][]{{1, 2}}); // manifest/package
        startElement(chunks, 3, new int[][]{{4, 5}}); // provider/authorities
        startElement(chunks, 6, new int[][]{{7, 8}}); // activity/name (class)
        return assemble(strings, chunks.toByteArray());
    }

    private static byte[] assemble(String[] strings, byte[] body) {
        byte[] pool = utf8Pool(strings);
        ByteBuffer out = ByteBuffer.allocate(8 + pool.length + body.length)
                .order(ByteOrder.LITTLE_ENDIAN);
        out.putShort((short) 0x0003);
        out.putShort((short) 8);
        out.putInt(8 + pool.length + body.length);
        out.put(pool);
        out.put(body);
        return out.array();
    }

    private static void startElement(ByteArrayOutputStream out, int nameIndex,
                                     int[][] attributes) {
        int size = 16 + 20 + attributes.length * 20;
        ByteBuffer chunk = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        chunk.putShort((short) 0x0102);
        chunk.putShort((short) 16);
        chunk.putInt(size);
        chunk.putInt(0);
        chunk.putInt(0);
        chunk.putInt(-1);
        chunk.putInt(nameIndex);
        chunk.putShort((short) 20);
        chunk.putShort((short) 20);
        chunk.putShort((short) attributes.length);
        chunk.putShort((short) 0);
        chunk.putShort((short) 0);
        chunk.putShort((short) 0);
        for (int[] attribute : attributes) {
            chunk.putInt(-1);
            chunk.putInt(attribute[0]);
            chunk.putInt(attribute[1]);
            chunk.putShort((short) 8);
            chunk.put((byte) 0);
            chunk.put((byte) 0x03);
            chunk.putInt(attribute[1]);
        }
        out.write(chunk.array(), 0, chunk.capacity());
    }

    /** Minimal resource table: header + global pool + one package chunk. */
    private static byte[] arsc(String[] strings) {
        byte[] pool = utf8Pool(strings);
        int packageSize = 0x120;
        ByteBuffer out = ByteBuffer.allocate(12 + pool.length + packageSize)
                .order(ByteOrder.LITTLE_ENDIAN);
        out.putShort((short) 0x0002);
        out.putShort((short) 12);
        out.putInt(12 + pool.length + packageSize);
        out.putInt(1);
        out.put(pool);
        out.putShort((short) 0x0200);
        out.putShort((short) 0x120);
        out.putInt(0x120);
        out.putInt(0x7f);
        for (int i = 0; i < 128; i++) {
            out.putChar(i < FROM.length() ? FROM.charAt(i) : 0);
        }
        while (out.position() < out.capacity()) out.put((byte) 0);
        return out.array();
    }

    private static byte[] utf8Pool(String[] values) {
        int header = 28;
        int offsetsSize = values.length * 4;
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offsets = new int[values.length];
        for (int i = 0; i < values.length; i++) {
            offsets[i] = data.size();
            byte[] text = values[i].getBytes(StandardCharsets.UTF_8);
            // ResStringPool UTF-8: UTF-16 length, then UTF-8 byte length.
            data.write(text.length);
            data.write(text.length);
            data.write(text, 0, text.length);
            data.write(0);
        }
        int stringsStart = header + offsetsSize;
        int size = stringsStart + data.size();
        ByteBuffer out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        out.putShort((short) 0x0001);
        out.putShort((short) header);
        out.putInt(size);
        out.putInt(values.length);
        out.putInt(0);
        out.putInt(0x100); // UTF-8 flag
        out.putInt(stringsStart);
        out.putInt(0);
        for (int offset : offsets) out.putInt(offset);
        out.put(data.toByteArray());
        return out.array();
    }
}
