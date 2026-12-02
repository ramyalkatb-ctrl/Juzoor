package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction11n;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21s;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 5.7.0 regression tests for the offline modding engines. */
public class ModdingToolkitTest {

    @Test
    public void booleanReplacementReturnsTrueInAReWrittenDex() throws Exception {
        File original = buildDex();
        DexBackedDexFile dex = DexFileFactory.loadDexFile(original, null);
        ClassDef cls = onlyClass(dex);
        List<Method> direct = new ArrayList<>();
        List<Method> virtual = new ArrayList<>();
        for (Method method : cls.getDirectMethods()) direct.add(method);
        for (Method method : cls.getVirtualMethods()) {
            if ("isPremium".equals(method.getName())) {
                virtual.add(ModdingToolkit.replace(method,
                        ModdingToolkit.Replacement.value(true)));
            } else {
                virtual.add(method);
            }
        }
        ClassDef rewritten = ModdingToolkit.immutableClass(cls, direct, virtual);
        File output = File.createTempFile("juzoor-mod-bool", ".dex");
        output.deleteOnExit();
        byte[] data = ModdingToolkit.writeDex(Collections.singletonList(rewritten),
                dex.getOpcodes(), output.getParentFile());
        Files.write(output.toPath(), data);

        DexBackedDexFile reloaded = DexFileFactory.loadDexFile(output, null);
        Method patched = find(onlyClass(reloaded), "isPremium");
        assertNotNull(patched);
        List<Instruction> instructions = instructions(patched);
        assertEquals(Opcode.CONST_4, instructions.get(0).getOpcode());
        assertEquals(1, ((Instruction11n) instructions.get(0)).getNarrowLiteral());
        assertEquals(Opcode.RETURN, instructions.get(1).getOpcode());
    }

    @Test
    public void apkRewriteFindsAPremiumGetterAndReplacesItsDex() throws Exception {
        File dex = buildDex();
        File apk = File.createTempFile("juzoor-mod-apk", ".apk");
        apk.deleteOnExit();
        byte[] dexBytes = Files.readAllBytes(dex.toPath());
        try (java.util.zip.ZipOutputStream zip =
                     new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(apk))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("classes.dex"));
            zip.write(dexBytes);
            zip.closeEntry();
        }
        File work = Files.createTempDirectory("juzoor-mod-work").toFile();
        ModdingToolkit.Transform transform = new ModdingToolkit.Transform(null, work);
        java.util.Map<String, byte[]> replacements = transform.rewrite(apk,
                new ModdingToolkit.ClassRule() {
                    @Override
                    public boolean applies(String type) {
                        return type.equals("Lcom/test/Mod;");
                    }

                    @Override
                    public ModdingToolkit.Replacement match(
                            com.android.tools.smali.dexlib2.iface.ClassDef cls,
                            Method method) {
                        return "isPremium".equals(method.getName())
                                ? ModdingToolkit.Replacement.value(true) : null;
                    }
                });
        assertEquals(1, transform.methodsPatched);
        assertEquals(1, transform.classesChanged);
        assertTrue(replacements.containsKey("classes.dex"));
        File rewritten = File.createTempFile("juzoor-mod-rewritten", ".dex");
        rewritten.deleteOnExit();
        Files.write(rewritten.toPath(), replacements.get("classes.dex"));
        DexBackedDexFile reloaded = DexFileFactory.loadDexFile(rewritten, null);
        Method patched = find(onlyClass(reloaded), "isPremium");
        assertNotNull(patched);
        assertEquals(Opcode.CONST_4, instructions(patched).get(0).getOpcode());
    }

    @Test
    public void previewShowsOldAndNewInstructionsWithoutWritingAnApk() throws Exception {
        File dex = buildDex();
        File apk = File.createTempFile("juzoor-mod-preview", ".apk");
        apk.deleteOnExit();
        byte[] dexBytes = Files.readAllBytes(dex.toPath());
        try (java.util.zip.ZipOutputStream zip =
                     new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(apk))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("classes.dex"));
            zip.write(dexBytes);
            zip.closeEntry();
        }
        ModdingToolkit.Preview preview = ModdingToolkit.preview(null, "bool", apk, "", "god");
        assertTrue(preview.found);
        assertTrue(preview.text.contains("isPremium"));
        assertTrue(preview.text.contains("+++ patched"));
        assertTrue(preview.text.contains("const/4"));
        assertEquals(1, preview.methods);
    }

    @Test
    public void templateMethodIsAddedToTheTargetClass() throws Exception {
        File original = buildDex();
        DexBackedDexFile dex = DexFileFactory.loadDexFile(original, null);
        ClassDef cls = onlyClass(dex);
        List<Method> direct = new ArrayList<>();
        List<Method> virtual = new ArrayList<>();
        for (Method method : cls.getDirectMethods()) direct.add(method);
        for (Method method : cls.getVirtualMethods()) virtual.add(method);
        ModdingToolkit.TemplateMethod template =
                ModdingToolkit.buildTemplate(cls.getType(), "coins");
        assertTrue(template.isStatic);
        ModdingToolkit.removeMethod(direct, template.method);
        ModdingToolkit.removeMethod(virtual, template.method);
        direct.add(template.method);
        ClassDef rewritten = ModdingToolkit.immutableClass(cls, direct, virtual);

        File output = File.createTempFile("juzoor-mod-template", ".dex");
        output.deleteOnExit();
        Files.write(output.toPath(), ModdingToolkit.writeDex(
                Collections.singletonList(rewritten), dex.getOpcodes(), output.getParentFile()));

        DexBackedDexFile reloaded = DexFileFactory.loadDexFile(output, null);
        Method coins = find(onlyClass(reloaded), "getCoins");
        assertNotNull(coins);
        assertEquals("I", coins.getReturnType());
        assertEquals(Opcode.CONST, instructions(coins).get(0).getOpcode());
    }

    @Test
    public void templateRemovalReplacesAnExistingMethod() {
        ModdingToolkit.TemplateMethod template =
                ModdingToolkit.buildTemplate("Lcom/test/Mod;", "god");
        List<Method> methods = new ArrayList<>();
        methods.add(template.method);
        methods.add(template.method);
        ModdingToolkit.removeMethod(methods, template.method);
        assertTrue(methods.isEmpty());
    }

    @Test
    public void prefValueReplacementOnlyTouchesTheRequestedKey() {
        String xml = "<map>\n"
                + "  <int name=\"coins\" value=\"100\" />\n"
                + "  <int name=\"gems\" value=\"5\" />\n"
                + "</map>\n";
        String updated = ModdingToolkit.replacePrefValue(xml, "coins", 999L);
        assertTrue(updated.contains("<int name=\"coins\" value=\"999\" />"));
        assertTrue(updated.contains("<int name=\"gems\" value=\"5\" />"));
    }

    @Test
    public void currencyScannerFindsMatchingPreferenceKeys() throws Exception {
        File xml = File.createTempFile("juzoor-prefs", ".xml");
        xml.deleteOnExit();
        String data = "<map>\n"
                + "  <int name=\"total_coins\" value=\"42\" />\n"
                + "  <int name=\"level\" value=\"7\" />\n"
                + "  <long name=\"gems\" value=\"900\" />\n"
                + "</map>\n";
        Files.write(xml.toPath(), data.getBytes(StandardCharsets.UTF_8));
        List<ModdingToolkit.CurrencyHit> hits = new ArrayList<>();
        ModdingToolkit.scanPrefs(xml, "assets/prefs.xml", hits);
        assertEquals(2, hits.size());
        assertEquals("total_coins", hits.get(0).key);
        assertEquals(42L, hits.get(0).value);
        assertEquals("gems", hits.get(1).key);
        assertEquals(900L, hits.get(1).value);
    }

    private static File buildDex() throws Exception {
        MethodImplementation noArgsFalse = new com.android.tools.smali.dexlib2.immutable
                .ImmutableMethodImplementation(1, Arrays.asList(
                new ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
                new ImmutableInstruction11x(Opcode.RETURN, 0)),
                Collections.emptyList(), Collections.emptyList());
        MethodImplementation emptyDamage = new com.android.tools.smali.dexlib2.immutable
                .ImmutableMethodImplementation(2, Collections.singletonList(
                new ImmutableInstruction10x(Opcode.RETURN_VOID)),
                Collections.emptyList(), Collections.emptyList());
        MethodImplementation coinsZero = new com.android.tools.smali.dexlib2.immutable
                .ImmutableMethodImplementation(1, Arrays.asList(
                new ImmutableInstruction21s(Opcode.CONST_16, 0, 0),
                new ImmutableInstruction11x(Opcode.RETURN, 0)),
                Collections.emptyList(), Collections.emptyList());
        int flags = AccessFlags.PUBLIC.getValue();
        List<ImmutableMethod> methods = Arrays.asList(
                new ImmutableMethod("Lcom/test/Mod;", "isPremium",
                        Collections.<ImmutableMethodParameter>emptyList(), "Z", flags,
                        Collections.emptySet(), Collections.emptySet(), noArgsFalse),
                new ImmutableMethod("Lcom/test/Mod;", "getCoins",
                        Collections.<ImmutableMethodParameter>emptyList(), "I", flags,
                        Collections.emptySet(), Collections.emptySet(), coinsZero),
                new ImmutableMethod("Lcom/test/Mod;", "takeDamage",
                        Collections.singletonList(new ImmutableMethodParameter("I",
                                Collections.emptySet(), "amount")), "V", flags,
                        Collections.emptySet(), Collections.emptySet(), emptyDamage));
        ImmutableClassDef cls = new ImmutableClassDef("Lcom/test/Mod;",
                AccessFlags.PUBLIC.getValue(), "Ljava/lang/Object;",
                Collections.<String>emptyList(), "Mod.java", Collections.emptySet(),
                Collections.emptyList(), Collections.emptyList(),
                Collections.<Method>emptyList(), methods);
        File dex = File.createTempFile("juzoor-mod", ".dex");
        dex.deleteOnExit();
        DexPool.writeTo(dex.getAbsolutePath(), new com.android.tools.smali.dexlib2.iface.DexFile() {
            @Override
            public java.util.Set<? extends ClassDef> getClasses() {
                return Collections.singleton(cls);
            }

            @Override
            public com.android.tools.smali.dexlib2.Opcodes getOpcodes() {
                return com.android.tools.smali.dexlib2.Opcodes.getDefault();
            }
        });
        return dex;
    }

    private static ClassDef onlyClass(DexBackedDexFile dex) {
        List<ClassDef> classes = new ArrayList<>(dex.getClasses());
        assertEquals(1, classes.size());
        return classes.get(0);
    }

    private static Method find(ClassDef cls, String name) {
        for (Method method : cls.getMethods()) {
            if (name.equals(method.getName())) return method;
        }
        return null;
    }

    private static List<Instruction> instructions(Method method) {
        List<Instruction> out = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            out.add(instruction);
        }
        return out;
    }
}
