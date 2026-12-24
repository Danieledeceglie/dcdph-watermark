plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "it.dd.watermark"
    compileSdk = 35

    defaultConfig {
        applicationId = "it.dd.watermark"
        minSdk = 29
        targetSdk = 35
        versionCode = 48
        buildConfigField("String", "UPDATE_REPO", "\"Danieledeceglie/dcdph-watermark\"")
        versionName = "1.23.0"
    }

    // Firma: il keystore nel repository è cifrato; la password arriva solo dal Secret GitHub DCD_KEYSTORE_PASSWORD.
    // Senza password (build locali) l'APK release viene firmato con la chiave di debug e non può aggiornare quello ufficiale.
    val ksPass: String? = System.getenv("DCD_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (ksPass != null) create("dcd") {
            storeFile = rootProject.file("signing/dcd-watermark.p12")
            storeType = "PKCS12"
            storePassword = ksPass
            keyAlias = "dcd"
            keyPassword = ksPass
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (ksPass != null) signingConfigs.getByName("dcd") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("roborazzi.test.record", "true")
                // Gli screenshot girano nel job dedicato: qui niente download di Robolectric che a volte fallisce.
                if (System.getenv("SKIP_SCREENSHOTS") == "1") it.exclude("**/ScreenshotTest*")
            }
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // Screenshot delle schermate (CI): Robolectric + Roborazzi
    testImplementation(composeBom)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
