plugins {
    alias(libs.plugins.android.application)
}

// A Watch Face Format package is resources only. AGP's built-in Kotlin adds the standard library to
// every module, and the R classes are compiled to dex; excluding the one and shrinking away the other
// keeps code out of the APK.
android {
    namespace = "com.lumifold.watchface"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lumifold.watchface"
        minSdk = 36 // Watch Face Format version 4 needs Wear OS 6
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            isMinifyEnabled = true
        }
        release {
            isMinifyEnabled = true
        }
    }
}

configurations.matching { it.name.endsWith("RuntimeClasspath") }.configureEach {
    exclude(group = "org.jetbrains.kotlin", module = "kotlin-stdlib")
}
