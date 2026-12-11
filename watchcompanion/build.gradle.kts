plugins {
    alias(libs.plugins.android.application)
}

// Data sources for the Lumifold Flow watch face buttons. The face package cannot hold code, so the
// buttons that need one live in this small app.
android {
    namespace = "com.lumifold.watchcompanion"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lumifold.watchcompanion"
        minSdk = 36
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.wear.complications.data.source)
}
