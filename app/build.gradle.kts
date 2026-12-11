plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cockronetwork.baantheme"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cockronetwork.baantheme"
        minSdk = 26
        targetSdk = 35
        versionCode = 20
        versionName = "1.12.0"
        // AdMob App ID — ตอนนี้เป็นรหัสทดสอบของ Google, เปลี่ยนเป็นของจริงตอนขึ้น Play Store
        manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
    }

    // Use the same versioned catalog offline and online, without duplicating source images.
    sourceSets.getByName("main").assets.srcDir(rootProject.file("content"))

    signingConfigs {
        // the same debug key on every build (GitHub Actions makes a new one each run otherwise,
        // and a phone refuses to update an app signed with a different key)
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // ถ้าตั้ง secret ไว้ใน GitHub (KEYSTORE_BASE64 ฯลฯ) จะเซ็น release ให้อัตโนมัติ
        val ksFile = rootProject.file("release.keystore")
        if (ksFile.exists()) {
            create("release") {
                storeFile = ksFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
            it.maxHeapSize = "2g"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("com.google.android.gms:play-services-ads:23.6.0")

    // only for rendering screenshots of the screens on a computer (tools/screens)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
