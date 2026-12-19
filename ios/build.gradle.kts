// The iPhone and iPad app's Kotlin half: the shared touch screens, the URLSession client, the
// session store, the device readings and the player over AVKit. It builds one static framework,
// TouchKit, which the small Swift app in ios/app/ shows as its only screen.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "TouchKit"
            isStatic = true
        }
    }
    sourceSets {
        iosMain.dependencies {
            implementation(project(":touch"))
            implementation(libs.coil.ktor)
            implementation(libs.ktor.darwin)
        }
    }
}
