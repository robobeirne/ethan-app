// The touch screens: phones and tablets on Android now, iPhone and iPad later. One set of
// Compose Multiplatform screens over the shared Silo client in silo/. The host app hands in
// the client, the session store and the player, which are the only parts that differ.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    android {
        namespace = "app.aurora.touch"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        // commonTest runs on the build machine's JVM through this host test.
        withHostTest {
            isIncludeAndroidResources = true
        }
        androidResources { enable = true }
    }
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(project(":silo"))
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.material3)
            api(libs.cmp.icons)
            api(libs.cmp.icons.extended)
            api(libs.cmp.resources)
            api(libs.coil.compose)
        }
        androidMain.dependencies {
            implementation(libs.activity.compose)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Fonts and other shared files live in src/commonMain/composeResources and reach code as Res.*.
compose.resources {
    publicResClass = true
    packageOfResClass = "app.aurora.touch.res"
    generateResClass = always
}
