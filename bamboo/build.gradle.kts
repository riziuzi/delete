import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

// The build for the Play Store: ./gradlew :bamboo:bundleRelease -Pstore=true
// Without the test buttons, and signed with the upload key. That key lies in private/ on this PC and is never committed:
// the key of the other builds is in the public repository, so anybody could sign with it.
val store = providers.gradleProperty("store").orNull == "true"
// The reviewers of Google Play open Bamboo Pro with a code. Only its salted hash is read, from private/ on this PC.
// Any other build, such as the one on GitHub, has an empty text here, and then the page shows no field for a code.
val reviewer = Properties().apply { file("private/reviewer.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
val upload = Properties().apply { file("private/upload.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

android {
    namespace = "com.riziuzi.bamboo"
    compileSdk = 36

    defaultConfig {
        // Its own app id while it is being built, so the working Utho app on the phone is not replaced.
        applicationId = "com.riziuzi.bamboo"
        minSdk = 27
        targetSdk = 36
        versionCode = 100 + runNumber
        versionName = if (store) "1.0" else "0.1.$runNumber"
        resValue("bool", "store_build", store.toString())
        resValue("string", "reviewer", if (reviewer.isEmpty()) "" else "${reviewer.getProperty("salt")}:${reviewer.getProperty("hash")}")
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
        if (upload.isNotEmpty()) create("upload") {
            storeFile = file("private/upload.p12")
            storePassword = upload.getProperty("password")
            keyAlias = "upload"
            keyPassword = upload.getProperty("password")
            storeType = "PKCS12"
        }
    }

    // The sounds and the film with them are licensed for the app only, so they are not in the public repository
    // (see web/sfx.py). A build on a PC that has the folder private/ gets them; any other build is silent.
    sourceSets {
        getByName("debug").assets.srcDir("private/assets")
        getByName("release").assets.srcDir("private/assets")
        // Kuro counts single videos only with the Accessibility service, and an app with it cannot be installed from the
        // browser in India (Play Protect). So it is a build of its own: ./gradlew ... -Pvideos=true
        if (providers.gradleProperty("videos").orNull == "true") {
            getByName("debug").manifest.srcFile("src/videos/AndroidManifest.xml")
            getByName("release").manifest.srcFile("src/videos/AndroidManifest.xml")
        }
        // Kuro comes by himself when a video app is opened (phone/KuroWatch.kt). If Google refuses that, this leaves it out in one step.
        val kuro = providers.gradleProperty("kuro").orNull != "false"
        if (!kuro) listOf("debug", "release").forEach { getByName(it).manifest.srcFile("src/nokuro/AndroidManifest.xml") }
        if (store) getByName("release").manifest.srcFile(if (kuro) "src/store/AndroidManifest.xml" else "src/store-nokuro/AndroidManifest.xml")
    }

    // Left out for now (27 December): the film. The files stay where they are.
    androidResources {
        ignoreAssetsPatterns += listOf("!film", "!playfilm.js")
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("sideload")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (store && upload.isNotEmpty()) "upload" else "sideload")
        }
    }

    splits {
        abi {
            // Google Play splits the bundle by itself, also for phones with 32 bits.
            isEnable = !store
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

    // Bamboo Pro is paid through Google Play (version 8 is allowed until 31 August 2027, 9 is the current one).
    implementation("com.android.billingclient:billing:9.2.1")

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
