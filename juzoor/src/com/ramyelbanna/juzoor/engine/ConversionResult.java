package com.ramyelbanna.juzoor.engine;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Everything a finished conversion reports back to the UI. */
public class ConversionResult {
    /** Single source of truth for every generated report and README. */
    public static final String GENERATOR_VERSION = "5.9.0";
    /** Embedded Java decompiler shown in the UI and reports. */
    public static final String JAVA_ENGINE = "Jadx 1.5.1";

    public File apkFile;
    public long bytes;
    public int classCount;
    public long durationMs;
    public String error;
    public int fileCount;
    public File outputDir;
    public boolean success;
    public File zipFile;
    public String packageName = "";
    public String appLabel = "";
    public String versionName = "";
    public long versionCode = 0;
    public int minSdk = 26;
    public int targetSdk = 34;
    public int dexCount = 0;
    public int resourceCount = 0;
    public boolean isBundle = false;
    public String bundleKind = "APK";
    public int splitCount = 0;

    /* --- Juzoor 2.0 --- */
    public int nativeLibCount = 0;
    public int nativeDecryptedCount = 0;
    public int packerCount = 0;
    public int stringTotal = 0;
    public int stringEncrypted = 0;
    public int stringReadable = 0;
    public int stringDecoded = 0;
    public int stringRecovered = 0;
    public int libraryCount = 0;
    public File reportFile;
    public File reportJson;
    public final List<String> packers = new ArrayList<>();
    public final List<String> libraries = new ArrayList<>();
    public final List<String> nativeLibs = new ArrayList<>();
    public final List<String> warnings = new ArrayList<>();

    /* --- Juzoor 2.3+ --- */
    /** Full security report (null when the scan is disabled). */
    public SecurityAnalyzer.Report security;
    public int securityScore = -1;
    public int securityFindings = 0;
    public int trackerCount = 0;
    public int secretCount = 0;
    public int javaFileCount = 0;
    public int kotlinFileCount = 0;
    public int javaSkippedCount = 0;
    public File treeFile;

    /* --- Juzoor 2.3: cross-platform runtimes --- */
    /** native / flutter / unity / react_native / xamarin / cocos / godot / cordova. */
    public String framework = AppFramework.NATIVE;
    public String frameworkLabel = "Native Android";
    public String frameworkHint = "";
    public int frameworkAssets = 0;

    /* --- Juzoor 4.3: Flutter/Dart snapshot strings --- */
    public int dartStringCount = 0;
    public int dartLibraryCount = 0;
    public final List<String> dartStrings = new ArrayList<>();

    /* --- Juzoor 4.6: 100% forensic string extraction across all files --- */
    /** Every run emitted by DEX, native, resources.arsc and deep scan. */
    public int allStringTotal = 0;
    /** Runs actually written to disk (must equal allStringTotal for 100%). */
    public int allStringExtracted = 0;
    /** Files passed through the forensic scanner. */
    public int stringFilesScanned = 0;
    /** Files that could not be read; a non-zero value marks extraction incomplete. */
    public int stringScanFailures = 0;
    /** String-pool entries read directly from resources.arsc. */
    public int resourceStringCount = 0;
    /** Strings emitted by the native ELF/PE/Mach-O scanner. */
    public int nativeStringCount = 0;
    /** Assets, unknown binaries and packed payloads covered by the deep scan. */
    public int genericStringCount = 0;

    /** Adds one completed extraction batch (never called for failed files). */
    public void addExtractedStrings(int count) {
        if (count <= 0) return;
        allStringTotal += count;
        allStringExtracted += count;
    }

    /** True when every discovered run was written and no file failed. */
    public boolean allStringsComplete() {
        return stringScanFailures == 0 && allStringExtracted >= allStringTotal;
    }

    /** Percentage shown by the live canvas; 100 only for a complete run. */
    public int allStringPercent() {
        if (!allStringsComplete()) return 0;
        return 100;
    }

    public String summary() {
        return "classes=" + classCount + " res=" + resourceCount + " dex=" + dexCount
                + " so=" + nativeLibCount + " libs=" + libraryCount;
    }

    /** Compact one line security verdict used by the result screen. */
    public String securityLine() {
        if (security == null) return "";
        return security.riskLabel() + " · " + security.total() + " findings · "
                + security.trackers.size() + " trackers";
    }
}
