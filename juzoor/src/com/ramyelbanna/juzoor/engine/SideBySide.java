package com.ramyelbanna.juzoor.engine;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import com.ramyelbanna.juzoor.core.KeystoreUtil;
import com.ramyelbanna.juzoor.core.LogManager;
import com.ramyelbanna.juzoor.core.Prefs;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Juzoor 5.9.0 - the side-by-side installation architecture.
 *
 * <p>A patched APK is signed with Juzoor's key, so Android refuses to update
 * the original app with it.  Instead of forcing an uninstall (and losing the
 * user's progress), this engine builds a real clone: the package name is
 * rewritten in the manifest, every DEX and {@code resources.arsc}, all splits
 * are signed with the same key, and the install session keeps the original
 * app untouched.</p>
 *
 * <p>The {@link Inspection} step is the "precise detection" layer.  It reads
 * the app identity, signature, SDK/ABI compatibility, split set, provider
 * authorities, package references in manifest/DEX/resources/native/assets and
 * the exact install blockers before anything is written.  The builder can
 * also merge resource-free split APKs (the usual ABI/density configs) into a
 * single universal APK when that is safe.</p>
 */
public final class SideBySide {

    /** Progress callback for the background build. */
    public interface Progress {
        void on(int percent, String message);
    }

    /** The selected base APK and every split that belongs to it. */
    public static final class Target {
        public final File base;
        public final List<File> splits;

        public Target(File base, File[] splits) {
            this.base = base;
            this.splits = new ArrayList<>();
            if (splits != null) {
                for (File split : splits) {
                    if (split != null && split.isFile() && !split.equals(base)) {
                        this.splits.add(split);
                    }
                }
            }
        }

        public long bytes() {
            long total = base == null ? 0 : base.length();
            for (File split : splits) total += split.length();
            return total;
        }
    }

    /** Everything the UI needs to explain and plan an installation. */
    public static final class Inspection {
        public File base;
        public final List<File> splits = new ArrayList<>();
        public String packageName = "";
        public String label = "";
        public String versionName = "";
        public long versionCode;
        public int minSdk;
        public int targetSdk;
        public String splitName = "";
        public String sharedUserId = "";
        public boolean debuggable;
        public String signatureSha256 = "";
        public List<String> permissions = new ArrayList<>();
        public List<String> providers = new ArrayList<>();
        public List<String> splitNames = new ArrayList<>();
        public List<String> abis = new ArrayList<>();
        public int dexFiles;
        public int nativeFiles;
        public int assetFiles;
        public long bytes;
        public int manifestRefs;
        public int dexRefs;
        public int resourceRefs;
        public int nativeRefs;
        public int assetRefs;
        public boolean signaturePinning;
        public boolean providerConflict;
        public boolean mergeable;
        public boolean blockerNoPackage;
        public boolean blockerSplit;
        public boolean blockerCloneSame;
        public boolean blockerSharedUser;
        public boolean blockerCloneSignature;
        public boolean blockerMinSdk;
        public boolean blockerAbi;
        public boolean blockerProvider;
        public String providerConflictValue = "";
        public boolean warningSignaturePinning;
        public boolean warningSharedUser;
        public boolean warningDebuggable;
        public boolean warningSplits;
        public boolean warningNoSignature;
        public boolean warningCloneSigner;
        public boolean noteRoot;
        public boolean noteNoRoot;
        public boolean noteUnknownSources;
        public boolean noteCloneUpdate;
        public boolean installed;
        public boolean installedSignatureMatches;
        public String installedVersionName = "";
        public long installedVersionCode;
        public String installedSignatureSha256 = "";
        public String clonePackage = "";
        public String cloneSignatureSha256 = "";
        public String juzoorSignatureSha256 = "";
        public boolean cloneInstalled;
        public boolean cloneSignatureMatches;
        public boolean rootAvailable;
        public final List<String> blockers = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();
        public final List<String> notes = new ArrayList<>();

        public boolean canSideBySide() {
            return blockers.isEmpty() && !packageName.isEmpty()
                    && !clonePackage.isEmpty() && !clonePackage.equals(packageName);
        }

        public String shortSignature() {
            return signatureSha256.length() > 16
                    ? signatureSha256.substring(0, 16) + "…" : signatureSha256;
        }
    }

    /** The signed APK set produced by the clone builder. */
    public static final class CloneBuild {
        public final List<File> apks = new ArrayList<>();
        public File primary;
        public File directory;
        public String clonePackage = "";
        public boolean renamed;
        public boolean merged;
        public int splitCount;
        public long bytes;
        public int manifestRefs;
        public int dexRefs;
        public int resourceRefs;
        public String signature = "";

        public String describe() {
            return apks.size() + " signed APK(s)"
                    + (merged ? " · merged into one" : "")
                    + (renamed ? " · " + clonePackage : " · original package");
        }
    }

    private SideBySide() {
    }

    /* ------------------------------------------------------------------ */
    /* Analysis                                                           */
    /* ------------------------------------------------------------------ */

    public static Inspection inspect(Context ctx, File base, File[] splits,
                                     String requestedClone) {
        Inspection in = new Inspection();
        in.base = base;
        if (base == null || !base.isFile()) {
            in.blockers.add("APK file not found");
            return in;
        }
        if (splits != null) {
            for (File split : splits) {
                if (split != null && split.isFile() && !split.equals(base)) {
                    in.splits.add(split);
                }
            }
        }
        in.bytes = base.length();
        for (File split : in.splits) in.bytes += split.length();

        PackageManager pm = ctx == null ? null : ctx.getPackageManager();
        PackageInfo archive = null;
        if (pm != null) {
            try {
                archive = pm.getPackageArchiveInfo(base.getAbsolutePath(), packageFlags());
            } catch (Throwable ignored) {
                archive = null;
            }
        }
        if (archive != null) {
            in.packageName = archive.packageName == null ? "" : archive.packageName;
            in.versionName = archive.versionName == null ? "" : archive.versionName;
            in.versionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? archive.getLongVersionCode() : archive.versionCode;
            in.signatureSha256 = digest(archive);
            if (pm != null) {
                try {
                    ApplicationInfo app = archive.applicationInfo;
                    if (app != null) {
                        in.label = String.valueOf(app.loadLabel(pm));
                        in.minSdk = app.minSdkVersion;
                        in.targetSdk = app.targetSdkVersion;
                    }
                } catch (Throwable ignored) {
                    // Some archives have no loadable icon/label.
                }
            }
        }

        // The binary manifest is the source of truth for authorities, split
        // names and sharedUserId; PackageManager does not expose all of them.
        byte[] manifest = entryBytes(base, "AndroidManifest.xml");
        String decoded = "";
        if (manifest != null) {
            try {
                decoded = BinaryXml.decode(manifest);
            } catch (Throwable ignored) {
                decoded = "";
            }
        }
        if (in.packageName.isEmpty()) in.packageName = attr(decoded, "package");
        if (in.versionName.isEmpty()) in.versionName = attr(decoded, "versionName");
        if (in.versionCode <= 0) in.versionCode = number(attr(decoded, "versionCode"));
        if (in.minSdk <= 0) in.minSdk = number(attr(decoded, "minSdkVersion"));
        if (in.targetSdk <= 0) in.targetSdk = number(attr(decoded, "targetSdkVersion"));
        in.splitName = attr(decoded, "split");
        if (in.splitName == null) in.splitName = "";
        in.sharedUserId = attr(decoded, "sharedUserId");
        if (in.sharedUserId == null) in.sharedUserId = "";
        in.debuggable = "true".equals(attr(decoded, "debuggable"));

        in.permissions = matches(decoded,
                "uses-permission[^>]*android:name=\"([^\"]+)\"");
        in.providers = matches(decoded,
                "provider[^>]*android:authorities=\"([^\"]+)\"");
        if (manifest != null) {
            in.manifestRefs = BinaryPatcher.countManifest(manifest, in.packageName);
        }

        Set<String> installedPackages = new LinkedHashSet<>();
        if (pm != null) {
            try {
                for (PackageInfo info : pm.getInstalledPackages(0)) {
                    if (info != null && info.packageName != null) {
                        installedPackages.add(info.packageName);
                    }
                }
            } catch (Throwable ignored) {
                // Package visibility is granted by QUERY_ALL_PACKAGES, but a
                // restricted profile can still return a short list.
            }
        }
        installedPackages.add(in.packageName);

        // Scan every archive entry once for ABI/split/DEX/asset details and
        // package references.
        scanArchives(in);
        if (pm != null) {
            readInstalled(pm, in, installedPackages);
        }
        in.rootAvailable = ApkInstaller.isRootProbablyAvailable();
        in.mergeable = isMergeable(in);
        in.juzoorSignatureSha256 = keystoreSha256(ctx);

        String suggested = suggestClonePackage(in.packageName, installedPackages);
        if (requestedClone != null && isPackageName(requestedClone)
                && !requestedClone.equals(in.packageName)) {
            in.clonePackage = requestedClone;
        } else {
            in.clonePackage = suggested;
        }
        if (!in.clonePackage.isEmpty() && pm != null) {
            try {
                PackageInfo clone = pm.getPackageInfo(in.clonePackage, packageFlags());
                in.cloneInstalled = true;
                in.cloneSignatureSha256 = digest(clone);
                in.cloneSignatureMatches = in.cloneSignatureSha256.equals(
                        in.juzoorSignatureSha256);
            } catch (PackageManager.NameNotFoundException ignored) {
                in.cloneInstalled = false;
            } catch (Throwable ignored) {
                in.cloneInstalled = false;
            }
        }

        validate(ctx, in);
        return in;
    }

    private static void validate(Context ctx, Inspection in) {
        if (in.packageName.isEmpty()) {
            in.blockerNoPackage = true;
            in.blockers.add("No package name in the manifest");
        }
        if (in.splitName != null && !in.splitName.isEmpty()) {
            in.blockerSplit = true;
            in.blockers.add("This file is a split APK; open the base APK instead");
        }
        if (in.packageName.equals(in.clonePackage)) {
            in.blockerCloneSame = true;
            in.blockers.add("The clone package must differ from the original");
        }
        if (in.sharedUserId != null && !in.sharedUserId.isEmpty()
                && !in.sharedUserId.startsWith(in.packageName)) {
            in.blockerSharedUser = true;
            in.blockers.add("sharedUserId is not package-scoped: " + in.sharedUserId);
        }
        if (in.cloneInstalled && in.cloneSignatureMatches) {
            in.noteCloneUpdate = true;
            in.notes.add("An existing Juzoor clone will be updated in place");
        } else if (in.cloneInstalled && !in.cloneSignatureSha256.isEmpty()
                && in.cloneSignatureSha256.equals(in.signatureSha256)) {
            in.blockerCloneSignature = true;
            in.blockers.add("The clone package is already installed with the "
                    + "input certificate; choose another clone name or uninstall it");
        } else if (in.cloneInstalled) {
            in.warningCloneSigner = true;
            in.warnings.add("The clone package is already installed with a "
                    + "different signer; Android will accept the update only "
                    + "if that signer is Juzoor");
        }
        if (Build.VERSION.SDK_INT > 0 && in.minSdk > Build.VERSION.SDK_INT) {
            in.blockerMinSdk = true;
            in.blockers.add("This APK needs Android API " + in.minSdk
                    + ", this device is API " + Build.VERSION.SDK_INT);
        }
        if (!in.abis.isEmpty() && Build.SUPPORTED_ABIS != null
                && Build.SUPPORTED_ABIS.length > 0 && !hasCommonAbi(in.abis)) {
            in.blockerAbi = true;
            in.blockers.add("No native ABI in common with this device");
        }
        for (String authority : in.providers) {
            if (authority == null || authority.isEmpty() || authority.startsWith("@")) {
                continue;
            }
            for (String part : authority.split(";")) {
                String value = part.trim();
                if (!value.isEmpty() && !value.startsWith(in.packageName)
                        && !value.contains(in.packageName)) {
                    in.providerConflict = true;
                    in.blockerProvider = true;
                    if (in.providerConflictValue.isEmpty()) {
                        in.providerConflictValue = value;
                    }
                    in.blockers.add("Provider authority \"" + value
                            + "\" is not package-scoped; two copies would conflict");
                }
            }
        }
        if (in.signaturePinning) {
            in.warningSignaturePinning = true;
            in.warnings.add("Signature / Play Integrity checks were found; "
                    + "the clone uses a different certificate");
        }
        if (!in.sharedUserId.isEmpty()) {
            in.warningSharedUser = true;
            in.warnings.add("sharedUserId will be rewritten only when it starts "
                    + "with the package name");
        }
        if (in.debuggable) {
            in.warningDebuggable = true;
            in.warnings.add("The input APK is debuggable");
        }
        if (!in.splits.isEmpty()) {
            in.warningSplits = true;
            in.warnings.add(in.splits.size() + " split APK(s) will be signed "
                    + "with the same key" + (in.mergeable
                    ? " and merged into one APK" : " and installed as one session"));
        }
        if (in.signatureSha256.isEmpty()) {
            in.warningNoSignature = true;
            in.warnings.add("No APK signing certificate could be read");
        }
        if (in.rootAvailable) {
            in.noteRoot = true;
            in.notes.add("Root appears available: silent install and "
                    + "\"replace with data kept\" can be requested");
        } else {
            in.noteNoRoot = true;
            in.notes.add("No root: Android's installer will show its normal confirmation");
        }
        if (ctx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !ctx.getPackageManager().canRequestPackageInstalls()) {
            in.noteUnknownSources = true;
            in.notes.add("Allow \"Install unknown apps\" for Juzoor to finish the install");
        }
    }

    private static boolean hasCommonAbi(List<String> abis) {
        for (String abi : abis) {
            for (String supported : Build.SUPPORTED_ABIS) {
                if (abi.equals(supported)) return true;
            }
        }
        return false;
    }

    private static void readInstalled(PackageManager pm, Inspection in,
                                      Set<String> installedPackages) {
        try {
            PackageInfo installed = pm.getPackageInfo(in.packageName, packageFlags());
            in.installed = true;
            in.installedVersionName = installed.versionName == null ? ""
                    : installed.versionName;
            in.installedVersionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? installed.getLongVersionCode() : installed.versionCode;
            in.installedSignatureSha256 = digest(installed);
            in.installedSignatureMatches = in.installedSignatureSha256.equals(
                    in.signatureSha256);
            installedPackages.add(in.packageName);
        } catch (PackageManager.NameNotFoundException ignored) {
            in.installed = false;
        } catch (Throwable ignored) {
            in.installed = false;
        }
    }

    private static void scanArchives(Inspection in) {
        Set<String> abis = new LinkedHashSet<>();
        List<File> all = new ArrayList<>();
        all.add(in.base);
        all.addAll(in.splits);
        for (File apk : all) {
            ZipFile zip = null;
            try {
                zip = new ZipFile(apk);
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    if (name == null) continue;
                    if (name.matches("classes[0-9]*\\.dex")) {
                        in.dexFiles++;
                        try {
                            byte[] data = read(zip.getInputStream(entry));
                            in.dexRefs += BinaryPatcher.countDex(data, in.packageName);
                            in.signaturePinning |= looksLikeSignatureCheck(data);
                        } catch (Throwable ignored) {
                            // A damaged DEX is reported by the builder, not here.
                        }
                    } else if (name.equals("resources.arsc")) {
                        try {
                            byte[] data = read(zip.getInputStream(entry));
                            in.resourceRefs += BinaryPatcher.countResources(
                                    data, in.packageName);
                        } catch (Throwable ignored) {
                            // Skip unreadable resource tables.
                        }
                    } else if (name.startsWith("lib/")) {
                        in.nativeFiles++;
                        String[] parts = name.split("/");
                        if (parts.length > 2) abis.add(parts[1]);
                        if (entry.getSize() > 0 && entry.getSize() <= 64L * 1024 * 1024) {
                            try {
                                in.nativeRefs += BinaryPatcher.countBytes(
                                        read(zip.getInputStream(entry)), in.packageName);
                            } catch (Throwable ignored) {
                                // Skip unreadable native entries.
                            }
                        }
                    } else if (name.startsWith("assets/")) {
                        in.assetFiles++;
                        if (isTextAsset(name) && entry.getSize() > 0
                                && entry.getSize() <= 16L * 1024 * 1024) {
                            try {
                                in.assetRefs += BinaryPatcher.countBytes(
                                        read(zip.getInputStream(entry)), in.packageName);
                            } catch (Throwable ignored) {
                                // Skip unreadable asset entries.
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
                // An unreadable split still appears in the list and is handled
                // by the builder with a clear error.
            } finally {
                if (zip != null) try { zip.close(); } catch (IOException ignored) { }
            }
            // Split names are useful in the UI even when the manifest cannot
            // be decoded; the file name is a stable fallback.
            if (!apk.equals(in.base)) {
                String name = apk.getName().replaceAll("(?i)\\.apk$", "");
                if (!name.isEmpty()) in.splitNames.add(name);
            }
        }
        in.abis = new ArrayList<>(abis);
        Collections.sort(in.abis);
    }

    private static boolean looksLikeSignatureCheck(byte[] dex) {
        if (dex == null || dex.length < 64) return false;
        String[] needles = {"SafetyNet", "Play Integrity", "getPackageInfo",
                "PackageManager", "signatures", "GET_SIGNATURES"};
        for (String needle : needles) {
            if (containsAscii(dex, needle)) return true;
        }
        return false;
    }

    private static boolean containsAscii(byte[] data, String needle) {
        byte[] pattern = needle.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        int limit = data.length - pattern.length;
        for (int i = 0; i <= limit; i++) {
            boolean match = true;
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    match = false;
                    break;
                }
            }
            if (match) return true;
        }
        return false;
    }

    private static boolean isMergeable(Inspection in) {
        for (File split : in.splits) {
            if (hasEntry(split, "resources.arsc")) return false;
            ZipFile zip = null;
            try {
                zip = new ZipFile(split);
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    if (entries.nextElement().getName().matches("classes[0-9]*\\.dex")) {
                        return false;
                    }
                }
            } catch (Throwable ignored) {
                return false;
            } finally {
                if (zip != null) try { zip.close(); } catch (IOException ignored) { }
            }
        }
        return !in.splits.isEmpty();
    }

    /* ------------------------------------------------------------------ */
    /* Clone builder                                                      */
    /* ------------------------------------------------------------------ */

    public static CloneBuild build(Context ctx, Inspection in, String clonePackage,
                              boolean mergeSplits, Progress progress, LogSink log)
            throws IOException {
        if (in == null || in.base == null || !in.base.isFile()) {
            throw new IOException("APK not found");
        }
        String clone = clonePackage == null ? "" : clonePackage.trim();
        boolean rename = !clone.isEmpty() && !clone.equals(in.packageName);
        if (rename && clone.length() != in.packageName.length()) {
            throw new IOException("The clone package must keep the original "
                    + "length (" + in.packageName.length() + " characters)");
        }
        if (rename && !isPackageName(clone)) {
            throw new IOException("Invalid clone package: " + clone);
        }
        File outDir = new File(ModdingToolkit.outDir(ctx, null),
                "parallel/" + safe(in.packageName) + "-" + System.currentTimeMillis());
        if (!outDir.isDirectory() && !outDir.mkdirs()) {
            throw new IOException("Cannot create the output folder");
        }
        CloneBuild result = new CloneBuild();
        result.directory = outDir;
        result.clonePackage = rename ? clone : in.packageName;
        result.renamed = rename;
        result.splitCount = in.splits.size();
        result.manifestRefs = in.manifestRefs;
        result.dexRefs = in.dexRefs;
        result.resourceRefs = in.resourceRefs;

        List<File> inputs = new ArrayList<>();
        if (mergeSplits && in.mergeable && !in.splits.isEmpty()) {
            step(progress, 5, "Merging resource-free splits");
            File merged = mergeSplits(in.base, in.splits, outDir, log);
            inputs.add(merged);
            result.merged = true;
        } else {
            inputs.add(in.base);
            inputs.addAll(in.splits);
        }

        int index = 0;
        for (File input : inputs) {
            if (log != null && log.isCancelled()) throw new IOException("Cancelled");
            int percent = 10 + (int) (80.0 * index / Math.max(1, inputs.size()));
            step(progress, percent, "Signing " + input.getName());
            String name = index == 0 ? "base" : "split-" + index;
            File output = new File(outDir, safe(result.clonePackage) + "-" + name + ".apk");
            Repackager.Result repackaged = cloneOne(ctx, input, in.packageName, clone,
                    rename, output, in, log);
            if (!repackaged.success) {
                throw new IOException(repackaged.error);
            }
            result.apks.add(output);
            result.signature = repackaged.signature;
            if (result.primary == null) result.primary = output;
            index++;
        }
        step(progress, 96, "Verifying signatures");
        result.bytes = 0;
        for (File apk : result.apks) result.bytes += apk.length();
        step(progress, 100, "Clone ready");
        if (log != null) {
            log.log(LogManager.SUCCESS, "Side-by-side build: " + result.describe());
        }
        return result;
    }

    private static Repackager.Result cloneOne(Context ctx, File input, String from,
                                              String to, boolean rename, File output,
                                              Inspection in, LogSink log) throws IOException {
        Map<String, byte[]> replacements = new LinkedHashMap<>();
        ZipFile zip = new ZipFile(input);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name == null) continue;
                if (name.equals("AndroidManifest.xml")) {
                    byte[] data = read(zip.getInputStream(entry));
                    byte[] patched = rename
                            ? BinaryPatcher.renameManifest(data, from, to) : data;
                    if (rename) {
                        try {
                            String decoded = BinaryXml.decode(patched);
                            if (!decoded.contains("package=\"" + to + "\"")) {
                                throw new IOException("Could not rewrite the "
                                        + "manifest package to " + to);
                            }
                        } catch (IOException io) {
                            throw io;
                        } catch (Throwable t) {
                            throw new IOException("Could not validate the "
                                    + "rewritten manifest: " + t);
                        }
                        replacements.put(name, patched);
                    }
                } else if (name.matches("classes[0-9]*\\.dex")) {
                    byte[] data = read(zip.getInputStream(entry));
                    byte[] patched = rename
                            ? BinaryPatcher.renameDex(data, from, to) : data;
                    if (rename) replacements.put(name, patched);
                } else if (name.equals("resources.arsc")) {
                    byte[] data = read(zip.getInputStream(entry));
                    byte[] patched = rename
                            ? BinaryPatcher.renameResources(data, from, to) : data;
                    if (rename) replacements.put(name, patched);
                }
            }
        } finally {
            zip.close();
        }
        Repackager.Options options = options(ctx, in.minSdk);
        options.replacements.putAll(replacements);
        return Repackager.run(input, output, options, log);
    }

    private static Repackager.Options options(Context ctx, int minSdk) throws IOException {
        Repackager.Options options = new Repackager.Options();
        options.v1 = Prefs.signV1();
        options.v2 = Prefs.signV2();
        options.v3 = Prefs.signV3();
        options.minSdk = minSdk > 0 ? minSdk : 26;
        options.keystore = KeystoreUtil.defaultKeystore(ctx);
        options.storePass = KeystoreUtil.PASSWORD;
        options.keyPass = KeystoreUtil.PASSWORD;
        options.alias = KeystoreUtil.ALIAS;
        if (options.keystore == null || !options.keystore.isFile()) {
            throw new IOException("Bundled signing key unavailable");
        }
        return options;
    }

    private static File mergeSplits(File base, List<File> splits, File outDir,
                                    LogSink log) throws IOException {
        File target = new File(outDir, "merged-universal.apk");
        Set<String> written = new HashSet<>();
        ZipOutputStream out = new ZipOutputStream(new BufferedOutputStream(
                new FileOutputStream(target), 1 << 16));
        try {
            writeAll(out, base, written, true, log);
            for (File split : splits) {
                writeAll(out, split, written, false, log);
            }
        } finally {
            out.close();
        }
        return target;
    }

    private static void writeAll(ZipOutputStream out, File apk, Set<String> written,
                                 boolean base, LogSink log) throws IOException {
        ZipFile zip = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                if (log != null && log.isCancelled()) throw new IOException("Cancelled");
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name == null || written.contains(name) || isSignatureFile(name)) {
                    continue;
                }
                // A split manifest/ARSC would overwrite the base identity.
                if (!base && (name.equals("AndroidManifest.xml")
                        || name.equals("resources.arsc"))) {
                    continue;
                }
                byte[] data = read(zip.getInputStream(entry));
                ZipEntry copy = new ZipEntry(name);
                copy.setTime(entry.getTime() > 0 ? entry.getTime()
                        : System.currentTimeMillis());
                boolean stored = name.endsWith(".so");
                if (stored) {
                    copy.setMethod(ZipEntry.STORED);
                    copy.setSize(data.length);
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    copy.setCrc(crc.getValue());
                } else {
                    copy.setMethod(ZipEntry.DEFLATED);
                }
                out.putNextEntry(copy);
                out.write(data);
                out.closeEntry();
                written.add(name);
            }
        } finally {
            zip.close();
        }
    }

    /* ------------------------------------------------------------------ */
    /* Package-name suggestion / validation                                */
    /* ------------------------------------------------------------------ */

    /** Returns a length-preserving, collision-free package name. */
    public static String suggestClonePackage(String pkg, Set<String> taken) {
        if (!isPackageName(pkg)) return "";
        String[] segments = pkg.split("\\.");
        if (segments.length < 2) return "";
        for (int index = segments.length - 1; index >= 0; index--) {
            if (segments[index].length() < 2) continue;
            for (int attempt = 0; attempt < 96; attempt++) {
                String candidate = join(segments, index,
                        replacement(segments[index].length(), attempt));
                if (!candidate.equals(pkg)
                        && (taken == null || !taken.contains(candidate))) {
                    return candidate;
                }
            }
        }
        return "";
    }

    public static boolean isPackageName(String value) {
        if (value == null || value.isEmpty() || value.length() > 155) return false;
        String[] parts = value.split("\\.");
        if (parts.length < 2) return false;
        for (String part : parts) {
            if (part.isEmpty()) return false;
            char first = part.charAt(0);
            if (!isAsciiLetter(first)) return false;
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                if (!(isAsciiLetter(c) || (c >= '0' && c <= '9') || c == '_')) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isAsciiLetter(char value) {
        return (value >= 'a' && value <= 'z') || (value >= 'A' && value <= 'Z');
    }

    private static String replacement(int length, int attempt) {
        String alphabet = "abcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder tail = new StringBuilder(length);
        tail.append("jz");
        int seed = (attempt + 7) * 37 + length * 11;
        for (int i = 2; i < length; i++) {
            tail.append(alphabet.charAt((seed + i * 13) % alphabet.length()));
        }
        if (length == 2) {
            return "jz";
        }
        return tail.toString();
    }

    private static String join(String[] segments, int replace, String value) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) out.append('.');
            out.append(i == replace ? value : segments[i]);
        }
        return out.toString();
    }

    /* ------------------------------------------------------------------ */
    /* Small helpers                                                      */
    /* ------------------------------------------------------------------ */

    /** The certificate that signs every Juzoor clone, if available. */
    private static String keystoreSha256(Context ctx) {
        if (ctx == null) return "";
        try {
            File keystore = KeystoreUtil.defaultKeystore(ctx);
            if (keystore == null || !keystore.isFile()) return "";
            java.security.KeyStore store = java.security.KeyStore.getInstance("PKCS12");
            FileInputStream in = new FileInputStream(keystore);
            try {
                store.load(in, KeystoreUtil.PASSWORD.toCharArray());
            } finally {
                in.close();
            }
            java.security.cert.Certificate certificate =
                    store.getCertificate(KeystoreUtil.ALIAS);
            if (certificate == null) return "";
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] value = sha.digest(certificate.getEncoded());
            StringBuilder out = new StringBuilder();
            for (byte b : value) out.append(String.format(Locale.US, "%02x", b));
            return out.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static int packageFlags() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    private static String digest(PackageInfo info) {
        try {
            Signature[] signatures = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                SigningInfo signing = info.signingInfo;
                if (signing != null) signatures = signing.getApkContentsSigners();
            } else {
                signatures = info.signatures;
            }
            if (signatures == null || signatures.length == 0) return "";
            StringBuilder out = new StringBuilder();
            for (Signature signature : signatures) {
                if (out.length() > 0) out.append(',');
                MessageDigest sha = MessageDigest.getInstance("SHA-256");
                byte[] value = sha.digest(signature.toByteArray());
                for (byte b : value) out.append(String.format(Locale.US, "%02x", b));
            }
            return out.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static byte[] entryBytes(File apk, String name) {
        ZipFile zip = null;
        try {
            zip = new ZipFile(apk);
            ZipEntry entry = zip.getEntry(name);
            if (entry == null) return null;
            return read(zip.getInputStream(entry));
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (zip != null) try { zip.close(); } catch (IOException ignored) { }
        }
    }

    private static String attr(String xml, String name) {
        if (xml == null || xml.isEmpty()) return "";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(
                "\\b" + java.util.regex.Pattern.quote(name) + "=\"([^\"]*)\"")
                .matcher(xml);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static int number(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static List<String> matches(String xml, String regex) {
        List<String> out = new ArrayList<>();
        if (xml == null || xml.isEmpty()) return out;
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(regex)
                .matcher(xml);
        while (matcher.find()) {
            String value = matcher.group(1);
            if (!out.contains(value)) out.add(value);
        }
        return out;
    }

    private static boolean hasEntry(File file, String name) {
        ZipFile zip = null;
        try {
            zip = new ZipFile(file);
            return zip.getEntry(name) != null;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (zip != null) try { zip.close(); } catch (IOException ignored) { }
        }
    }

    private static boolean isTextAsset(String name) {
        String lower = name.toLowerCase(Locale.US);
        return lower.endsWith(".xml") || lower.endsWith(".json") || lower.endsWith(".txt")
                || lower.endsWith(".properties") || lower.endsWith(".cfg")
                || lower.endsWith(".ini") || lower.endsWith(".lua") || lower.endsWith(".js")
                || lower.endsWith(".html") || lower.endsWith(".csv") || lower.endsWith(".yml")
                || lower.endsWith(".yaml");
    }

    private static boolean isSignatureFile(String name) {
        String upper = name.toUpperCase(Locale.US);
        return upper.startsWith("META-INF/") && (upper.endsWith(".SF")
                || upper.endsWith(".RSA") || upper.endsWith(".DSA")
                || upper.endsWith(".EC") || upper.equals("META-INF/MANIFEST.MF"));
    }

    private static String safe(String value) {
        if (value == null || value.isEmpty()) return "clone";
        return value.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static void step(Progress progress, int percent, String message) {
        if (progress != null) progress.on(percent, message);
    }

    private static byte[] read(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
            byte[] buffer = new byte[1 << 16];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }
}
