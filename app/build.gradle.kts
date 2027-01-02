import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// A brand is one name, icon and update source for the same app. Every brands/<key>.properties
// file becomes a build flavour, so "aurora" gives assembleAuroraRelease, testAuroraDebugUnitTest
// and so on. brands/default names the brand this checkout releases.
class Brand(val key: String, p: Properties) {
    val name: String = p.getProperty("name") ?: error("brands/$key.properties needs name=")
    val mark: String = p.getProperty("mark") ?: name
    val tag: String = p.getProperty("tag").orEmpty()
    val applicationId: String = p.getProperty("applicationId") ?: error("brands/$key.properties needs applicationId=")
    val updateRepo: String = p.getProperty("updateRepo").orEmpty()
    /** The phone and tablet app: its package, and its file in each release, named after the TV file. */
    val phoneApplicationId: String = p.getProperty("phoneApplicationId") ?: "$applicationId.phone"
    val phoneApk: String = p.getProperty("apk").orEmpty().let { if (it.isEmpty()) "" else it.removeSuffix(".apk") + "_phone.apk" }
    /** The code that fetches this brand's newest APK in the Downloader app on a Fire TV, or empty. */
    val downloader: String = p.getProperty("downloader").orEmpty()
}
fun props(f: File) = Properties().also { p -> f.inputStream().use { p.load(it) } }
val brandDir = rootProject.file("brands")
val brands: List<Brand> = brandDir.listFiles { f -> f.name.endsWith(".properties") && !f.name.endsWith(".local.properties") }
    .orEmpty().sortedBy { it.name }.map { Brand(it.name.removeSuffix(".properties"), props(it)) }
check(brands.isNotEmpty()) { "No brand found. Add brands/<key>.properties." }
val defaultBrand: String = brandDir.resolve("default").takeIf { it.exists() }?.readText()?.trim().orEmpty().ifEmpty { brands.first().key }

// A server address built into one brand's release APK, so its people only type their login.
// Read from brands/<key>.local.properties (server=...) or DEFAULT_SERVER_<KEY>, never from git.
// Anyone holding that APK can read the address, so a public brand leaves it empty.
fun builtInServer(key: String): String {
    val f = brandDir.resolve("$key.local.properties")
    val fromFile = if (f.exists()) props(f).getProperty("server") else null
    return (fromFile ?: System.getenv("DEFAULT_SERVER_" + key.uppercase())).orEmpty().trim().trimEnd('/')
}
// A store build (-Pstore=true or STORE_BUILD=1) carries no updater and no right to install packages:
// an app store updates the app itself, and Amazon's policy asks a store app to leave updates to the store.
val storeBuild: Boolean = (findProperty("store") as String?)?.toBoolean() ?: (System.getenv("STORE_BUILD") == "1")
fun quoted(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "app.aurora.tv"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 25 // Fire OS 6 (Android 7.1) and later: every Fire TV Stick and Cube still sold or supported
        targetSdk = 34 // Fire OS 14
        versionCode = 80 + ((findProperty("newerBy") as String?)?.toInt() ?: 0) // newerBy: CI's update test builds the app twice
        versionName = "0.58.0"
        // Every Fire TV is ARM: 32-bit Fire OS, 64-bit only on newer sticks. Leaving out x86 saves about 8 MB.
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") + if (hasProperty("emulator")) listOf("x86", "x86_64") else emptyList() }
    }

    flavorDimensions += "brand"
    productFlavors {
        brands.forEach { b ->
            create(b.key) {
                dimension = "brand"
                isDefault = b.key == defaultBrand
                applicationId = b.applicationId
                manifestPlaceholders["appName"] = b.name
                // Links into the app: <key>://item/<id> and friends.
                manifestPlaceholders["linkScheme"] = b.key
                manifestPlaceholders["phoneApp"] = b.phoneApplicationId
                buildConfigField("String", "PHONE_APP", quoted(b.phoneApplicationId))
                buildConfigField("String", "PHONE_APK", quoted(b.phoneApk))
                buildConfigField("String", "BRAND_NAME", quoted(b.name))
                buildConfigField("String", "BRAND_MARK", quoted(b.mark))
                buildConfigField("String", "BRAND_TAG", quoted(b.tag))
                buildConfigField("String", "BRAND_KEY", quoted(b.key))
                buildConfigField("String", "UPDATE_REPO", quoted(if (storeBuild) "" else b.updateRepo))
                buildConfigField("String", "DOWNLOADER_CODE", quoted(if (storeBuild) "" else b.downloader))
                buildConfigField("String", "BRAND_SERVER", quoted(builtInServer(b.key)))
            }
        }
    }
    // The pictures of the looks and the drawn faces are the phone's own files: one set for every screen.
    sourceSets.getByName("main").assets.directories += "../touch/src/commonMain/composeResources/files/looks"
    sourceSets.getByName("main").assets.directories += "../touch/src/commonMain/composeResources/files/faces"
    // What both Android players do with a stream: read, buffer, wait. The phone app compiles the same files.
    sourceSets.getByName("main").kotlin.directories += "../touch/src/stream/kotlin"
    // The store overlay removes REQUEST_INSTALL_PACKAGES from the merged manifest.
    if (storeBuild) brands.forEach { b -> sourceSets.getByName(b.key).manifest.srcFile("src/store/AndroidManifest.xml") }

    // Release builds are signed with a private key that never enters git. It is read from
    // keystore.properties (local builds) or RELEASE_* environment variables (CI). Without it,
    // release builds come out unsigned rather than signed with a shared key.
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
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            // Debug builds and tests never start on a built-in server.
            buildConfigField("boolean", "USE_BRAND_SERVER", "false")
            // The update test on CI: Android compiles an app ahead of time, and Gradle packs the list for that, only where no debugger may join.
            if (hasProperty("asShipped")) isDebuggable = false
        }
        release {
            buildConfigField("boolean", "USE_BRAND_SERVER", "true")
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
            // A fork starts anew after eight classes: drawn pictures live outside the Java heap and pile up.
            all {
                it.maxParallelForks = (findProperty("testForks") as String?)?.toInt() ?: 2; it.setForkEvery(8)
                // "-PtestPart=1/2" runs one of two halves, so CI has two machines at work. Every class falls into exactly one part,
                // by its name. Of all the simple rules this one splits the time most evenly.
                (findProperty("testPart") as String?)?.split("/")?.map(String::toInt)?.let { (part, of) ->
                    it.exclude { f -> !f.isDirectory && f.path.removeSuffix(".class").substringBefore('$').hashCode().floorDiv(14).mod(of) != part - 1 }
                }
            }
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
    implementation(libs.media3.inspector) // reads the next episode's index before its turn
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.ass.media)
    implementation(libs.media3.ffmpeg)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.coroutines.android)
    implementation(libs.zxing)
    implementation(libs.profileinstaller)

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
