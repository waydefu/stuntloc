// No org.jetbrains.kotlin.android here: AGP 9.0+ compiles Kotlin itself and refuses to apply that plugin
// (https://kotl.in/gradle/agp-built-in-kotlin). The compose plugin is still required.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.stuntloc"
    // 37.2, not 36: the Compose 1.13 stack (material3, foundation, animation, ui) and MapLibre Compose 0.20 all
    // refuse to be compiled against anything below 37 (checkDebugAarMetadata). This only widens the APIs visible at
    // compile time; runtime behaviour is governed by targetSdk, which stays 36.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "dev.stuntloc"
        // minSdk 31 removes three compatibility branches at once: isMock(),
        // addTestProvider(ProviderProperties) and Modifier.blur() all land in API 31. See DESIGN.md.
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing comes from the maintainer's ~/.gradle/gradle.properties: stuntloc.keystore and
    // stuntloc.keystorePassword (stuntloc.keyAlias defaults to "stuntloc", stuntloc.keyPassword to the store password).
    // Without them, as in CI, assembleRelease still builds an unsigned APK.
    val releaseKeystore = providers.gradleProperty("stuntloc.keystore").orNull
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.gradleProperty("stuntloc.keystorePassword").get()
                keyAlias = providers.gradleProperty("stuntloc.keyAlias").getOrElse("stuntloc")
                keyPassword = providers.gradleProperty("stuntloc.keyPassword").orNull ?: storePassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all { it.useJUnitPlatform() }
    }
}

// The font licences ship inside the APK so the technical page can show them in full (OFL 1.1 requires the
// licence to accompany the fonts). One copy, at the repo root, served as assets: assets/OFL-*.txt.
androidComponents {
    onVariants { variant -> variant.sources.assets?.addStaticSourceDirectory("../licenses") }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    // Exactly one MapLibre runtime may be present, and it must match the wrapper version.
    implementation(libs.maplibre.compose)
    implementation(libs.maplibre.compose.runtime.opengl)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}
