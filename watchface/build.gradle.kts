plugins {
    alias(libs.plugins.android.application)
}

// Watch Face Format layout plus one small data source for the Flashlight button. The Play Store
// requires watch faces without code; this face is shared as an APK download instead.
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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        disable += "WatchFaceFormatDeclaresHasNoCode"
    }
}

dependencies {
    implementation(libs.androidx.wear.complications.data.source)
}
