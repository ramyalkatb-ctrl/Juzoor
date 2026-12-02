package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.util.Log;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21s;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.ramyelbanna.juzoor.core.KeystoreUtil;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Juzoor 5.4.1 - the offline modding suite.
 *
 * <p>Unlike the earlier tools that write a Smali tree for apktool, this engine
 * rewrites the DEX files in place with the bundled dexlib2 writer, copies every
 * untouched archive entry byte-for-byte, and signs the result with the built-in
 * test key. The original APK is never modified.</p>
 *
 * <p>Everything here is local: billing callbacks, premium flags, ad SDK
 * methods, device getters, template methods, SQLite rows and preference XML
 * values. Server-side receipts and remote checks are explicitly out of scope;
 * the UI shows that warning before the first run.</p>
 */
public final class ModdingToolkit {

    public static final String[] IDS = {"iap", "bool", "ads", "spoof", "template"};
    public static final String[] TEMPLATES = {"god", "ammo", "coins", "health", "damage"};

    private static final String[] BILLING_PREFIXES = {
            "Lcom/android/billingclient/", "Lcom/unity/purchasing/",
            "Lcom/unity3d/iap/", "Lcom/amazon/device/iap/"
    };
    private static final String[] BILLING_METHODS = {
            "onPurchase", "onPurchasesUpdated", "acknowledgePurchase", "consumeAsync",
            "queryPurchases", "queryPurchasesAsync", "launchBillingFlow",
            "isFeatureSupported", "isReady"
    };
    private static final String[] PREMIUM_METHODS = {
            "isPremium", "isPro", "isVip", "hasPremium", "isSubscribed", "isPurchased",
            "isAdFree", "isPaid", "getPremium", "isUnlocked", "isFullVersion",
            "isProVersion", "isPremiumUser"
    };
    private static final String[] AD_PREFIXES = {
            "Lcom/google/android/gms/ads/", "Lcom/google/ads/", "Lcom/facebook/ads/",
            "Lcom/unity3d/ads/", "Lcom/unity3d/services/ads/", "Lcom/applovin/",
            "Lcom/amazon/device/ads/", "Lcom/mopub/", "Lcom/google/firebase/analytics/",
            "Lcom/google/android/gms/analytics/", "Lcom/flurry/", "Lcom/amplitude/",
            "Lcom/mixpanel/", "Lcom/adjust/sdk/"
    };
    private static final String[] AD_METHODS = {
            "loadAd", "show", "showAd", "requestAd", "load", "initialize",
            "onAdLoaded", "onAdFailedToLoad", "logEvent", "track", "recordEvent",
            "recordScreenView", "sendEvent", "setUserId", "setAnalyticsCollectionEnabled"
    };
    private static final String[] SPOOF_METHODS = {
            "getAndroidId", "getDeviceId", "getImei", "getMeid", "getMacAddress",
            "getSerial", "getAdvertisingId", "getSubscriberId", "getSimSerialNumber"
    };
    private static final Pattern KEYWORD = Pattern.compile(
            "(?i)(coin|gem|gold|cash|diamond|credit|token|money|balance|buck)");
    private static final Pattern PREF_INT = Pattern.compile(
            "<(int|long)\\s+name=\"([^\"]+)\"\\s+value=\"(-?\\d+)\"\\s*/>");
    private static final SecureRandom RANDOM = new SecureRandom();

    private ModdingToolkit() {
    }

    /* ------------------------------------------------------------------ */
    /* Public entry points                                                */
    /* ------------------------------------------------------------------ */

    /** Runs one DEX modding engine and returns a readable report. */
    public static String run(Context ctx, String id, File apk, String arg,
                             String template, File out) {
        File dir = outDir(ctx, out);
        try {
            if (apk == null || !apk.isFile()) throw new IOException("APK not found");
            if ("iap".equals(id)) return iapBypass(ctx, apk, dir);
            if ("bool".equals(id)) return booleanPatcher(ctx, apk, dir);
            if ("ads".equals(id)) return adNuke(ctx, apk, dir);
            if ("spoof".equals(id)) return deviceSpoofer(ctx, apk, dir);
            if ("template".equals(id)) return templates(ctx, apk, arg, template, dir);
            throw new IOException("Unknown modding engine: " + id);
        } catch (Throwable t) {
            Log.e("ModdingToolkit", "[" + id + "] failed", t);
            return "Modding engine failed: " + t;
        }
    }

    /* ------------------------------------------------------------------ */
    /* 1. Deep IAP bypass scanner                                         */
    /* ------------------------------------------------------------------ */

    static String iapBypass(Context ctx, File apk, File out) throws Exception {
        Transform t = new Transform(ctx, out);
        t.scan(apk, new ClassRule() {
            @Override
            public boolean applies(String type) {
                return startsWithAny(type, BILLING_PREFIXES);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (method.getImplementation() == null) return null;
                if (!contains(BILLING_METHODS, method.getName())) return null;
                Replacement r = earlyReturn(method);
                if (r != null) {
                    r.label = sdkName(cls.getType()) + " · " + method.getName();
                }
                return r;
            }
        });
        File output = t.methodsPatched == 0 ? null : t.output;
        StringBuilder sb = new StringBuilder();
        sb.append("DEEP IAP BYPASS SCANNER\n========================\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Classes read:   ").append(t.classesRead).append('\n');
        sb.append("Methods patched:").append(' ').append(t.methodsPatched).append('\n');
        sb.append("Classes changed:").append(' ').append(t.classesChanged).append('\n');
        sb.append("Billing SDKs:   ").append(t.labels.isEmpty() ? "none detected" : join(t.labels)).append('\n');
        sb.append("Output:         ").append(output == null ? "none (input unchanged)" : output.getAbsolutePath()).append('\n');
        sb.append("Signing:        ").append(t.signature).append("\n\n");
        if (t.methodsPatched == 0) {
            sb.append("No purchase callback with a patchable signature was found.\n");
        } else {
            sb.append("Void callbacks now return immediately; boolean API checks return true.\n");
            sb.append("Object-returning purchase queries are left untouched to avoid a\n");
            sb.append("NullPointerException in the host app.\n");
        }
        sb.append("\nOffline only: server-side receipts and remote entitlement checks are\n");
        sb.append("not modified and cannot be bypassed by this tool.\n");
        Log.i("ModdingToolkit", "IAP bypass: " + t.methodsPatched + " method(s)"
                + (output == null ? "" : ", " + output.getName()));
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 2. Premium / Pro boolean auto-patcher                              */
    /* ------------------------------------------------------------------ */

    static String booleanPatcher(Context ctx, File apk, File out) throws Exception {
        Transform t = new Transform(ctx, out);
        t.scan(apk, new ClassRule() {
            @Override
            public boolean applies(String type) {
                return !type.startsWith("Landroid/") && !type.startsWith("Ljava/")
                        && !type.startsWith("Lkotlin/") && !type.startsWith("Lkotlinx/")
                        && !type.startsWith("Lcom/google/gson/");
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"Z".equals(method.getReturnType())) return null;
                if (method.getImplementation() == null) return null;
                if (!contains(PREMIUM_METHODS, method.getName())) return null;
                Replacement r = Replacement.value(true);
                r.label = cls.getType() + "->" + method.getName();
                return r;
            }
        });
        File output = t.methodsPatched == 0 ? null : t.output;
        StringBuilder sb = new StringBuilder();
        sb.append("PREMIUM / PRO BOOLEAN AUTO-PATCHER\n==================================\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Classes read:   ").append(t.classesRead).append('\n');
        sb.append("Getters forced: ").append(t.methodsPatched).append('\n');
        sb.append("Classes changed:").append(' ').append(t.classesChanged).append('\n');
        sb.append("Output:         ").append(output == null ? "none (input unchanged)" : output.getAbsolutePath()).append('\n');
        sb.append("Signing:        ").append(t.signature).append("\n\n");
        if (t.methodsPatched == 0) {
            sb.append("No isPremium/isPro/isVip style boolean getter was found.\n");
        } else {
            sb.append("Matched getters:\n");
            for (String label : t.labels) sb.append("  · ").append(label).append('\n');
            sb.append("\nFields, constructors and server checks are untouched; only methods that\n");
            sb.append("already returned a boolean were rewritten.\n");
        }
        Log.i("ModdingToolkit", "Boolean patcher: " + t.methodsPatched + " getter(s)"
                + (output == null ? "" : ", " + output.getName()));
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 3. Ad & analytics nuke                                             */
    /* ------------------------------------------------------------------ */

    static String adNuke(Context ctx, File apk, File out) throws Exception {
        Transform t = new Transform(ctx, out);
        t.scan(apk, new ClassRule() {
            @Override
            public boolean applies(String type) {
                return startsWithAny(type, AD_PREFIXES);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (method.getImplementation() == null) return null;
                if (!contains(AD_METHODS, method.getName())) return null;
                if (!"V".equals(method.getReturnType())) return null;
                Replacement r = Replacement.voidReturn();
                r.label = sdkName(cls.getType()) + " · " + method.getName();
                return r;
            }
        });
        File output = t.methodsPatched == 0 ? null : t.output;
        StringBuilder sb = new StringBuilder();
        sb.append("AD & ANALYTICS NUKE\n===================\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Classes read:   ").append(t.classesRead).append('\n');
        sb.append("Methods nuked:  ").append(t.methodsPatched).append('\n');
        sb.append("Classes changed:").append(' ').append(t.classesChanged).append('\n');
        sb.append("SDKs detected:  ").append(t.labels.isEmpty() ? "none" : join(t.labels)).append('\n');
        sb.append("Output:         ").append(output == null ? "none (input unchanged)" : output.getAbsolutePath()).append('\n');
        sb.append("Signing:        ").append(t.signature).append("\n\n");
        if (t.methodsPatched == 0) {
            sb.append("No supported ad or analytics SDK method was found.\n");
        } else {
            sb.append("SDK classes are kept so the verifier and the manifest stay intact, but\n");
            sb.append("banner/interstitial loads and analytics tracking methods return at once.\n");
        }
        Log.i("ModdingToolkit", "Ad nuke: " + t.methodsPatched + " method(s)"
                + (output == null ? "" : ", " + output.getName()));
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 4. Device & anti-ban spoofer                                       */
    /* ------------------------------------------------------------------ */

    static String deviceSpoofer(Context ctx, File apk, File out) throws Exception {
        Transform t = new Transform(ctx, out);
        final Map<String, String> generated = new LinkedHashMap<>();
        t.scan(apk, new ClassRule() {
            @Override
            public boolean applies(String type) {
                return !type.startsWith("Landroid/") && !type.startsWith("Ljava/")
                        && !type.startsWith("Lkotlin/") && !type.startsWith("Lkotlinx/");
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"Ljava/lang/String;".equals(method.getReturnType())) return null;
                if (method.getImplementation() == null) return null;
                if (!contains(SPOOF_METHODS, method.getName())) return null;
                String value = generated.get(cls.getType() + "->" + method.getName());
                if (value == null) {
                    value = randomDeviceValue(method.getName());
                    generated.put(cls.getType() + "->" + method.getName(), value);
                }
                Replacement r = Replacement.string(value);
                r.label = cls.getType() + "->" + method.getName() + " = " + value;
                return r;
            }
        });
        File output = t.methodsPatched == 0 ? null : t.output;
        StringBuilder sb = new StringBuilder();
        sb.append("DEVICE & ANTI-BAN SPOOFER\n=========================\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Classes read:   ").append(t.classesRead).append('\n');
        sb.append("Getters patched:").append(' ').append(t.methodsPatched).append('\n');
        sb.append("Classes changed:").append(' ').append(t.classesChanged).append('\n');
        sb.append("Output:         ").append(output == null ? "none (input unchanged)" : output.getAbsolutePath()).append('\n');
        sb.append("Signing:        ").append(t.signature).append("\n\n");
        if (t.methodsPatched == 0) {
            sb.append("No app-level Android ID, IMEI, serial or MAC getter was found.\n");
        } else {
            sb.append("New values:\n");
            for (String label : t.labels) sb.append("  · ").append(label).append('\n');
            sb.append("\nOnly methods defined inside the APK are rewritten. System services,\n");
            sb.append("native SDKs and hardware values are not changed.\n");
        }
        Log.i("ModdingToolkit", "Device spoofer: " + t.methodsPatched + " getter(s)"
                + (output == null ? "" : ", " + output.getName()));
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 5. Smali mod templates library                                     */
    /* ------------------------------------------------------------------ */

    static String templates(Context ctx, File apk, String targetClass, String template, File out)
            throws Exception {
        String id = template == null || template.isEmpty() ? "god" : template;
        if (!contains(TEMPLATES, id)) throw new IOException("Unknown template: " + id);
        Transform t = new Transform(ctx, out);
        t.template(apk, targetClass, id);
        File output = t.output;
        StringBuilder sb = new StringBuilder();
        sb.append("SMALI MOD TEMPLATES LIBRARY\n===========================\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Template:       ").append(templateLabel(id)).append('\n');
        sb.append("Target class:   ").append(t.targetClass).append('\n');
        sb.append("Method:         ").append(t.targetMethod).append('\n');
        sb.append("Classes read:   ").append(t.classesRead).append('\n');
        sb.append("Output:         ").append(output.getAbsolutePath()).append('\n');
        sb.append("Signing:        ").append(t.signature).append("\n\n");
        sb.append("The method was injected next to the existing class methods. Call it from\n");
        sb.append("your own Smali, a Frida hook or an Xposed module; it is not wired into\n");
        sb.append("the host app automatically.\n");
        Log.i("ModdingToolkit", "Template " + id + " injected into " + t.targetClass);
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 6. Game currency injector - SQLite and shared-preference XML       */
    /* ------------------------------------------------------------------ */

    public static final class CurrencyHit {
        public final String id;
        public final String kind;
        public final String entry;
        public final String table;
        public final String column;
        public final long rowId;
        public final String key;
        public final long value;
        public Long newValue;

        CurrencyHit(String kind, String entry, String table, String column, long rowId,
                    String key, long value) {
            this.kind = kind;
            this.entry = entry;
            this.table = table == null ? "" : table;
            this.column = column == null ? "" : column;
            this.rowId = rowId;
            this.key = key == null ? "" : key;
            this.value = value;
            this.id = kind + "|" + entry + "|" + this.table + "|" + this.column + "|"
                    + rowId + "|" + this.key;
        }

        public String label() {
            if ("db".equals(kind)) return table + "." + column + " [" + rowId + "]";
            return key;
        }

        public long current() {
            return newValue == null ? value : newValue;
        }
    }

    /** Scans an APK for editable local currency values. */
    public static List<CurrencyHit> scanCurrency(File apk, File work) throws IOException {
        List<CurrencyHit> hits = new ArrayList<>();
        File root = new File(work, "currency-" + System.currentTimeMillis());
        root.mkdirs();
        ZipFile zip = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> en = zip.entries();
            int index = 0;
            while (en.hasMoreElements()) {
                ZipEntry entry = en.nextElement();
                if (entry.isDirectory() || !isCurrencyEntry(entry.getName())) continue;
                if (entry.getSize() > 64L * 1024 * 1024) continue;
                File target = new File(root, (index++) + "-" + new File(entry.getName()).getName());
                writeStream(zip.getInputStream(entry), target);
                if (entry.getName().toLowerCase(Locale.US).endsWith(".xml")) {
                    scanPrefs(target, entry.getName(), hits);
                } else {
                    scanDatabase(target, entry.getName(), hits);
                }
            }
        } finally {
            zip.close();
        }
        return hits;
    }

    /** Applies edited values, rebuilds the APK and signs it. */
    public static String applyCurrency(Context ctx, File apk, List<CurrencyHit> hits, File out)
            throws IOException {
        File dir = outDir(ctx, out);
        File root = new File(dir, "currency-apply-" + System.currentTimeMillis());
        root.mkdirs();
        Map<String, byte[]> replacements = new LinkedHashMap<>();
        Set<String> changedEntries = new LinkedHashSet<>();
        int changed = 0;

        Map<String, List<CurrencyHit>> byEntry = new LinkedHashMap<>();
        for (CurrencyHit hit : hits) {
            if (hit.newValue == null || hit.newValue == hit.value) continue;
            List<CurrencyHit> list = byEntry.get(hit.entry);
            if (list == null) {
                list = new ArrayList<>();
                byEntry.put(hit.entry, list);
            }
            list.add(hit);
        }
        if (byEntry.isEmpty()) return "No currency value was changed.";

        ZipFile zip = new ZipFile(apk);
        try {
            for (Map.Entry<String, List<CurrencyHit>> group : byEntry.entrySet()) {
                ZipEntry entry = zip.getEntry(group.getKey());
                if (entry == null) continue;
                String lower = entry.getName().toLowerCase(Locale.US);
                if (lower.endsWith(".xml")) {
                    String text = new String(readStream(zip.getInputStream(entry)),
                            StandardCharsets.UTF_8);
                    for (CurrencyHit hit : group.getValue()) {
                        text = replacePrefValue(text, hit.key, hit.newValue);
                    }
                    replacements.put(entry.getName(), text.getBytes(StandardCharsets.UTF_8));
                    changedEntries.add(entry.getName());
                    changed += group.getValue().size();
                } else {
                    File db = new File(root, "db-" + changedEntries.size() + ".db");
                    writeStream(zip.getInputStream(entry), db);
                    if (updateDatabase(db, group.getValue())) {
                        replacements.put(entry.getName(), readFile(db));
                        changedEntries.add(entry.getName());
                        changed += group.getValue().size();
                    }
                }
            }
        } finally {
            zip.close();
        }
        if (replacements.isEmpty()) {
            throw new IOException("No selected database or XML value could be written back");
        }

        File output = new File(dir, "currency-" + System.currentTimeMillis() + ".apk");
        Repackager.Options options = options(ctx);
        options.replacements.putAll(replacements);
        Repackager.Result result = Repackager.run(apk, output, options, null);
        if (!result.success) throw new IOException(result.error);
        StringBuilder sb = new StringBuilder();
        sb.append("GAME CURRENCY INJECTOR\n======================\n\n");
        sb.append("Input:     ").append(apk.getName()).append('\n');
        sb.append("Values:    ").append(changed).append('\n');
        sb.append("Files:     ").append(changedEntries.size()).append('\n');
        sb.append("Output:    ").append(output.getAbsolutePath()).append('\n');
        sb.append("Signing:   ").append(result.signature).append("\n\n");
        for (String name : changedEntries) sb.append("  · ").append(name).append('\n');
        sb.append("\nOnly local database rows and preference XML values were replaced. The\n");
        sb.append("game may re-download its save from a server; such checks are not touched.\n");
        Log.i("ModdingToolkit", "Currency injector: " + changed + " value(s) in "
                + output.getName());
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* DEX transformation core                                            */
    /* ------------------------------------------------------------------ */

    interface ClassRule {
        boolean applies(String type);

        Replacement match(ClassDef cls, Method method);
    }

    static final class Replacement {
        final int kind;
        final long number;
        final String text;
        String label = "";

        private Replacement(int kind, long number, String text) {
            this.kind = kind;
            this.number = number;
            this.text = text;
        }

        static Replacement value(boolean value) {
            return new Replacement(1, value ? 1 : 0, null);
        }

        static Replacement value(long value) {
            return new Replacement(1, value, null);
        }

        static Replacement voidReturn() {
            return new Replacement(2, 0, null);
        }

        static Replacement string(String value) {
            return new Replacement(3, 0, value);
        }
    }

    static final class Transform {
        final Context context;
        final File work;
        File output;
        int classesRead;
        int classesChanged;
        int methodsPatched;
        String signature = "unsigned";
        String targetClass = "";
        String targetMethod = "";
        Map<String, byte[]> lastReplacements = new LinkedHashMap<>();
        final Set<String> labels = new TreeSet<>();

        Transform(Context context, File work) {
            this.context = context;
            this.work = work;
        }

        void scan(File apk, ClassRule rule) throws IOException {
            Map<String, byte[]> replacements = rewrite(apk, rule);
            if (!replacements.isEmpty()) {
                lastReplacements = replacements;
                output = repackage(apk, "mod", replacements);
            }
        }

        /** Rewrites the DEX entries and returns archive-path → new bytes. */
        Map<String, byte[]> rewrite(File apk, ClassRule rule) throws IOException {
            Map<String, byte[]> replacements = new LinkedHashMap<>();
            for (DexEntry dex : dexEntries(apk, work)) {
                DexBackedDexFile file = DexFileFactory.loadDexFile(dex.file, null);
                List<ClassDef> classes = new ArrayList<>();
                boolean changedDex = false;
                for (ClassDef cls : file.getClasses()) {
                    classesRead++;
                    if (!rule.applies(cls.getType())) {
                        classes.add(cls);
                        continue;
                    }
                    List<Method> direct = new ArrayList<>();
                    List<Method> virtual = new ArrayList<>();
                    boolean changed = false;
                    for (Method method : cls.getDirectMethods()) {
                        Replacement r = rule.match(cls, method);
                        if (r == null) {
                            direct.add(method);
                        } else {
                            direct.add(replace(method, r));
                            methodsPatched++;
                            labels.add(r.label);
                            changed = true;
                        }
                    }
                    for (Method method : cls.getVirtualMethods()) {
                        Replacement r = rule.match(cls, method);
                        if (r == null) {
                            virtual.add(method);
                        } else {
                            virtual.add(replace(method, r));
                            methodsPatched++;
                            labels.add(r.label);
                            changed = true;
                        }
                    }
                    if (changed) {
                        classes.add(immutableClass(cls, direct, virtual));
                        classesChanged++;
                        changedDex = true;
                    } else {
                        classes.add(cls);
                    }
                }
                if (changedDex) {
                    replacements.put(dex.name, writeDex(classes, file.getOpcodes(), work));
                }
            }
            return replacements;
        }

        void template(File apk, String requestedClass, String template) throws IOException {
            String requested = normalizeType(requestedClass);
            Map<String, byte[]> replacements = new LinkedHashMap<>();
            for (DexEntry dex : dexEntries(apk, work)) {
                DexBackedDexFile file = DexFileFactory.loadDexFile(dex.file, null);
                List<ClassDef> classes = new ArrayList<>();
                boolean changedDex = false;
                for (ClassDef cls : file.getClasses()) {
                    classesRead++;
                    if (requested.length() > 0 && !requested.equals(cls.getType())) {
                        classes.add(cls);
                        continue;
                    }
                    if (requested.length() == 0 && !templateCandidate(cls)) {
                        classes.add(cls);
                        continue;
                    }
                    List<Method> direct = new ArrayList<>();
                    List<Method> virtual = new ArrayList<>();
                    for (Method m : cls.getDirectMethods()) direct.add(m);
                    for (Method m : cls.getVirtualMethods()) virtual.add(m);
                    TemplateMethod added = buildTemplate(cls.getType(), template);
                    removeMethod(direct, added.method);
                    removeMethod(virtual, added.method);
                    if (added.isStatic) direct.add(added.method);
                    else virtual.add(added.method);
                    classes.add(immutableClass(cls, direct, virtual));
                    targetClass = cls.getType();
                    targetMethod = added.method.getName() + "(" + paramTypes(added.method) + ")";
                    classesChanged++;
                    changedDex = true;
                    break;
                }
                if (changedDex) {
                    replacements.put(dex.name, writeDex(classes, file.getOpcodes(), work));
                    break;
                }
            }
            if (replacements.isEmpty()) {
                throw new IOException("Target class not found: "
                        + (requested.length() == 0 ? "auto-detect" : requested));
            }
            lastReplacements = replacements;
            output = repackage(apk, "template", replacements);
        }

        File repackage(File apk, String prefix) throws IOException {
            return repackage(apk, prefix, lastReplacements);
        }

        File repackage(File apk, String prefix, Map<String, byte[]> replacements)
                throws IOException {
            File target = new File(work, prefix + "-" + System.currentTimeMillis() + ".apk");
            Repackager.Options o = options(context);
            o.replacements.putAll(replacements);
            Repackager.Result result = Repackager.run(apk, target, o, null);
            if (!result.success) throw new IOException(result.error);
            signature = result.signature;
            return target;
        }
    }

    private static Repackager.Options options(Context ctx) throws IOException {
        Repackager.Options o = new Repackager.Options();
        o.v1 = true;
        o.v2 = true;
        o.v3 = true;
        o.minSdk = 26;
        o.keystore = KeystoreUtil.defaultKeystore(ctx);
        o.storePass = KeystoreUtil.PASSWORD;
        o.keyPass = KeystoreUtil.PASSWORD;
        o.alias = KeystoreUtil.ALIAS;
        if (o.keystore == null || !o.keystore.isFile()) {
            throw new IOException("Bundled signing key unavailable");
        }
        return o;
    }

    static final class DexEntry {
        final String name;
        final File file;

        DexEntry(String name, File file) {
            this.name = name;
            this.file = file;
        }
    }

    static List<DexEntry> dexEntries(File apk, File work) throws IOException {
        File dir = new File(work, "dex-" + System.currentTimeMillis());
        dir.mkdirs();
        List<DexEntry> out = new ArrayList<>();
        ZipFile zip = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry entry = en.nextElement();
                if (!entry.getName().matches("classes[0-9]*\\.dex")) continue;
                if (entry.getSize() > 128L * 1024 * 1024) continue;
                File target = new File(dir, entry.getName());
                writeStream(zip.getInputStream(entry), target);
                out.add(new DexEntry(entry.getName(), target));
            }
        } finally {
            zip.close();
        }
        if (out.isEmpty()) throw new IOException("No DEX file found in the APK");
        return out;
    }

    static ImmutableClassDef immutableClass(ClassDef cls, List<Method> direct,
                                           List<Method> virtual) {
        return new ImmutableClassDef(cls.getType(), cls.getAccessFlags(), cls.getSuperclass(),
                cls.getInterfaces(), cls.getSourceFile(), cls.getAnnotations(),
                cls.getStaticFields(), cls.getInstanceFields(), direct, virtual);
    }

    static ImmutableMethod replace(Method method, Replacement replacement) {
        int registers = method.getImplementation() == null
                ? 1 : method.getImplementation().getRegisterCount();
        MethodImplementation impl = implementation(registers, replacement);
        return new ImmutableMethod(method.getDefiningClass(), method.getName(),
                method.getParameters(), method.getReturnType(), method.getAccessFlags(),
                method.getAnnotations(), method.getHiddenApiRestrictions(), impl);
    }

    static MethodImplementation implementation(int registers, Replacement replacement) {
        int count = replacement.kind == 2 ? Math.max(0, registers) : Math.max(1, registers);
        MethodImplementationBuilder builder = new MethodImplementationBuilder(count);
        if (replacement.kind == 2) {
            builder.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
            return builder.getMethodImplementation();
        }
        if (replacement.kind == 3) {
            builder.addInstruction(new BuilderInstruction21c(Opcode.CONST_STRING, 0,
                    new ImmutableStringReference(replacement.text)));
            builder.addInstruction(new BuilderInstruction11x(Opcode.RETURN_OBJECT, 0));
            return builder.getMethodImplementation();
        }
        long value = replacement.number;
        if (value >= -8 && value <= 7) {
            builder.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 0, (int) value));
        } else if (value >= Short.MIN_VALUE && value <= Short.MAX_VALUE) {
            builder.addInstruction(new BuilderInstruction21s(Opcode.CONST_16, 0, (int) value));
        } else {
            builder.addInstruction(new BuilderInstruction31i(Opcode.CONST, 0, (int) value));
        }
        builder.addInstruction(new BuilderInstruction11x(Opcode.RETURN, 0));
        return builder.getMethodImplementation();
    }

    static byte[] writeDex(List<ClassDef> classes, final Opcodes opcodes, File work)
            throws IOException {
        File temp = new File(work, "write-" + System.nanoTime() + ".dex");
        final Set<ClassDef> set = new LinkedHashSet<>(classes);
        DexPool.writeTo(temp.getAbsolutePath(), new DexFile() {
            @Override
            public Set<? extends ClassDef> getClasses() {
                return set;
            }

            @Override
            public Opcodes getOpcodes() {
                return opcodes;
            }
        });
        byte[] data = readFile(temp);
        temp.delete();
        return data;
    }

    /* ------------------------------------------------------------------ */
    /* Template helpers                                                   */
    /* ------------------------------------------------------------------ */

    /** Early return for void callbacks and boolean API checks. */
    static Replacement earlyReturn(Method method) {
        if ("V".equals(method.getReturnType())) return Replacement.voidReturn();
        if ("Z".equals(method.getReturnType())) return Replacement.value(true);
        return null;
    }

    static final class TemplateMethod {
        final ImmutableMethod method;
        final boolean isStatic;

        TemplateMethod(ImmutableMethod method, boolean isStatic) {
            this.method = method;
            this.isStatic = isStatic;
        }
    }

    static TemplateMethod buildTemplate(String classType, String template) {
        int flags = AccessFlags.PUBLIC.getValue();
        if ("damage".equals(template)) {
            List<ImmutableMethodParameter> params = Collections.singletonList(
                    new ImmutableMethodParameter("I", Collections.emptySet(), "amount"));
            MethodImplementation impl = implementation(2, Replacement.voidReturn());
            return new TemplateMethod(new ImmutableMethod(classType, "takeDamage", params,
                    "V", flags, Collections.emptySet(), Collections.emptySet(), impl), false);
        }
        flags |= AccessFlags.STATIC.getValue();
        String name;
        String type;
        Replacement replacement;
        if ("ammo".equals(template)) {
            name = "getAmmo";
            type = "I";
            replacement = Replacement.value(9999);
        } else if ("coins".equals(template)) {
            name = "getCoins";
            type = "I";
            replacement = Replacement.value(999999);
        } else if ("health".equals(template)) {
            name = "getHealth";
            type = "I";
            replacement = Replacement.value(9999);
        } else {
            name = "isGodMode";
            type = "Z";
            replacement = Replacement.value(true);
        }
        MethodImplementation impl = implementation(1, replacement);
        return new TemplateMethod(new ImmutableMethod(classType, name,
                Collections.<ImmutableMethodParameter>emptyList(), type, flags,
                Collections.emptySet(), Collections.emptySet(), impl), true);
    }

    static void removeMethod(List<Method> methods, Method target) {
        for (int i = methods.size() - 1; i >= 0; i--) {
            Method m = methods.get(i);
            if (m.getName().equals(target.getName())
                    && paramTypes(m).equals(paramTypes(target))
                    && m.getReturnType().equals(target.getReturnType())) {
                methods.remove(i);
            }
        }
    }

    static boolean templateCandidate(ClassDef cls) {
        String type = cls.getType();
        if (type.startsWith("Landroid/") || type.startsWith("Ljava/")
                || type.startsWith("Lkotlin/") || type.startsWith("Lkotlinx/")) return false;
        for (Method m : cls.getMethods()) {
            String name = m.getName();
            if ("getHealth".equals(name) || "getAmmo".equals(name) || "getCoins".equals(name)
                    || "isPremium".equals(name) || "takeDamage".equals(name)) return true;
        }
        return type.endsWith("Player;") || type.endsWith("Game;") || type.endsWith("Character;");
    }

    static String normalizeType(String value) {
        if (value == null) return "";
        String text = value.trim();
        if (text.isEmpty()) return "";
        if (text.startsWith("L") && text.endsWith(";")) return text;
        return "L" + text.replace('.', '/') + ";";
    }

    static String paramTypes(Method method) {
        StringBuilder sb = new StringBuilder();
        for (MethodParameter p : method.getParameters()) sb.append(p.getType());
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* Currency helpers                                                   */
    /* ------------------------------------------------------------------ */

    static boolean isCurrencyEntry(String name) {
        String lower = name.toLowerCase(Locale.US);
        if (!(lower.startsWith("assets/") || lower.startsWith("res/raw/")
                || lower.startsWith("res/xml/"))) return false;
        return lower.endsWith(".db") || lower.endsWith(".sqlite") || lower.endsWith(".sqlite3")
                || lower.endsWith(".xml");
    }

    static void scanDatabase(File db, String entry, List<CurrencyHit> hits) {
        SQLiteDatabase database = null;
        try {
            database = SQLiteDatabase.openDatabase(db.getAbsolutePath(), null,
                    SQLiteDatabase.OPEN_READONLY);
            Cursor tables = database.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'",
                    null);
            try {
                while (tables.moveToNext()) {
                    String table = tables.getString(0);
                    Cursor cols = database.rawQuery("PRAGMA table_info(\"" + escape(table) + "\")", null);
                    try {
                        int nameIndex = cols.getColumnIndex("name");
                        while (cols.moveToNext()) {
                            String column = cols.getString(nameIndex);
                            if (!KEYWORD.matcher(column).find()) continue;
                            Cursor rows = database.rawQuery("SELECT rowid, \"" + escape(column)
                                    + "\" FROM \"" + escape(table) + "\" LIMIT 100", null);
                            try {
                                while (rows.moveToNext()) {
                                    long value = rows.getLong(1);
                                    if (rows.isNull(1)) continue;
                                    hits.add(new CurrencyHit("db", entry, table, column,
                                            rows.getLong(0), "", value));
                                }
                            } finally {
                                rows.close();
                            }
                        }
                    } finally {
                        cols.close();
                    }
                }
            } finally {
                tables.close();
            }
        } catch (Throwable ignored) {
            // A database can be encrypted, compressed or use a proprietary
            // page format. It is simply not editable; the XML scan continues.
        } finally {
            if (database != null) database.close();
        }
    }

    static void scanPrefs(File file, String entry, List<CurrencyHit> hits) throws IOException {
        byte[] bytes = readFile(file);
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 3 && (bytes[1] & 0xFF) == 0) return;
        String text = new String(bytes, StandardCharsets.UTF_8);
        Matcher m = PREF_INT.matcher(text);
        while (m.find()) {
            String key = m.group(2);
            if (!KEYWORD.matcher(key).find()) continue;
            try {
                long value = Long.parseLong(m.group(3));
                hits.add(new CurrencyHit("xml", entry, "", "", 0, key, value));
            } catch (NumberFormatException ignored) {
                // Ignore values that do not fit in a long.
            }
        }
    }

    static boolean updateDatabase(File db, List<CurrencyHit> hits) {
        SQLiteDatabase database = null;
        try {
            database = SQLiteDatabase.openDatabase(db.getAbsolutePath(), null,
                    SQLiteDatabase.OPEN_READWRITE);
            database.beginTransaction();
            try {
                for (CurrencyHit hit : hits) {
                    database.execSQL("UPDATE \"" + escape(hit.table) + "\" SET \""
                                    + escape(hit.column) + "\"=? WHERE rowid=?",
                            new Object[]{hit.newValue, hit.rowId});
                }
                database.setTransactionSuccessful();
                return true;
            } finally {
                database.endTransaction();
                try {
                    database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).close();
                } catch (Throwable ignored) {
                    // Not every database uses WAL; a rollback journal is
                    // already committed by setTransactionSuccessful().
                }
            }
        } catch (Throwable t) {
            return false;
        } finally {
            if (database != null) database.close();
        }
    }

    static String replacePrefValue(String text, String key, Long value) {
        if (key == null || key.isEmpty() || value == null) return text;
        Pattern p = Pattern.compile("(<(?:int|long)\\s+name=\"" + Pattern.quote(key)
                + "\"\\s+value=\")(-?\\d+)(\"\\s*/>)");
        Matcher m = p.matcher(text);
        if (!m.find()) return text;
        return m.replaceFirst("$1" + value + "$3");
    }

    static String escape(String value) {
        return value.replace("\"", "\"\"");
    }

    /* ------------------------------------------------------------------ */
    /* Small shared utilities                                             */
    /* ------------------------------------------------------------------ */

    public static File outDir(Context ctx, File requested) {
        if (requested != null) {
            requested.mkdirs();
            return requested;
        }
        File base = null;
        if (ctx != null) {
            base = ctx.getExternalFilesDir(null);
            if (base == null) base = ctx.getCacheDir();
        }
        File out = base == null ? new File(System.getProperty("java.io.tmpdir", "."), "juzoor-mod")
                : new File(base, "modding");
        out.mkdirs();
        return out;
    }

    static boolean startsWithAny(String value, String[] prefixes) {
        for (String prefix : prefixes) if (value.startsWith(prefix)) return true;
        return false;
    }

    static boolean contains(String[] values, String value) {
        for (String candidate : values) if (candidate.equals(value)) return true;
        return false;
    }

    static String join(Set<String> values) {
        StringBuilder sb = new StringBuilder();
        for (String value : values) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(value);
        }
        return sb.toString();
    }

    static String sdkName(String type) {
        if (type.startsWith("Lcom/google/android/gms/ads/")) return "AdMob";
        if (type.startsWith("Lcom/facebook/ads/")) return "Facebook Ads";
        if (type.startsWith("Lcom/unity3d/ads/") || type.startsWith("Lcom/unity3d/services/ads/"))
            return "Unity Ads";
        if (type.startsWith("Lcom/applovin/")) return "AppLovin";
        if (type.startsWith("Lcom/amazon/device/ads/")) return "Amazon Ads";
        if (type.startsWith("Lcom/mopub/")) return "MoPub";
        if (type.startsWith("Lcom/google/firebase/analytics/")
                || type.startsWith("Lcom/google/android/gms/analytics/")) return "Firebase Analytics";
        if (type.startsWith("Lcom/flurry/")) return "Flurry";
        if (type.startsWith("Lcom/amplitude/")) return "Amplitude";
        if (type.startsWith("Lcom/mixpanel/")) return "Mixpanel";
        if (type.startsWith("Lcom/adjust/sdk/")) return "Adjust";
        if (type.startsWith("Lcom/android/billingclient/")) return "Google Play Billing";
        if (type.startsWith("Lcom/unity/purchasing/")
                || type.startsWith("Lcom/unity3d/iap/")) return "Unity IAP";
        if (type.startsWith("Lcom/amazon/device/iap/")) return "Amazon IAP";
        return type;
    }

    static String templateLabel(String id) {
        if ("ammo".equals(id)) return "Unlimited Ammo";
        if ("coins".equals(id)) return "Unlimited Coins";
        if ("health".equals(id)) return "Unlimited Health";
        if ("damage".equals(id)) return "No Damage";
        return "God Mode";
    }

    static String randomDeviceValue(String method) {
        String name = method.toLowerCase(Locale.US);
        if (name.contains("mac")) {
            return String.format(Locale.US, "02:00:%02X:%02X:%02X:%02X",
                    RANDOM.nextInt(256), RANDOM.nextInt(256), RANDOM.nextInt(256),
                    RANDOM.nextInt(256));
        }
        if (name.contains("imei") || name.contains("meid") || name.contains("subscriber")) {
            StringBuilder sb = new StringBuilder(15);
            for (int i = 0; i < 15; i++) sb.append((char) ('0' + RANDOM.nextInt(10)));
            return sb.toString();
        }
        if (name.contains("serial")) {
            String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
            StringBuilder sb = new StringBuilder(12);
            for (int i = 0; i < 12; i++) sb.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder(16);
        for (int i = 0; i < 16; i++) sb.append(String.format(Locale.US, "%x", RANDOM.nextInt(16)));
        return sb.toString();
    }

    static byte[] readFile(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.max(1024, file.length()));
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    static byte[] readStream(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    static void writeStream(InputStream in, File file) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        FileOutputStream out = new FileOutputStream(file);
        try {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        } finally {
            out.close();
            in.close();
        }
    }
}
