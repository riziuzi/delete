plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.riziuzi.bamboo"
    compileSdk = 36

    defaultConfig {
        // Its own app id while it is being built, so the working Utho app on the phone is not replaced.
        applicationId = "com.riziuzi.bamboo"
        minSdk = 27
        targetSdk = 36
        versionCode = 100 + runNumber
        versionName = "0.1.$runNumber"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Same fixed key as Utho, so every Bamboo build installs over the previous one.
    signingConfigs {
        create("sideload") {
            storeFile = rootProject.file("keystore/utho.p12")
            storePassword = "utho-sideload"
            keyAlias = "utho"
            keyPassword = "utho-sideload"
            storeType = "PKCS12"
        }
    }

    // The sounds and the film with them are licensed for the app only, so they are not in the public repository
    // (see web/sfx.py). A build on a PC that has the folder private/ gets them; any other build is silent.
    sourceSets {
        getByName("debug").assets.srcDir("private/assets")
        getByName("release").assets.srcDir("private/assets")
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("sideload")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("sideload")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // The *Frames tests only render PNGs for design review (PLANT_FRAMES=<dir>). Without it they'd still boot
        // Robolectric, whose runtime download from Maven is what makes CI flaky, so leave them out.
        unitTests.all {
            if (System.getenv("PLANT_FRAMES").isNullOrBlank()) it.exclude("**/*Frames*")
            // The *TouchTest gesture tests boot Robolectric too: they run on this PC, not on CI, for the same reason.
            // So do AlarmKillTest (the alarm coming back after the phone kills Bamboo) and AppIconTest (logo 2 with Woven).
            if (System.getenv("CI") == "true") it.exclude("**/*TouchTest*", "**/*KillTest*", "**/AppIconTest*")
        }
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    // The new screens are pages inside the app (src/main/assets/web), shown by the phone's web view.
    implementation("androidx.webkit:webkit:1.12.1")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Phone database (the main copy of the student's data).
    val room = "2.8.5"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")

    // Camera push-up gate: the pose model runs on the phone (bundled, works offline).
    val camerax = "1.4.1"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    // The desk check looks for a face (the model ships inside the app, so it works offline from the first check).
    implementation("com.google.mlkit:face-detection:16.1.7")

    // On-device speech to text for the 30-minute check-ins (same engine set as Utho).
    implementation("com.google.mlkit:genai-speech-recognition:1.0.0-alpha2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    testImplementation("junit:junit:4.13.2")
    // Renders Compose to PNG on the PC (Robolectric native graphics), for checking animations frame by frame.
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    // The version the Compose test library brings cannot tap on Android 16 and newer.
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
