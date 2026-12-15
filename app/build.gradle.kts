plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "uz.bellissimo.pdfcraft"
    compileSdk = 36

    defaultConfig {
        applicationId = "pdfcraft.android.free"
        minSdk = 26
        targetSdk = 36
        versionCode = 45
        versionName = "1.0.1"
        // -Pabi=arm64-v8a builds for one processor type, which is what a phone downloads from the store.
        val oneAbi = providers.gradleProperty("abi").orNull
        ndk { abiFilters += oneAbi?.let { listOf(it) } ?: listOf("arm64-v8a", "x86_64") }
        // The app is translated into these; library strings in other languages would only add size.
        resourceConfigurations += listOf("en", "ru", "uz")
    }

    buildTypes {
        debug {
            // Lets a rebuilt debug build sit next to the Play build on one device.
            applicationIdSuffix = ".rebuild"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    androidResources { generateLocaleConfig = false }
    // The language can be chosen inside the app, so every translation must be on the phone: with
    // language splits, Play installs only the phone's own language and Russian or Uzbek chosen
    // in the app would show English.
    bundle { language { enableSplit = false } }
    testOptions { unitTests.isReturnDefaultValues = true }
    lint { warningsAsErrors = false; abortOnError = true }
}

dependencies {
    // Versions match the libraries found in the published 1.0.0 build.
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    // The original drew its own copies of these Material icons; the extended set gives the same
    // shapes, and R8 keeps only the ones used.
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // UniFFI's Kotlin bindings call the Rust engine through JNA.
    implementation("net.java.dev.jna:jna:5.17.0@aar")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // The Android stub of org.json does nothing in JVM unit tests; this is the real one.
    testImplementation("org.json:json:20240303")
}

// The store build must stay within the size of the published app.
// Run as: ./gradlew :app:checkApkSize -Pabi=arm64-v8a
tasks.register("checkApkSize") {
    dependsOn("assembleRelease")
    val oneAbi = providers.gradleProperty("abi")
    val outputs = layout.buildDirectory.dir("outputs/apk/release")
    doLast {
        if (!oneAbi.isPresent) throw GradleException("Pass -Pabi=arm64-v8a: the limit is for what one phone downloads.")
        val apk = outputs.get().asFile.listFiles { file -> file.extension == "apk" }?.maxByOrNull { it.length() }
            ?: throw GradleException("No release APK was built.")
        val megabytes = apk.length() / 1_048_576.0
        println("Release APK (${oneAbi.get()}): ${"%.2f".format(megabytes)} MB, limit 11.00 MB")
        if (megabytes > 11.0) throw GradleException("The release APK is ${"%.2f".format(megabytes)} MB, over the 11 MB limit.")
    }
}
