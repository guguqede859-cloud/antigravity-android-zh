plugins {
    id("com.android.application")
}

android {
    namespace = "com.antigravity.zh"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.antigravity.zh"
        minSdk = 29
        targetSdk = 35
        versionCode = 100
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            val keystoreFile = rootProject.file("keystore/antigravity-zh.jks")
            if (keystoreFile.exists()) {
                val storePass = System.getenv("KEYSTORE_PASS") ?: "antigravity-zh-release"
                storeFile = keystoreFile
                storePassword = storePass
                keyAlias = System.getenv("KEY_ALIAS") ?: "antigravity-zh"
                keyPassword = System.getenv("KEY_PASS") ?: storePass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val releaseSigning = signingConfigs.findByName("release")
            if (releaseSigning?.storeFile != null) {
                signingConfig = releaseSigning
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    // Compile-only Xposed API 82 (never packaged into DEX; local ./build.sh uses xposed-stubs/)
    compileOnly("de.robv.android.xposed:api:82")
}
