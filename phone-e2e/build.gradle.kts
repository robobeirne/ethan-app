import java.util.Properties

// Drives the phone app from a process of its own. A test inside the app's process cannot end that
// process; this one can, the way Android ends an app out of sight, and then start it again.
plugins {
    alias(libs.plugins.android.test)
}

fun props(f: File) = Properties().also { p -> f.inputStream().use { p.load(it) } }
val brandDir = rootProject.file("brands")
val brands: List<Pair<String, Properties>> = brandDir.listFiles { f -> f.name.endsWith(".properties") && !f.name.endsWith(".local.properties") }
    .orEmpty().sortedBy { it.name }.map { it.name.removeSuffix(".properties") to props(it) }

android {
    namespace = "app.aurora.phone.e2e"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    targetProjectPath = ":phone"

    defaultConfig {
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The phone app's brands, so each test build drives the matching app: its debug package, as phone/ names it,
    // or its release package when CI passes releasePackage.
    flavorDimensions += "brand"
    productFlavors {
        brands.forEach { (key, p) ->
            create(key) {
                dimension = "brand"
                val release = p.getProperty("phoneApplicationId") ?: (p.getProperty("applicationId") + ".phone")
                val app = "$release.debug"
                testInstrumentationRunnerArguments["appPackage"] = app
                manifestPlaceholders["appPackage"] = app
                manifestPlaceholders["releasePackage"] = release
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The same test driver as phone/src/androidTest.
    sourceSets.getByName("main").kotlin.directories += "../phone/src/sharedTest/kotlin"

    // The tests run in this APK's own process, not in the app's.
    experimentalProperties["android.experimental.self-instrumenting"] = true
}

dependencies {
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.junit)
}
