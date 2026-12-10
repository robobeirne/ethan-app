import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.ethan.tv"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.ethan.tv"
        minSdk = 25 // Fire OS 6 (Android 7.1) and later: every Fire TV Stick and Cube still sold or supported
        targetSdk = 34 // Fire OS 14
        versionCode = 38
        versionName = "0.30.0"
        // Every Fire TV is ARM: 32-bit Fire OS, 64-bit only on newer sticks. Leaving out x86 saves about 8 MB.
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }

    // Release builds are signed with a private key that never enters git. It is read from
    // keystore.properties (local builds) or ETHAN_* environment variables (CI). Without it,
    // release builds come out unsigned rather than signed with a shared key.
    val releaseKey: Map<String, String>? = run {
        val f = rootProject.file("keystore.properties").takeIf { it.exists() }
            ?: System.getenv("ETHAN_KEYSTORE_PROPERTIES")?.let { file(it) }?.takeIf { it.exists() }
        if (f != null) {
            val props = Properties()
            f.inputStream().use { stream -> props.load(stream) }
            props.stringPropertyNames().associateWith { name -> props.getProperty(name) }
        } else System.getenv("ETHAN_KEYSTORE")?.let { path ->
            mapOf(
                "storeFile" to path,
                "storePassword" to System.getenv("ETHAN_KEYSTORE_PASSWORD").orEmpty(),
                "keyAlias" to (System.getenv("ETHAN_KEY_ALIAS") ?: "ethan"),
                "keyPassword" to System.getenv("ETHAN_KEY_PASSWORD").orEmpty(),
            )
        }
    }
    signingConfigs {
        if (releaseKey != null) create("release") {
            storeFile = file(releaseKey.getValue("storeFile"))
            storePassword = releaseKey.getValue("storePassword")
            keyAlias = releaseKey.getValue("keyAlias")
            keyPassword = releaseKey.getValue("keyPassword")
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    // The family's Silo address, built into release APKs so people only type their login.
    // Read from family.properties (server=...) or ETHAN_DEFAULT_SERVER, never from git.
    val familyServer: String = run {
        val f = rootProject.file("family.properties")
        val fromFile = if (f.exists()) Properties().also { p -> f.inputStream().use { p.load(it) } }.getProperty("server") else null
        (fromFile ?: System.getenv("ETHAN_DEFAULT_SERVER")).orEmpty().trim().trimEnd('/')
    }

    buildTypes {
        debug {
            buildConfigField("String", "DEFAULT_SERVER", "\"\"")
        }
        release {
            buildConfigField("String", "DEFAULT_SERVER", "\"" + familyServer + "\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time on Fire OS 6 (API 25) needs the desugared library.
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // The screen tests wait on a real clock more than they compute, so two classes side by side
            // take close to half the time. Each fork is its own JVM: no test shares state with another class.
            all { it.maxParallelForks = 2 }
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":silo"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.ass.media)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.zxing)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.coroutines.test)
}
