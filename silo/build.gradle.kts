plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

// The shared core: the Silo client and every rule built on it. Plain Kotlin in commonMain,
// so the Fire TV app, the phone and tablet app and the iOS app run the same code.
// OkHttp lives in jvmMain only, behind the SiloTransport interface.
kotlin {
    jvmToolchain(21)
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.serialization.json)
            api(libs.coroutines.core)
            api(libs.kotlinx.datetime)
            api(libs.kotlinx.io)
        }
        jvmMain.dependencies {
            api(libs.okhttp)
        }
        jvmTest.dependencies {
            implementation(libs.junit)
            implementation(libs.okhttp.mockwebserver)
            implementation(libs.coroutines.test)
        }
    }
}
