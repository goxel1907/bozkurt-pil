plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.goxel.bozkurtpil"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.goxel.bozkurtpil"
        minSdk = 26
        targetSdk = 35
        // Codemagic derlemeleri elden verilen APK'lardan her zaman yeni sayılsın.
        versionCode = System.getenv("PROJECT_BUILD_NUMBER")?.toInt()?.plus(100) ?: 2
        versionName = "1.0.$versionCode"
    }

    // Sabit anahtar: her Codemagic derlemesi ayni imzayi tasir, guncelleme eskisinin
    // ustune kurulur. Yalniz kisisel kurulum icindir; Play Store'da kullanmayin.
    signingConfigs {
        create("kisisel") {
            storeFile = file("kisisel.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug { signingConfig = signingConfigs.getByName("kisisel") }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("kisisel")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += "webp" }
}

dependencies { testImplementation("junit:junit:4.13.2") }
