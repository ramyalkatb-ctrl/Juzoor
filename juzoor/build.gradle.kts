import java.io.FileInputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
}

// The Juzoor sources live in a flat Android layout (src/, res/) so the
// standalone build.sh keeps working on machines without Gradle.  The module
// simply points AGP at those directories.
val releaseProps = Properties()
val releasePropsFile = rootProject.file("release.properties")
val hasReleaseProps = releasePropsFile.exists() && run {
    FileInputStream(releasePropsFile).use { releaseProps.load(it) }
    listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { releaseProps[it] != null }
}
// 5.2.0 - derive the signing fingerprint from the keystore itself so it can
// never drift from the key that actually signs the APK. auto-sign.sh also
// writes certSha256 to release.properties; that value remains the fallback for
// read-only or unusual keystores. The result is compiled into BuildConfig so
// SecurityGuard accepts exactly the certificate that signed this build.
fun signingCertificateSha256(props: Properties): String {
    val storePath = (props["storeFile"] as? String)?.trim().orEmpty()
    val storePassword = (props["storePassword"] as? String)?.trim().orEmpty()
    val keyAlias = (props["keyAlias"] as? String)?.trim().orEmpty()
    if (storePath.isEmpty() || storePassword.isEmpty() || keyAlias.isEmpty()) return ""
    val storeFile = rootProject.file(storePath)
    if (!storeFile.isFile) return ""
    return try {
        val store = KeyStore.getInstance(storeFile, storePassword.toCharArray())
        val certificate = store.getCertificate(keyAlias) ?: return ""
        MessageDigest.getInstance("SHA-256")
            .digest(certificate.encoded)
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
    } catch (exception: Exception) {
        logger.warn("Could not read the signing certificate from $storeFile: ${exception.message}")
        ""
    }
}

val releaseCertSha256 = signingCertificateSha256(releaseProps).ifEmpty {
    (releaseProps["certSha256"] as? String)?.trim().orEmpty()
}

android {
    namespace = "com.ramyelbanna.juzoor"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ramyelbanna.juzoor"
        minSdk = 26
        targetSdk = 34
        versionCode = 30
        versionName = "5.7.0"
        buildConfigField("String", "SIGNING_CERT_SHA256",
                "\"${releaseCertSha256.replace("\\", "\\\\").replace("\"", "\\\"")}\"")
    }

    signingConfigs {
        if (hasReleaseProps) {
            create("release") {
                storeFile = rootProject.file(releaseProps["storeFile"] as String)
                storePassword = releaseProps["storePassword"] as String
                keyAlias = releaseProps["keyAlias"] as String
                keyPassword = releaseProps["keyPassword"] as String
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseProps) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        // SecurityGuard reads BuildConfig.DEBUG to bypass pinning only in the
        // debug build; AGP 8 disables BuildConfig generation by default.
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("AndroidManifest.xml")
            java.srcDirs("src")
            res.srcDirs("res")
            assets.srcDirs("assets")
        }
        getByName("test") {
            java.srcDirs("test")
            resources.srcDirs("test/resources")
        }
    }

    lint {
        // The UI is generated programmatically; several intentional platform
        // APIs (MANAGE_EXTERNAL_STORAGE, legacy storage) are part of the spec.
        checkReleaseBuilds = false
        abortOnError = false
    }
}

configurations.all {
    // AndroidX core brings the standalone listenablefuture artifact, while
    // libs/guava-31.1-android.jar already contains the same class.
    exclude(group = "com.google.guava", module = "listenablefuture")

    // Kotlin 1.8+ merged the jdk7/jdk8 extensions into kotlin-stdlib.  Older
    // transitive artifacts (1.6.x) still ship those classes, which makes
    // checkDuplicateClasses fail.  Aligning them to the stdlib version turns
    // them into the empty shims they are meant to be.
    resolutionStrategy {
        force("org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.8.22")
        force("org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.8.22")
    }
}

dependencies {
    // The live decompilation feed uses one bounded RecyclerView so thousands
    // of file/log events never become thousands of live views.
    implementation(libs.androidx.recyclerview)

    // AppCompat is required for AppCompatDelegate.setApplicationLocales(),
    // the per-app language API used by the Settings screen.  It also gives us
    // the AppLocalesMetadataHolderService that persists the choice on API 26-32.
    implementation(libs.androidx.appcompat)

    // Material 3 (Material You) components: MaterialCardView, MaterialButton,
    // MaterialSwitch and the Material3 theme used by Theme.Juzoor.
    implementation(libs.material)

    // ViewModel + LiveData back the MVVM layer that keeps every engine call
    // off the main thread (Java, no Kotlin toolchain required).
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.8.7")
    implementation("androidx.lifecycle:lifecycle-livedata:2.8.7")

    // Bundled jars: the lite Android apksig signer, the offline Jadx
    // decompiler and its DEX/smali runtime dependencies.  Keeping them in
    // libs/ also lets the standalone build.sh use the exact same versions.
    implementation(fileTree("libs") { include("*.jar") })

    testImplementation(libs.junit)
}
