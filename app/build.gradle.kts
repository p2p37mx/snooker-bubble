plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.alwan.accessbubble"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.alwan.accessbubble"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    // مفتاح توقيع ثابت: حتى التحديثات تنزل فوق القديم بدون حذف (والصلاحية تبقى)
    signingConfigs {
        getByName("debug") {
            storeFile = file("fixed.keystore")
            storePassword = "android"
            keyAlias = "key"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
}
