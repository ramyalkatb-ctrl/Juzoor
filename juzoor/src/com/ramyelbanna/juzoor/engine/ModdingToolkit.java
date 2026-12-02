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
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction51l;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ThreeRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.ramyelbanna.juzoor.core.KeystoreUtil;
import com.ramyelbanna.juzoor.core.Prefs;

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

    public static final String[] IDS = {"unlock", "iap", "bool", "ads", "spoof", "template",
            "signature", "lvl", "anticheat", "emulator", "version", "debug", "secure", "cloner"};
    public static final String[] TEMPLATES = {"god", "ammo", "coins", "health", "damage"};

    private static final String[] BILLING_PREFIXES = {
            "Lcom/android/billingclient/", "Lcom/unity/purchasing/",
            "Lcom/unity3d/iap/", "Lcom/amazon/device/iap/",
            "Lcom/samsung/android/iap/", "Lcom/sec/android/iap/",
            "Lorg/onepf/oms/"
    };
    private static final String[] PREMIUM_METHODS = {
            "isPremium", "isPro", "isVip", "hasPremium", "isSubscribed", "isPurchased",
            "isAdFree", "isPaid", "getPremium", "isUnlocked", "isFullVersion",
            "isProVersion", "isPremiumUser"
    };
    /** 5.8.0 - purchase/entitlement getters used by games and stores. */
    private static final String[] PURCHASE_BOOLEAN_METHODS = {
            "hasPurchased", "isPurchased", "isItemPurchased", "isProductPurchased",
            "ownsItem", "ownsProduct", "isOwned", "hasBought", "isBought",
            "hasPurchase", "hasUnlocked", "isFeatureUnlocked", "hasEntitlement",
            "hasSubscription", "isSubscriptionActive", "isBillingSupported",
            "isStoreAvailable", "isIabAvailable", "isIapAvailable", "hasReceipt",
            "isProductOwned", "isItemOwned", "isPurchaseValid"
    };
    private static final String[] PURCHASE_STATE_METHODS = {
            "getPurchaseState", "getPurchaseStatus", "getProductState", "getItemState"
    };
    private static final String[] RESPONSE_CODE_METHODS = {
            "getResponseCode", "getBillingResponseCode", "getBillingResultCode",
            "getResultCode"
    };
    private static final String[] PRICE_METHODS = {
            "getPriceAmountMicros", "getOriginalPriceAmountMicros", "getPriceAmount",
            "getOriginalPrice", "getPriceMicros"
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

    private static final String[] SIGNATURE_METHODS = {
            "checkSignature", "checkSignatures", "verifySignature", "verifySignatures",
            "isSignatureValid", "validateSignature", "isSignedCorrectly", "checkApkSignature"
    };
    private static final String[] LVL_METHODS = {
            "allow", "checkLicense", "isLicensed", "isLicenseValid", "verifyLicense",
            "checkLicensePermission", "isLicensingValid", "validateLicense"
    };
    private static final String[] NEGATIVE_CHECK_METHODS = {
            "isRooted", "isDeviceRooted", "isEmulator", "isEmulatorDevice", "isDebuggerConnected",
            "isTampered", "isHooked", "isXposedInstalled", "isDebug", "isDebuggable"
    };
    private static final String[] POSITIVE_CHECK_METHODS = {
            "isSafetyNetPassed", "isIntegrityValid", "isVerified", "attest", "isSecure",
            "passesSafetyNet", "isGenuine", "isOriginal"
    };
    private static final String[] EMULATOR_METHODS = {
            "isEmulator", "isEmulatorDevice", "detectEmulator", "isRunningOnEmulator",
            "isRunningOnEmulatorDevice", "isEmu"
    };
    private static final String[] VERSION_METHODS = {
            "getVersionCode", "getLongVersionCode", "getAppVersionCode"
    };
    private static final String[] UPDATE_BOOLEAN_METHODS = {
            "isUpdateRequired", "isUpdateAvailable", "isForceUpdate", "needsUpdate",
            "isUpdateNeeded", "mustUpdate"
    };
    private static final String[] DEBUG_METHODS = {
            "isDebug", "isDebugBuild", "isDebuggable", "isDebugMode", "isDebugEnabled",
            "isDeveloperMode"
    };
    private static final Pattern KEYWORD = Pattern.compile(
            "(?i)(coin|gem|gold|cash|diamond|credit|token|money|balance|buck)");
    private static final Pattern PREF_INT = Pattern.compile(
            "<(int|long)\\s+name=\"([^\"]+)\"\\s+value=\"(-?\\d+)\"\\s*/>");
    /** 5.8.0 - coin/gem/gold getter names such as getCoins or getPlayerGold. */
    private static final Pattern CURRENCY_GETTER = Pattern.compile(
            "^(get|read|load|fetch|current|available)?(player|user|account)?"
                    + "(coins?|gems?|gold|cash|money|diamonds?|credits?|points|tokens?|bucks?|crystals?|rubies|balance|wallet)"
                    + "(count|amount|total|balance)?$", Pattern.CASE_INSENSITIVE);
    private static final long DEFAULT_UNLOCK_AMOUNT = 999999999L;
    private static final long MAX_UNLOCK_AMOUNT = Integer.MAX_VALUE;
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
            PatchSafety.Backup backup = null;
            if (ctx != null && Prefs.patchAutoBackup()) {
                backup = PatchSafety.createBackup(apk, PatchSafety.backupDir(ctx), id);
                Log.i("ModdingToolkit", "Safety backup: " + backup.file.getAbsolutePath());
            }
            String report;
            if ("unlock".equals(id)) report = unlock(ctx, apk, arg, dir);
            else if ("iap".equals(id)) report = iapBypass(ctx, apk, dir);
            else if ("bool".equals(id)) report = booleanPatcher(ctx, apk, dir);
            else if ("ads".equals(id)) report = adNuke(ctx, apk, dir);
            else if ("spoof".equals(id)) report = deviceSpoofer(ctx, apk, dir);
            else if ("template".equals(id)) report = templates(ctx, apk, arg, template, dir);
            else if ("signature".equals(id)) report = ruleEngine(ctx, apk, dir, "SIGNATURE KILLER", signatureRule());
            else if ("lvl".equals(id)) report = ruleEngine(ctx, apk, dir, "LICENSE (LVL) BYPASS", lvlRule());
            else if ("anticheat".equals(id)) report = ruleEngine(ctx, apk, dir, "OFFLINE ANTI-CHEAT / SAFETYNET NOP", anticheatRule());
            else if ("emulator".equals(id)) report = ruleEngine(ctx, apk, dir, "EMULATOR BYPASS", emulatorRule());
            else if ("version".equals(id)) report = ruleEngine(ctx, apk, dir, "FORCE UPDATE BYPASS", versionRule());
            else if ("debug".equals(id)) report = debugPatcher(ctx, apk, dir);
            else if ("secure".equals(id)) report = ruleEngine(ctx, apk, dir, "SCREENSHOT (FLAG_SECURE) BYPASS", secureRule());
            else if ("clone".equals(id) || "cloner".equals(id)) report = PremiumToolkit.cloner(apk, dir);
            else throw new IOException("Unknown modding engine: " + id);
            String dryRun = ("clone".equals(id) || "cloner".equals(id))
                    ? "not needed (manifest-only patch)" : "passed before signing";
            return (backup == null ? "" : "Safety backup: " + backup.file.getAbsolutePath() + "\n"
                    + "Dry run:   " + dryRun + "\n\n") + report;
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
        t.scan(apk, iapRule());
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
            sb.append("No billing state, response code or local entitlement getter was found.\n");
        } else {
            sb.append("Billing response codes now report OK (0), purchase state reports\n");
            sb.append("PURCHASED (1), acknowledged/ready checks return true, and the\n");
            sb.append("app's own premium/purchase booleans are forced to true.\n");
        }
        sb.append("\nPurchase-success callbacks are left untouched on purpose: they are where\n");
        sb.append("the app grants the item. Offline only: server-side receipts and remote\n");
        sb.append("entitlement checks are not modified and cannot be bypassed by this tool.\n");
        Log.i("ModdingToolkit", "IAP bypass: " + t.methodsPatched + " method(s)"
                + (output == null ? "" : ", " + output.getName()));
        return sb.toString();
    }

    /* ------------------------------------------------------------------ */
    /* 1b. Free purchases & unlimited money (Lucky-Patcher style)         */
    /* ------------------------------------------------------------------ */

    /**
     * 5.8.0 - one pass that makes local purchases succeed and local currency
     * unlimited. It combines billing state emulation, entitlement booleans,
     * zero prices and coin/gem/gold getters so a game sees a completed purchase
     * and a full wallet without a server round-trip.
     */
    static String unlock(Context ctx, File apk, String arg, File out) throws Exception {
        long amount = clampAmount(arg);
        boolean currencyGetters = currencyGetters(ctx);
        Transform t = new Transform(ctx, out);
        t.scan(apk, unlockRule(amount, currencyGetters));
        File output = t.methodsPatched == 0 ? null : t.output;
        StringBuilder sb = new StringBuilder();
        sb.append("FREE PURCHASES & UNLIMITED MONEY\n================================\n\n");
        sb.append("Input:           ").append(apk.getName()).append('\n');
        sb.append("Classes read:    ").append(t.classesRead).append('\n');
        sb.append("Methods patched: ").append(t.methodsPatched).append('\n');
        sb.append("Classes changed: ").append(t.classesChanged).append('\n');
        sb.append("Currency getters:").append(' ')
                .append(currencyGetters ? "max " + amount : "disabled in Settings").append('\n');
        sb.append("Output:          ").append(output == null
                ? "none (input unchanged)" : output.getAbsolutePath()).append('\n');
        sb.append("Signing:         ").append(t.signature).append("\n\n");
        if (t.methodsPatched == 0) {
            sb.append("No billing state, entitlement boolean, price or currency getter\n");
            sb.append("was found. The APK was not changed.\n");
        } else {
            sb.append("Patched methods:\n");
            int shown = 0;
            for (String label : t.labels) {
                if (shown++ >= 80) {
                    sb.append("  … ").append(t.labels.size() - 80).append(" more\n");
                    break;
                }
                sb.append("  · ").append(label).append('\n');
            }
            sb.append("\nBilling responses report OK/PURCHASED, entitlement and signature/LVL\n");
            sb.append("checks return true, numeric prices return 0 and local coin/gem/gold\n");
            sb.append("getters return the configured maximum. Purchase callbacks are not\n");
            sb.append("disabled, so the app's own grant code still runs.\n");
        }
        sb.append("\nOffline only: server-side receipts, remote balances and anti-cheat checks\n");
        sb.append("cannot be bypassed. If the game stores currency only on its server this\n");
        sb.append("patch will not change it.\n");
        Log.i("ModdingToolkit", "Free purchases: " + t.methodsPatched + " method(s), amount "
                + amount + (output == null ? "" : ", " + output.getName()));
        return sb.toString();
    }

    static boolean currencyGetters(Context ctx) {
        if (ctx == null) return true;
        try {
            return Prefs.patchCurrencyGetters();
        } catch (Throwable t) {
            return true;
        }
    }

    static long clampAmount(String value) {
        long amount = DEFAULT_UNLOCK_AMOUNT;
        if (value != null && !value.trim().isEmpty()) {
            try {
                amount = Long.parseLong(value.trim());
            } catch (NumberFormatException ignored) {
                amount = DEFAULT_UNLOCK_AMOUNT;
            }
        }
        if (amount < 1) return 1;
        return Math.min(amount, MAX_UNLOCK_AMOUNT);
    }

    /* ------------------------------------------------------------------ */
    /* 2. Premium / Pro boolean auto-patcher                              */
    /* ------------------------------------------------------------------ */

    static String booleanPatcher(Context ctx, File apk, File out) throws Exception {
        Transform t = new Transform(ctx, out);
        t.scan(apk, booleanRule());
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
        t.scan(apk, adRule());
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
        t.scan(apk, spoofRule());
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
    /* 5. Free one-click patch rules                                      */
    /* ------------------------------------------------------------------ */

    /**
     * 5.8.0 - billing state/response emulation.
     *
     * <p>The old rule only flipped a few boolean checks and could neutralize
     * {@code onPurchasesUpdated}-style callbacks inside billing classes. Those
     * callbacks are where the game grants the item, so returning early could
     * break delivery. The new rule never touches app callbacks: it makes the
     * billing library report OK/PURCHASED and a zero price, so the app's own
     * success path runs.</p>
     */
    static ClassRule storeRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return startsWithAny(type, BILLING_PREFIXES);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (method.getImplementation() == null) return null;
                String name = method.getName();
                String ret = method.getReturnType();
                Replacement r = null;
                if ("I".equals(ret)) {
                    if (contains(RESPONSE_CODE_METHODS, name)) r = Replacement.value(0);
                    else if (contains(PURCHASE_STATE_METHODS, name)) r = Replacement.value(1);
                    else if (contains(PRICE_METHODS, name)) r = Replacement.value(0);
                } else if ("J".equals(ret) && contains(PRICE_METHODS, name)) {
                    r = Replacement.wide(0);
                } else if ("Z".equals(ret) && ("isAcknowledged".equals(name)
                        || "isReady".equals(name) || "isFeatureSupported".equals(name))) {
                    r = Replacement.value(true);
                }
                if (r != null) r.label = sdkName(cls.getType()) + " · " + name;
                return r;
            }
        };
    }

    /** App-side entitlement booleans and purchase-state integers. */
    static ClassRule entitlementRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (method.getImplementation() == null) return null;
                String name = method.getName();
                String ret = method.getReturnType();
                Replacement r = null;
                if ("Z".equals(ret) && (contains(PREMIUM_METHODS, name)
                        || contains(PURCHASE_BOOLEAN_METHODS, name))) {
                    r = Replacement.value(true);
                } else if ("I".equals(ret)) {
                    if (contains(PURCHASE_STATE_METHODS, name)) r = Replacement.value(1);
                    else if ("getBillingResponseCode".equals(name)) r = Replacement.value(0);
                }
                if (r != null) r.label = cls.getType() + "->" + name;
                return r;
            }
        };
    }

    /** Numeric price getters in app code are reported as zero/free. */
    static ClassRule priceRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (method.getImplementation() == null) return null;
                if (!method.getParameters().isEmpty()) return null;
                if (!contains(PRICE_METHODS, method.getName())) return null;
                Replacement r = null;
                if ("I".equals(method.getReturnType())) r = Replacement.value(0);
                else if ("J".equals(method.getReturnType())) r = Replacement.wide(0);
                if (r != null) r.label = cls.getType() + "->" + method.getName() + " = 0";
                return r;
            }
        };
    }

    /** Coin/gem/gold getters return the configured maximum. */
    static ClassRule currencyRule(final long amount) {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (method.getImplementation() == null) return null;
                if (!method.getParameters().isEmpty()) return null;
                if (!CURRENCY_GETTER.matcher(method.getName()).matches()) return null;
                Replacement r = null;
                if ("I".equals(method.getReturnType())) r = Replacement.value(amount);
                else if ("J".equals(method.getReturnType())) r = Replacement.wide(amount);
                if (r != null) {
                    r.label = cls.getType() + "->" + method.getName() + " = " + amount;
                }
                return r;
            }
        };
    }

    /** Applies several rules in one DEX pass. */
    static ClassRule combined(final ClassRule... rules) {
        final ClassRule[] all = rules.clone();
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                for (ClassRule rule : all) {
                    if (rule.applies(type)) return true;
                }
                return false;
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                for (ClassRule rule : all) {
                    if (!rule.applies(cls.getType())) continue;
                    Replacement r = rule.match(cls, method);
                    if (r != null) return r;
                }
                return null;
            }
        };
    }

    /** Google/Unity/Amazon purchase state + app-side entitlements. */
    static ClassRule iapRule() {
        return combined(storeRule(), entitlementRule());
    }

    /** Lucky-Patcher-style one click: purchases, entitlements, prices, money. */
    static ClassRule unlockRule(long amount, boolean currencyGetters) {
        if (!currencyGetters) {
            return combined(storeRule(), entitlementRule(), priceRule(),
                    signatureRule(), lvlRule());
        }
        return combined(storeRule(), entitlementRule(), priceRule(),
                signatureRule(), lvlRule(), currencyRule(amount));
    }

    /** isPremium / isPro / isVip style boolean getters. */
    static ClassRule booleanRule() {
        return new ClassRule() {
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
                if (!contains(PREMIUM_METHODS, method.getName())
                        && !contains(PURCHASE_BOOLEAN_METHODS, method.getName())) return null;
                Replacement r = Replacement.value(true);
                r.label = cls.getType() + "->" + method.getName();
                return r;
            }
        };
    }

    /** AdMob / Facebook / Unity Ads / analytics load and track methods. */
    static ClassRule adRule() {
        return new ClassRule() {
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
        };
    }

    /** App-level device identifiers. */
    static ClassRule spoofRule() {
        final Map<String, String> generated = new LinkedHashMap<>();
        return new ClassRule() {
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
        };
    }

    /** Signature verification helpers. */
    static ClassRule signatureRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"Z".equals(method.getReturnType()) || method.getImplementation() == null) {
                    return null;
                }
                if (!contains(SIGNATURE_METHODS, method.getName())) return null;
                Replacement r = Replacement.value(true);
                r.label = cls.getType() + "->" + method.getName();
                return r;
            }
        };
    }

    /** Licensing Verification Library (LVL) allow()/checkLicense(). */
    static ClassRule lvlRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"Z".equals(method.getReturnType()) || method.getImplementation() == null) {
                    return null;
                }
                if (!contains(LVL_METHODS, method.getName())) return null;
                Replacement r = Replacement.value(true);
                r.label = cls.getType() + "->" + method.getName();
                return r;
            }
        };
    }

    /** Local SafetyNet / integrity / root / debugger checks. */
    static ClassRule anticheatRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                if (!appClass(type)) return false;
                String lower = type.toLowerCase(Locale.US);
                return lower.contains("safetynet") || lower.contains("integrity")
                        || lower.contains("attestation") || lower.contains("anticheat")
                        || lower.contains("rootbeer") || lower.contains("securitycheck");
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"Z".equals(method.getReturnType()) || method.getImplementation() == null) {
                    return null;
                }
                boolean negative = contains(NEGATIVE_CHECK_METHODS, method.getName());
                boolean positive = contains(POSITIVE_CHECK_METHODS, method.getName());
                if (!negative && !positive) return null;
                Replacement r = Replacement.value(!negative);
                r.label = cls.getType() + "->" + method.getName() + " = " + (negative ? "false" : "true");
                return r;
            }
        };
    }

    /** isEmulator() and similar local emulator detectors. */
    static ClassRule emulatorRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"Z".equals(method.getReturnType()) || method.getImplementation() == null) {
                    return null;
                }
                if (!contains(EMULATOR_METHODS, method.getName())) return null;
                Replacement r = Replacement.value(false);
                r.label = cls.getType() + "->" + method.getName() + " = false";
                return r;
            }
        };
    }

    /** Force-update version checks. */
    static ClassRule versionRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (method.getImplementation() == null) return null;
                String ret = method.getReturnType();
                if ("I".equals(ret) && contains(VERSION_METHODS, method.getName())) {
                    Replacement r = Replacement.value(999999999L);
                    r.label = cls.getType() + "->" + method.getName() + " = 999999999";
                    return r;
                }
                if ("Z".equals(ret) && contains(UPDATE_BOOLEAN_METHODS, method.getName())) {
                    Replacement r = Replacement.value(false);
                    r.label = cls.getType() + "->" + method.getName() + " = false";
                    return r;
                }
                return null;
            }
        };
    }

    /** Debug flags and hidden debug menus. */
    static ClassRule debugRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"Z".equals(method.getReturnType()) || method.getImplementation() == null) {
                    return null;
                }
                if (!contains(DEBUG_METHODS, method.getName())) return null;
                Replacement r = Replacement.value(true);
                r.label = cls.getType() + "->" + method.getName() + " = true";
                return r;
            }
        };
    }

    /** App-level FLAG_SECURE wrappers such as window.addFlags(). */
    static ClassRule secureRule() {
        return new ClassRule() {
            @Override
            public boolean applies(String type) {
                return appClass(type);
            }

            @Override
            public Replacement match(ClassDef cls, Method method) {
                if (!"V".equals(method.getReturnType()) || method.getImplementation() == null) {
                    return null;
                }
                if (!("setFlags".equals(method.getName())
                        || "addFlags".equals(method.getName()))) return null;
                if (method.getParameters().size() != 1
                        || !"I".equals(method.getParameters().get(0).getType())) return null;
                Replacement r = Replacement.voidReturn();
                r.label = cls.getType() + "->" + method.getName() + "(I)V";
                return r;
            }
        };
    }

    /** Runs a rule and writes a common report. */
    static String ruleEngine(Context ctx, File apk, File out, String title, ClassRule rule)
            throws Exception {
        Transform t = new Transform(ctx, out);
        t.scan(apk, rule);
        File output = t.methodsPatched == 0 ? null : t.output;
        StringBuilder sb = new StringBuilder();
        sb.append(title).append("\n").append(repeat('=', title.length())).append("\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Classes read:   ").append(t.classesRead).append('\n');
        sb.append("Methods patched:").append(' ').append(t.methodsPatched).append('\n');
        sb.append("Classes changed:").append(' ').append(t.classesChanged).append('\n');
        sb.append("Output:         ").append(output == null
                ? "none (input unchanged)" : output.getAbsolutePath()).append('\n');
        sb.append("Signing:        ").append(t.signature).append("\n\n");
        if (t.methodsPatched == 0) {
            sb.append("No matching method was found. The APK was not changed.\n");
        } else {
            sb.append("Matched methods:\n");
            for (String label : t.labels) sb.append("  · ").append(label).append('\n');
            sb.append("\nOnly methods defined inside the APK were rewritten. Server-side\n");
            sb.append("checks, native code and hardware values are not modified.\n");
        }
        Log.i("ModdingToolkit", title + ": " + t.methodsPatched + " method(s)"
                + (output == null ? "" : ", " + output.getName()));
        return sb.toString();
    }

    /** The debug engine also flips android:debuggable in the binary manifest. */
    static String debugPatcher(Context ctx, File apk, File out) throws Exception {
        Transform t = new Transform(ctx, out);
        t.patchDebuggable = true;
        t.forceRepackage = true;
        t.scan(apk, debugRule());
        StringBuilder sb = new StringBuilder();
        sb.append("DEBUG MENU ENABLER\n===================\n\n");
        sb.append("Input:          ").append(apk.getName()).append('\n');
        sb.append("Debug getters:  ").append(t.methodsPatched).append('\n');
        sb.append("Manifest:       android:debuggable=true (when present)\n");
        sb.append("Output:         ").append(t.output == null
                ? "none (input unchanged)" : t.output.getAbsolutePath()).append('\n');
        sb.append("Signing:        ").append(t.signature).append("\n\n");
        if (t.methodsPatched == 0) {
            sb.append("No isDebug style getter was found; only the manifest flag was checked.\n");
        } else {
            for (String label : t.labels) sb.append("  · ").append(label).append('\n');
        }
        sb.append("\nDebugging exposes data to anyone holding the APK. Use it on builds\n");
        sb.append("you own, and keep the original backup.\n");
        Log.i("ModdingToolkit", "Debug patcher: " + t.methodsPatched + " getter(s)");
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

        PatchSafety.Backup backup = null;
        if (ctx != null && Prefs.patchAutoBackup()) {
            backup = PatchSafety.createBackup(apk, PatchSafety.backupDir(ctx), "currency");
            Log.i("ModdingToolkit", "Safety backup: " + backup.file.getAbsolutePath());
        }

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
        if (backup != null) {
            sb.append("Backup:    ").append(backup.file.getAbsolutePath()).append('\n');
        }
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

        /** 5.8.0 - long value (const-wide + return-wide). */
        static Replacement wide(long value) {
            return new Replacement(4, value, null);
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
        /** 5.7.0 - preview mode never writes or signs anything. */
        boolean collectOnly;
        boolean patchDebuggable;
        boolean forceRepackage;
        final List<String> previewLines = new ArrayList<>();

        Transform(Context context, File work) {
            this.context = context;
            this.work = work;
        }

        void scan(File apk, ClassRule rule) throws IOException {
            Map<String, byte[]> replacements = rewrite(apk, rule);
            if (!replacements.isEmpty() || forceRepackage) {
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
                            if (collectOnly) {
                                direct.add(method);
                                if (previewLines.size() < 240) {
                                    previewLines.add(diffFor(method, r));
                                }
                            } else {
                                direct.add(replace(method, r));
                            }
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
                            if (collectOnly) {
                                virtual.add(method);
                                if (previewLines.size() < 240) {
                                    previewLines.add(diffFor(method, r));
                                }
                            } else {
                                virtual.add(replace(method, r));
                            }
                            methodsPatched++;
                            labels.add(r.label);
                            changed = true;
                        }
                    }
                    if (changed) {
                        classes.add(collectOnly ? cls : immutableClass(cls, direct, virtual));
                        classesChanged++;
                        changedDex = true;
                    } else {
                        classes.add(cls);
                    }
                }
                if (changedDex && !collectOnly) {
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

        /** Finds the template target and its new method without writing. */
        void previewTemplate(File apk, String requestedClass, String template) throws IOException {
            String requested = normalizeType(requestedClass);
            for (DexEntry dex : dexEntries(apk, work)) {
                DexBackedDexFile file = DexFileFactory.loadDexFile(dex.file, null);
                for (ClassDef cls : file.getClasses()) {
                    classesRead++;
                    if (requested.length() > 0 && !requested.equals(cls.getType())) continue;
                    if (requested.length() == 0 && !templateCandidate(cls)) continue;
                    TemplateMethod added = buildTemplate(cls.getType(), template);
                    targetClass = cls.getType();
                    targetMethod = added.method.getName() + "(" + paramTypes(added.method) + ")";
                    String type = added.method.getReturnType();
                    String body;
                    if ("damage".equals(template)) {
                        body = "    return-void";
                    } else if ("god".equals(template)) {
                        body = "    const/4 v0, 0x1\n    return v0";
                    } else if ("coins".equals(template)) {
                        body = "    const v0, 0xF423F\n    return v0";
                    } else {
                        body = "    const/16 v0, 0x270F\n    return v0";
                    }
                    previewLines.add(".class " + targetClass + "\n"
                            + "+ .method public static " + added.method.getName() + "("
                            + paramTypes(added.method) + ")" + type + "\n"
                            + "+ .locals 1\n" + body + "\n+ .end method\n");
                    methodsPatched = 1;
                    classesChanged = 1;
                    return;
                }
            }
            throw new IOException("Target class not found: "
                    + (requested.length() == 0 ? "auto-detect" : requested));
        }

        File repackage(File apk, String prefix) throws IOException {
            return repackage(apk, prefix, lastReplacements);
        }

        File repackage(File apk, String prefix, Map<String, byte[]> replacements)
                throws IOException {
            // 5.7.0 - dry run: every rewritten DEX is parsed again before the
            // archive is signed, so a malformed method never reaches the device.
            for (Map.Entry<String, byte[]> entry : replacements.entrySet()) {
                if (entry.getKey().matches("classes[0-9]*\\.dex")) {
                    PatchSafety.verifyDex(entry.getValue(), work);
                }
            }
            File target = new File(work, prefix + "-" + System.currentTimeMillis() + ".apk");
            Repackager.Options o = options(context);
            o.replacements.putAll(replacements);
            o.patchDebuggable = patchDebuggable;
            Repackager.Result result = Repackager.run(apk, target, o, null);
            if (!result.success) throw new IOException(result.error);
            signature = result.signature;
            return target;
        }
    }

    private static Repackager.Options options(Context ctx) throws IOException {
        Repackager.Options o = new Repackager.Options();
        o.v1 = Prefs.signV1();
        o.v2 = Prefs.signV2();
        o.v3 = Prefs.signV3();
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
        int count = replacement.kind == 2 ? Math.max(0, registers)
                : replacement.kind == 4 ? Math.max(2, registers)
                : Math.max(1, registers);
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
        if (replacement.kind == 4) {
            builder.addInstruction(new BuilderInstruction51l(Opcode.CONST_WIDE, 0,
                    replacement.number));
            builder.addInstruction(new BuilderInstruction11x(Opcode.RETURN_WIDE, 0));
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

    /** True for classes that are not part of the platform/framework itself. */
    static boolean appClass(String type) {
        return type != null && !type.startsWith("Landroid/") && !type.startsWith("Ljava/")
                && !type.startsWith("Ljavax/") && !type.startsWith("Lkotlin/")
                && !type.startsWith("Lkotlinx/") && !type.startsWith("Lcom/google/gson/");
    }

    static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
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
    /* Pre-patch preview                                                  */
    /* ------------------------------------------------------------------ */

    /** Result of a read-only scan shown before an engine is allowed to run. */
    public static final class Preview {
        public final String toolId;
        public final String targetClass;
        public final int methods;
        public final int classes;
        public final boolean found;
        public final String text;

        Preview(String toolId, String targetClass, int methods, int classes,
                boolean found, String text) {
            this.toolId = toolId;
            this.targetClass = targetClass;
            this.methods = methods;
            this.classes = classes;
            this.found = found;
            this.text = text;
        }
    }

    /** Returns the exact methods and replacement instructions for a patch. */
    public static Preview preview(Context ctx, String id, File apk, String arg,
                                  String template) {
        File work = outDir(ctx, null);
        try {
            if (apk == null || !apk.isFile()) throw new IOException("APK not found");
            if ("clone".equals(id) || "cloner".equals(id)) {
                String pkg = packageName(apk);
                String clone = PremiumToolkit.clonePackage(pkg);
                String text = "App cloner\n===========\n\n"
                        + "Original package: " + pkg + "\n"
                        + "Clone package:    " + clone + "\n"
                        + "Manifest entry:   AndroidManifest.xml\n\n"
                        + "The binary manifest package string is replaced in place;\n"
                        + "the rest of the APK is copied byte-for-byte and re-signed.\n";
                return new Preview(id, pkg, 1, 1, !pkg.isEmpty() && !pkg.equals(clone), text);
            }
            if ("template".equals(id)) {
                Transform t = new Transform(ctx, work);
                t.collectOnly = true;
                t.previewTemplate(apk, arg, template == null ? "god" : template);
                String text = "Template: " + (template == null ? "god" : template)
                        + "\nTarget:   " + t.targetClass + "\nMethod:   " + t.targetMethod
                        + "\n\n" + joinLines(t.previewLines);
                return new Preview(id, t.targetClass, t.methodsPatched, t.classesChanged,
                        true, text);
            }
            boolean currencyGetters = currencyGetters(ctx);
            ClassRule rule = "unlock".equals(id)
                    ? unlockRule(clampAmount(arg), currencyGetters)
                    : ruleFor(id, arg);
            if (rule == null) throw new IOException("Unknown modding engine: " + id);
            Transform t = new Transform(ctx, work);
            t.collectOnly = true;
            t.rewrite(apk, rule);
            StringBuilder sb = new StringBuilder();
            sb.append("Engine:   ").append(id).append('\n');
            sb.append("Input:    ").append(apk.getName()).append('\n');
            sb.append("Matches:  ").append(t.methodsPatched).append(" method(s) in ")
                    .append(t.classesChanged).append(" class(es)\n\n");
            if (t.previewLines.isEmpty()) {
                sb.append("No matching getter was found. ");
                if (!"debug".equals(id)) sb.append("The APK will not be changed.\n");
            } else {
                if ("unlock".equals(id)) {
                    sb.append(currencyGetters
                            ? "Currency getters will return " + clampAmount(arg) + ".\n\n"
                            : "Currency getters are disabled in Settings.\n\n");
                }
                sb.append(joinLines(t.previewLines));
                if (t.methodsPatched > t.previewLines.size()) {
                    sb.append("\n… ").append(t.methodsPatched - t.previewLines.size())
                            .append(" more match(es) not shown.\n");
                }
            }
            if ("debug".equals(id)) {
                sb.append("\nManifest: android:debuggable is flipped to true when the\n");
                sb.append("attribute exists in AndroidManifest.xml.\n");
            }
            return new Preview(id, "", t.methodsPatched, t.classesChanged,
                    t.methodsPatched > 0 || "debug".equals(id), sb.toString());
        } catch (Throwable t) {
            Log.e("ModdingToolkit", "Preview [" + id + "] failed", t);
            return new Preview(id, "", 0, 0, false,
                    "Preview failed: " + t);
        }
    }

    static ClassRule ruleFor(String id, String arg) {
        if ("iap".equals(id)) return iapRule();
        if ("bool".equals(id)) return booleanRule();
        if ("ads".equals(id)) return adRule();
        if ("spoof".equals(id)) return spoofRule();
        if ("signature".equals(id)) return signatureRule();
        if ("lvl".equals(id)) return lvlRule();
        if ("anticheat".equals(id)) return anticheatRule();
        if ("emulator".equals(id)) return emulatorRule();
        if ("version".equals(id)) return versionRule();
        if ("debug".equals(id)) return debugRule();
        if ("secure".equals(id)) return secureRule();
        return null;
    }

    static String joinLines(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) sb.append(line).append('\n');
        return sb.toString();
    }

    static String diffFor(Method method, Replacement replacement) {
        return "--- " + method.getDefiningClass() + "->" + method.getName()
                + "(" + paramTypes(method) + ")" + method.getReturnType() + "\n"
                + methodSnippet(method) + "\n+++ patched\n"
                + replacementSnippet(replacement) + "\n";
    }

    /** A short, readable Smali view of the original method. */
    static String methodSnippet(Method method) {
        StringBuilder sb = new StringBuilder();
        int registers = method.getImplementation() == null
                ? 0 : method.getImplementation().getRegisterCount();
        sb.append("    .locals ").append(Math.max(0, registers)).append('\n');
        if (method.getImplementation() != null) {
            int count = 0;
            for (Instruction instruction : method.getImplementation().getInstructions()) {
                if (count++ >= 8) {
                    sb.append("    # … more instructions\n");
                    break;
                }
                sb.append("    ").append(formatInstruction(instruction)).append('\n');
            }
        }
        return sb.toString().trim();
    }

    /** A short, readable Smali view of the replacement body. */
    static String replacementSnippet(Replacement replacement) {
        if (replacement.kind == 2) return "    .locals 0\n    return-void";
        if (replacement.kind == 3) {
            return "    .locals 1\n    const-string v0, \"" + replacement.text
                    + "\"\n    return-object v0";
        }
        if (replacement.kind == 4) {
            return "    .locals 2\n    const-wide v0, 0x"
                    + Long.toHexString(replacement.number) + "L\n    return-wide v0";
        }
        String value = Long.toString(replacement.number);
        if (replacement.number >= -8 && replacement.number <= 7) {
            return "    .locals 1\n    const/4 v0, 0x" + Long.toHexString(replacement.number)
                    + "\n    return v0";
        }
        if (replacement.number >= Short.MIN_VALUE && replacement.number <= Short.MAX_VALUE) {
            return "    .locals 1\n    const/16 v0, 0x" + Long.toHexString(replacement.number)
                    + "\n    return v0";
        }
        return "    .locals 1\n    const v0, 0x" + Long.toHexString(replacement.number)
                + "\n    return v0";
    }

    static String formatInstruction(Instruction instruction) {
        String opcode = instruction.getOpcode().name;
        StringBuilder sb = new StringBuilder(opcode);
        if (instruction instanceof ThreeRegisterInstruction) {
            ThreeRegisterInstruction r = (ThreeRegisterInstruction) instruction;
            sb.append(" v").append(r.getRegisterA()).append(", v").append(r.getRegisterB())
                    .append(", v").append(r.getRegisterC());
        } else if (instruction instanceof TwoRegisterInstruction) {
            TwoRegisterInstruction r = (TwoRegisterInstruction) instruction;
            sb.append(" v").append(r.getRegisterA()).append(", v").append(r.getRegisterB());
        } else if (instruction instanceof OneRegisterInstruction) {
            sb.append(" v").append(((OneRegisterInstruction) instruction).getRegisterA());
        }
        if (instruction instanceof WideLiteralInstruction) {
            sb.append(", 0x").append(Long.toHexString(
                    ((WideLiteralInstruction) instruction).getWideLiteral()));
        } else if (instruction instanceof NarrowLiteralInstruction) {
            sb.append(", 0x").append(Long.toHexString(
                    ((NarrowLiteralInstruction) instruction).getNarrowLiteral() & 0xffffffffL));
        }
        if (instruction instanceof ReferenceInstruction) {
            Object reference = ((ReferenceInstruction) instruction).getReference();
            if (reference != null) sb.append(", ").append(reference);
        }
        return sb.toString();
    }

    static String packageName(File apk) {
        try {
            ZipFile zip = new ZipFile(apk);
            try {
                ZipEntry entry = zip.getEntry("AndroidManifest.xml");
                if (entry == null) return "";
                String text = BinaryXml.decode(readStream(zip.getInputStream(entry)));
                Matcher m = Pattern.compile("package=\"([^\"]+)\"").matcher(text);
                return m.find() ? m.group(1) : "";
            } finally {
                zip.close();
            }
        } catch (Throwable ignored) {
            return "";
        }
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
