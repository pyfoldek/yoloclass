plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}
kotlin { jvmToolchain(21) }
android {
    namespace = "org.pyfold.yoloclass"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "org.pyfold.yoloclass"
        minSdk = 30
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
    }
    val keystore = System.getenv("YOLOCLASS_KEYSTORE")
    if (!keystore.isNullOrEmpty()) {
        signingConfigs {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("YOLOCLASS_KEYSTORE_PASSWORD")
                keyAlias = "yoloclass"
                keyPassword = System.getenv("YOLOCLASS_KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    packaging.resources.excludes += "META-INF/**.version"
    dependenciesInfo { includeInApk = false }
}
dependencies {
    implementation(project(":design"))
    implementation(libs.activity)
    implementation(libs.core)
    implementation(libs.lifecycle)
    implementation(libs.coroutines)
    implementation(libs.webkit)
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("org.json:json:20250517")
}
