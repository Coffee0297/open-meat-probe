plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "io.github.coffee0297.openmeatprobe"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.coffee0297.openmeatprobe"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.1.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing comes from the environment (CI, or a local run with the key); without it the release
    // build is simply left unsigned so local and pull request builds still work.
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE_FILE")
    signingConfigs {
        if (!releaseKeystore.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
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
    lint {
        error += "MissingTranslation"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    jvmToolchain(17)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // screenshot harness (docs/DESIGN.md, "Screenshots"): Robolectric native graphics + Roborazzi
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // room-testing's schema reader needs a serialization runtime as new as the one it was built with; the
    // androidTest classpath is aligned to the debug runtime classpath, so raising it here fixes both
    debugImplementation(libs.kotlinx.serialization.json)
}

// ./gradlew :app:screenshots renders every scene of ScreenshotsTest into <repo>/shots-out; the normal test run skips it.
val screenshotsRequested = gradle.startParameter.taskNames.any { it == "screenshots" || it.endsWith(":screenshots") }
tasks.withType<Test>().configureEach {
    if (screenshotsRequested) {
        filter.includeTestsMatching("*ScreenshotsTest")
        systemProperty("omp.shots.out", rootProject.layout.projectDirectory.dir("shots-out").asFile.absolutePath)
        systemProperty("roborazzi.test.record", "true")
        outputs.upToDateWhen { false }
        testLogging { showStandardStreams = true }
        maxHeapSize = "3g"
    } else {
        filter.excludeTestsMatching("*ScreenshotsTest")
    }
}
tasks.register("screenshots") {
    group = "verification"
    description = "Renders every screen into shots-out/ (Robolectric native graphics) and builds the contact sheets"
    dependsOn("testDebugUnitTest")
}
