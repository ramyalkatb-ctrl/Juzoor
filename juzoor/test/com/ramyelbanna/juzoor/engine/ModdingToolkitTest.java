package com.ramyelbanna.juzoor.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction51l;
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

    @Test
    public void billingRuleReportsSuccessAndLeavesPurchaseCallbacksAlone() throws Exception {
        File dex = buildBillingDex();
        DexBackedDexFile loaded = DexFileFactory.loadDexFile(dex, null);
        ClassDef purchase = classNamed(loaded, "Lcom/android/billingclient/api/Purchase;");
        ClassDef result = classNamed(loaded, "Lcom/android/billingclient/api/BillingResult;");
        ModdingToolkit.ClassRule rule = ModdingToolkit.iapRule();

        ModdingToolkit.Replacement state = rule.match(purchase,
                find(purchase, "getPurchaseState"));
        assertNotNull(state);
        assertEquals(1L, state.number);
        ModdingToolkit.Replacement code = rule.match(result,
                find(result, "getResponseCode"));
        assertNotNull(code);
        assertEquals(0L, code.number);
        assertNotNull(rule.match(purchase, find(purchase, "isAcknowledged")));
        // 5.8.0: the callback that grants the item must stay intact.
        assertEquals(null, rule.match(purchase, find(purchase, "onPurchasesUpdated")));
    }

    @Test
    public void currencyRuleMaxesCoinGettersAndSkipsCoordinates() throws Exception {
        File dex = buildDex();
        ClassDef cls = onlyClass(DexFileFactory.loadDexFile(dex, null));
        ModdingToolkit.ClassRule rule = ModdingToolkit.currencyRule(4242);

        ModdingToolkit.Replacement coins = rule.match(cls, find(cls, "getCoins"));
        assertNotNull(coins);
        assertEquals(4242L, coins.number);
        ModdingToolkit.Replacement points = rule.match(cls, find(cls, "getPoints"));
        assertNotNull(points);
        assertEquals(4242L, points.number);
        assertEquals(null, rule.match(cls, find(cls, "getPoint")));
        assertEquals(null, rule.match(cls, find(cls, "isPremium")));
    }

    @Test
    public void wideReplacementUsesConstWideAndReturnWide() throws Exception {
        File dex = buildDex();
        ClassDef cls = onlyClass(DexFileFactory.loadDexFile(dex, null));
        Method gold = find(cls, "getGold");
        Method patched = ModdingToolkit.replace(gold,
                ModdingToolkit.Replacement.wide(123456789L));
        List<Instruction> instructions = instructions(patched);
        assertEquals(Opcode.CONST_WIDE, instructions.get(0).getOpcode());
        assertEquals(Opcode.RETURN_WIDE, instructions.get(1).getOpcode());
        assertEquals(2, patched.getImplementation().getRegisterCount());
        assertTrue(ModdingToolkit.replacementSnippet(
                ModdingToolkit.Replacement.wide(123456789L)).contains("return-wide"));
    }

    @Test
    public void unlockAmountDefaultsAndCaps() {
        assertEquals(999999999L, ModdingToolkit.clampAmount(null));
        assertEquals(999999999L, ModdingToolkit.clampAmount("not-a-number"));
        assertEquals(1L, ModdingToolkit.clampAmount("0"));
        assertEquals(500L, ModdingToolkit.clampAmount("500"));
        assertEquals(Integer.MAX_VALUE,
                ModdingToolkit.clampAmount("99999999999"));
    }

    @Test
    public void unlockRulePatchesBillingAndCurrencyInOnePass() throws Exception {
        File apk = File.createTempFile("juzoor-unlock", ".apk");
        apk.deleteOnExit();
        byte[] billing = Files.readAllBytes(buildBillingDex().toPath());
        byte[] game = Files.readAllBytes(buildDex().toPath());
        try (java.util.zip.ZipOutputStream zip =
                     new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(apk))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("classes.dex"));
            zip.write(billing);
            zip.closeEntry();
            zip.putNextEntry(new java.util.zip.ZipEntry("classes2.dex"));
            zip.write(game);
            zip.closeEntry();
        }
        File work = Files.createTempDirectory("juzoor-unlock-work").toFile();
        ModdingToolkit.Transform transform = new ModdingToolkit.Transform(null, work);
        java.util.Map<String, byte[]> replacements = transform.rewrite(apk,
                ModdingToolkit.unlockRule(777, true));
        assertEquals(2, replacements.size());
        assertTrue(transform.methodsPatched > 0);

        DexBackedDexFile patchedBilling = load(replacements.get("classes.dex"));
        ClassDef purchase = classNamed(patchedBilling,
                "Lcom/android/billingclient/api/Purchase;");
        Method state = find(purchase, "getPurchaseState");
        assertEquals(Opcode.CONST_4, instructions(state).get(0).getOpcode());
        assertEquals(1, ((Instruction11n) instructions(state).get(0)).getNarrowLiteral());
        // The delivery callback must keep its original body.
        assertEquals(Opcode.RETURN_VOID,
                instructions(find(purchase, "onPurchasesUpdated")).get(0).getOpcode());

        DexBackedDexFile patchedGame = load(replacements.get("classes2.dex"));
        ClassDef gameClass = onlyClass(patchedGame);
        Method coins = find(gameClass, "getCoins");
        assertEquals(777, ((com.android.tools.smali.dexlib2.iface.instruction
                .NarrowLiteralInstruction) instructions(coins).get(0)).getNarrowLiteral());
        Method gold = find(gameClass, "getGold");
        assertEquals(Opcode.CONST_WIDE, instructions(gold).get(0).getOpcode());
        assertEquals(Opcode.RETURN_WIDE, instructions(gold).get(1).getOpcode());
        assertEquals(Opcode.CONST_4,
                instructions(find(gameClass, "checkSignature")).get(0).getOpcode());
        assertEquals(Opcode.CONST_4,
                instructions(find(gameClass, "allow")).get(0).getOpcode());
    }

    @Test
    public void unlockPreviewListsBillingAndCurrencyMatches() throws Exception {
        File apk = File.createTempFile("juzoor-unlock-preview", ".apk");
        apk.deleteOnExit();
        byte[] billing = Files.readAllBytes(buildBillingDex().toPath());
        byte[] game = Files.readAllBytes(buildDex().toPath());
        try (java.util.zip.ZipOutputStream zip =
                     new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(apk))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("classes.dex"));
            zip.write(billing);
            zip.closeEntry();
            zip.putNextEntry(new java.util.zip.ZipEntry("classes2.dex"));
            zip.write(game);
            zip.closeEntry();
        }
        ModdingToolkit.Preview preview = ModdingToolkit.preview(null, "unlock", apk,
                "777", "");
        assertTrue(preview.found);
        assertTrue(preview.text.contains("getPurchaseState"));
        assertTrue(preview.text.contains("getCoins"));
        assertTrue(preview.text.contains("Currency getters will return 777"));
        assertFalse(preview.text.contains("onPurchasesUpdated"));
    }

    private static DexBackedDexFile load(byte[] bytes) throws Exception {
        File file = File.createTempFile("juzoor-reloaded", ".dex");
        file.deleteOnExit();
        Files.write(file.toPath(), bytes);
        return DexFileFactory.loadDexFile(file, null);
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
        MethodImplementation goldZero = new com.android.tools.smali.dexlib2.immutable
                .ImmutableMethodImplementation(2, Arrays.asList(
                new ImmutableInstruction51l(Opcode.CONST_WIDE, 0, 0L),
                new ImmutableInstruction11x(Opcode.RETURN_WIDE, 0)),
                Collections.emptyList(), Collections.emptyList());
        int flags = AccessFlags.PUBLIC.getValue();
        List<ImmutableMethod> methods = Arrays.asList(
                new ImmutableMethod("Lcom/test/Mod;", "isPremium",
                        Collections.<ImmutableMethodParameter>emptyList(), "Z", flags,
                        Collections.emptySet(), Collections.emptySet(), noArgsFalse),
                new ImmutableMethod("Lcom/test/Mod;", "getCoins",
                        Collections.<ImmutableMethodParameter>emptyList(), "I", flags,
                        Collections.emptySet(), Collections.emptySet(), coinsZero),
                new ImmutableMethod("Lcom/test/Mod;", "getPoints",
                        Collections.<ImmutableMethodParameter>emptyList(), "I", flags,
                        Collections.emptySet(), Collections.emptySet(), coinsZero),
                new ImmutableMethod("Lcom/test/Mod;", "getPoint",
                        Collections.<ImmutableMethodParameter>emptyList(), "I", flags,
                        Collections.emptySet(), Collections.emptySet(), coinsZero),
                new ImmutableMethod("Lcom/test/Mod;", "getGold",
                        Collections.<ImmutableMethodParameter>emptyList(), "J", flags,
                        Collections.emptySet(), Collections.emptySet(), goldZero),
                new ImmutableMethod("Lcom/test/Mod;", "checkSignature",
                        Collections.<ImmutableMethodParameter>emptyList(), "Z", flags,
                        Collections.emptySet(), Collections.emptySet(), noArgsFalse),
                new ImmutableMethod("Lcom/test/Mod;", "allow",
                        Collections.<ImmutableMethodParameter>emptyList(), "Z", flags,
                        Collections.emptySet(), Collections.emptySet(), noArgsFalse),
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

    /** A minimal billing-library shape for the 5.8.0 store-rule tests. */
    private static File buildBillingDex() throws Exception {
        MethodImplementation zero = new com.android.tools.smali.dexlib2.immutable
                .ImmutableMethodImplementation(1, Arrays.asList(
                new ImmutableInstruction21s(Opcode.CONST_16, 0, 0),
                new ImmutableInstruction11x(Opcode.RETURN, 0)),
                Collections.emptyList(), Collections.emptyList());
        MethodImplementation falseValue = new com.android.tools.smali.dexlib2.immutable
                .ImmutableMethodImplementation(1, Arrays.asList(
                new ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
                new ImmutableInstruction11x(Opcode.RETURN, 0)),
                Collections.emptyList(), Collections.emptyList());
        MethodImplementation emptyCallback = new com.android.tools.smali.dexlib2.immutable
                .ImmutableMethodImplementation(3, Collections.singletonList(
                new ImmutableInstruction10x(Opcode.RETURN_VOID)),
                Collections.emptyList(), Collections.emptyList());
        int flags = AccessFlags.PUBLIC.getValue();
        List<ImmutableMethod> purchase = Arrays.asList(
                new ImmutableMethod("Lcom/android/billingclient/api/Purchase;",
                        "getPurchaseState", Collections.<ImmutableMethodParameter>emptyList(),
                        "I", flags, Collections.emptySet(), Collections.emptySet(), zero),
                new ImmutableMethod("Lcom/android/billingclient/api/Purchase;",
                        "isAcknowledged", Collections.<ImmutableMethodParameter>emptyList(),
                        "Z", flags, Collections.emptySet(), Collections.emptySet(), falseValue),
                new ImmutableMethod("Lcom/android/billingclient/api/Purchase;",
                        "onPurchasesUpdated", Arrays.asList(
                        new ImmutableMethodParameter(
                                "Lcom/android/billingclient/api/BillingResult;",
                                Collections.emptySet(), null),
                        new ImmutableMethodParameter("Ljava/util/List;",
                                Collections.emptySet(), null)), "V", flags,
                        Collections.emptySet(), Collections.emptySet(), emptyCallback));
        List<ImmutableMethod> result = Collections.singletonList(
                new ImmutableMethod("Lcom/android/billingclient/api/BillingResult;",
                        "getResponseCode", Collections.<ImmutableMethodParameter>emptyList(),
                        "I", flags, Collections.emptySet(), Collections.emptySet(), zero));
        ImmutableClassDef purchaseClass = new ImmutableClassDef(
                "Lcom/android/billingclient/api/Purchase;", AccessFlags.PUBLIC.getValue(),
                "Ljava/lang/Object;", Collections.<String>emptyList(), "Purchase.java",
                Collections.emptySet(), Collections.emptyList(), Collections.emptyList(),
                Collections.<Method>emptyList(), purchase);
        ImmutableClassDef resultClass = new ImmutableClassDef(
                "Lcom/android/billingclient/api/BillingResult;", AccessFlags.PUBLIC.getValue(),
                "Ljava/lang/Object;", Collections.<String>emptyList(), "BillingResult.java",
                Collections.emptySet(), Collections.emptyList(), Collections.emptyList(),
                Collections.<Method>emptyList(), result);
        File dex = File.createTempFile("juzoor-billing", ".dex");
        dex.deleteOnExit();
        DexPool.writeTo(dex.getAbsolutePath(), new com.android.tools.smali.dexlib2.iface.DexFile() {
            @Override
            public java.util.Set<? extends ClassDef> getClasses() {
                return new java.util.LinkedHashSet<>(Arrays.asList(purchaseClass, resultClass));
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

    private static ClassDef classNamed(DexBackedDexFile dex, String type) {
        for (ClassDef cls : dex.getClasses()) {
            if (type.equals(cls.getType())) return cls;
        }
        throw new AssertionError("missing class " + type);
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
