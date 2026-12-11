import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Release signing uses the same git-ignored keystore.properties as the phone app; without it the
// release build stays unsigned.
val keystoreProperties = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }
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
        versionCode = 3
        versionName = "0.3.0"
    }

    signingConfigs {
        if (keystoreProperties != null) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = true
        }
        release {
            if (keystoreProperties != null) signingConfig = signingConfigs.getByName("release")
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
