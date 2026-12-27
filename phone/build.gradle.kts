import java.util.Properties

// The Android phone and tablet app. Its screens live in touch/, shared with the iPhone app;
// this module adds what only Android has: the session store, the network stack and the player.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

// The same brands as the Fire TV app (brands/<key>.properties), each a build flavour.
// A phone app gets its own package, so it installs beside the TV app on any device.
class Brand(val key: String, p: Properties) {
    val name: String = p.getProperty("name") ?: error("brands/$key.properties needs name=")
    val applicationId: String = p.getProperty("phoneApplicationId")
        ?: ((p.getProperty("applicationId") ?: error("brands/$key.properties needs applicationId=")) + ".phone")
}
fun props(f: File) = Properties().also { p -> f.inputStream().use { p.load(it) } }
val brandDir = rootProject.file("brands")
val brands: List<Brand> = brandDir.listFiles { f -> f.name.endsWith(".properties") && !f.name.endsWith(".local.properties") }
    .orEmpty().sortedBy { it.name }.map { Brand(it.name.removeSuffix(".properties"), props(it)) }
val defaultBrand: String = brandDir.resolve("default").takeIf { it.exists() }?.readText()?.trim().orEmpty().ifEmpty { brands.first().key }

// A server address built into one brand's release APK, read from brands/<key>.local.properties
// (server=...) or DEFAULT_SERVER_<KEY>, never from git. A public brand leaves it empty.
fun builtInServer(key: String): String {
    val f = brandDir.resolve("$key.local.properties")
    val fromFile = if (f.exists()) props(f).getProperty("server") else null
    return (fromFile ?: System.getenv("DEFAULT_SERVER_" + key.uppercase())).orEmpty().trim().trimEnd('/')
}
// The phone app carries the Fire TV app's version, so every release upgrades phones and tablets too.
// app/build.gradle.kts stays the one place a version is set: the release workflow reads it there.
val tvGradle = rootProject.file("app/build.gradle.kts").readText()
val sharedVersionCode: Int = Regex("""versionCode = (\d+)""").find(tvGradle)?.groupValues?.get(1)?.toInt()
    ?: error("app/build.gradle.kts has no versionCode")
val sharedVersionName: String = Regex("""versionName = "([^"]+)"""").find(tvGradle)?.groupValues?.get(1)
    ?: error("app/build.gradle.kts has no versionName")

fun quoted(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "app.aurora.phone"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 26 // Android 8: Media3's FFmpeg sound and the shared screens both need it
        targetSdk = 36
        versionCode = sharedVersionCode
        versionName = sharedVersionName
        // The emulator tests on CI: the player against tools/fake-silo/server.py. Each test runs in its
        // own process with the app's data cleared first, so every one starts at sign-in.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    flavorDimensions += "brand"
    productFlavors {
        brands.forEach { b ->
            create(b.key) {
                dimension = "brand"
                isDefault = b.key == defaultBrand
                applicationId = b.applicationId
                manifestPlaceholders["appName"] = b.name
                buildConfigField("String", "BRAND_NAME", quoted(b.name))
                buildConfigField("String", "BRAND_KEY", quoted(b.key))
                buildConfigField("String", "BRAND_SERVER", quoted(builtInServer(b.key)))
            }
        }
    }

    // Signed with the same private key as the TV app, read the same way. Never from git.
    val releaseKey: Map<String, String>? = run {
        val f = rootProject.file("keystore.properties").takeIf { it.exists() }
            ?: System.getenv("RELEASE_KEYSTORE_PROPERTIES")?.let { file(it) }?.takeIf { it.exists() }
        if (f != null) {
            val p = props(f)
            p.stringPropertyNames().associateWith { name -> p.getProperty(name) }
        } else System.getenv("RELEASE_KEYSTORE")?.let { path ->
            mapOf(
                "storeFile" to path,
                "storePassword" to System.getenv("RELEASE_KEYSTORE_PASSWORD").orEmpty(),
                "keyAlias" to System.getenv("RELEASE_KEY_ALIAS").orEmpty(),
                "keyPassword" to System.getenv("RELEASE_KEY_PASSWORD").orEmpty(),
            )
        }
    }
    signingConfigs {
        if (releaseKey != null) create("release") {
            storeFile = file(releaseKey.getValue("storeFile"))
            storePassword = releaseKey.getValue("storePassword")
            keyAlias = releaseKey.getValue("keyAlias")
            keyPassword = releaseKey.getValue("keyPassword")
        }
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "USE_BRAND_SERVER", "false")
            applicationIdSuffix = ".debug"
        }
        release {
            buildConfigField("boolean", "USE_BRAND_SERVER", "true")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // CI's emulator check runs the shrunk release build signed with the debug key
            // (-PreleaseWithDebugKey). The release workflow never sets it, so a release without
            // the real key stays unsigned and the workflow fails.
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug").takeIf { providers.gradleProperty("releaseWithDebugKey").isPresent }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The test driver, shared with phone-e2e, which drives this app from a process of its own.
    // What both Android players do with a stream: read, buffer, wait. The TV app compiles the same files.
    sourceSets.getByName("main").kotlin.directories += "../touch/src/stream/kotlin"
    sourceSets.getByName("androidTest").kotlin.directories += "src/sharedTest/kotlin"

    testOptions {
        unitTests { isIncludeAndroidResources = true }
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
}

dependencies {
    implementation(project(":touch"))
    implementation(project(":silo"))
    implementation(libs.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.inspector) // checks that a finished download opens
    implementation(libs.media3.ffmpeg)
    implementation(libs.coil.okhttp)
    implementation(libs.coroutines.android)
    // Downloads on Android 8 to 13. Newer phones have a job of their own for a transfer the viewer asked for.
    implementation(libs.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.compose.ui.test.junit4.accessibility)
}
