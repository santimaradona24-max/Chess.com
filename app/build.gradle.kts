plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.chessvision.lab"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "org.chessvision.diagnostics"
        minSdk = 26
        targetSdk = 36
        versionCode = 17
        versionName = "9.0.0-stockfish19"
    }

    // An externally provisioned keystore keeps future APK updates compatible.
    // Do not commit signing material to this repository.
    val stableStore = System.getenv("CV_SIGNING_STORE")
    if (!stableStore.isNullOrBlank()) {
        signingConfigs.getByName("debug").apply {
            storeFile = file(stableStore)
            storePassword = System.getenv("CV_SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("CV_SIGNING_ALIAS")
            keyPassword = System.getenv("CV_SIGNING_KEY_PASSWORD")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }


    ndk {
        // Stockfish 19 is supplied as the official Android ARM64 universal executable.
        abiFilters += "arm64-v8a"
    }

    packaging {
        // Extract the packaged UCI executable so Android can launch it as a child process.
        jniLibs.useLegacyPackaging = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("io.github.cvb941:kchesslib:1.0.5")
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.webkit:webkit:1.17.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
