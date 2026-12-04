plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.chessvision.lab"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "org.chessvision.human.practice"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-practice"
        val key = providers.gradleProperty("historyPublishableKey").orElse("").get()
        require(key.matches(Regex("[A-Za-z0-9_.-]*")))
        buildConfigField("String", "HISTORY_PUBLISHABLE_KEY", "\"$key\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { jniLibs.useLegacyPackaging = false }
    val custom = providers.environmentVariable("HUMAN_SIGNING_STORE").orNull
    if (!custom.isNullOrBlank()) {
        signingConfigs.getByName("debug").apply {
            storeFile = file(custom)
            storePassword = providers.environmentVariable("HUMAN_SIGNING_STORE_PASSWORD").get()
            keyPassword = providers.environmentVariable("HUMAN_SIGNING_KEY_PASSWORD").get()
            keyAlias = "human_practice"
        }
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("io.github.cvb941:kchesslib:1.0.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("fr.axl-lvy:stockfish-multiplatform-lite:0.1.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
