import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.gms.google-services")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val defaultFeedbackEndpoint = "https://script.google.com/macros/s/AKfycbzOO8j82axQMh24WcSauiKDI-YH95MHINgC4N6eh3j2zwm6iv3pNcNnWFESlX7Zfuh3cQ/exec"
val feedbackEndpointUrl = (localProps.getProperty("FEEDBACK_ENDPOINT_URL") ?: defaultFeedbackEndpoint)
    .trim()
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
val feedbackAppKey = (localProps.getProperty("FEEDBACK_APP_KEY") ?: "")
    .trim()
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")

val releaseStoreFilePath = (System.getenv("MEDFAMILY_RELEASE_STORE_FILE")
    ?: localProps.getProperty("MEDFAMILY_RELEASE_STORE_FILE")
    ?: "").trim()
val releaseStorePassword = (System.getenv("MEDFAMILY_RELEASE_STORE_PASSWORD")
    ?: localProps.getProperty("MEDFAMILY_RELEASE_STORE_PASSWORD")
    ?: "").trim()
val releaseKeyAlias = (System.getenv("MEDFAMILY_RELEASE_KEY_ALIAS")
    ?: localProps.getProperty("MEDFAMILY_RELEASE_KEY_ALIAS")
    ?: "").trim()
val releaseKeyPassword = (System.getenv("MEDFAMILY_RELEASE_KEY_PASSWORD")
    ?: localProps.getProperty("MEDFAMILY_RELEASE_KEY_PASSWORD")
    ?: "").trim()
val releaseStoreFile = releaseStoreFilePath.takeIf { it.isNotEmpty() }?.let { file(it) }
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStoreFile.exists() &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()

android {
    namespace = "com.feliz.medfamilia"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.feliz.medfamilia"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "FEEDBACK_ENDPOINT_URL", "\"$feedbackEndpointUrl\"")
        buildConfigField("String", "FEEDBACK_APP_KEY", "\"$feedbackAppKey\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
}

kotlin {
    jvmToolchain(11)
}

tasks.withType<org.gradle.api.tasks.compile.JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation("com.google.android.gms:play-services-auth:21.0.0")
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation(platform("com.google.firebase:firebase-bom:32.7.0"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
    implementation("com.google.firebase:firebase-messaging-ktx")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    val media3Version = "1.6.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("com.nulab-inc:zxcvbn:1.9.0")
    implementation("androidx.emoji2:emoji2-emojipicker:1.6.0")
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}