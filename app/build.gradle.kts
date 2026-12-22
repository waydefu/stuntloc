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
        versionCode = 2
        versionName = "0.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Release signing comes from the maintainer's ~/.gradle/gradle.properties: stuntloc.keystore and
    // stuntloc.keystorePassword (stuntloc.keyAlias defaults to "stuntloc", stuntloc.keyPassword to the store password),
    // or from the environment, which is how release.yml passes the repository secrets. Without either, as in ci.yml,
    // assembleRelease still builds an unsigned APK. An unset secret reaches the environment as an empty string.
    fun signing(property: String, variable: String) = providers.gradleProperty(property)
        .orElse(providers.environmentVariable(variable)).orNull?.takeIf { it.isNotEmpty() }
    val releaseKeystore = signing("stuntloc.keystore", "STUNTLOC_KEYSTORE")
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = signing("stuntloc.keystorePassword", "STUNTLOC_KEYSTORE_PASSWORD")
                    ?: error("stuntloc.keystore is set but stuntloc.keystorePassword is not")
                keyAlias = signing("stuntloc.keyAlias", "STUNTLOC_KEY_ALIAS") ?: "stuntloc"
                keyPassword = signing("stuntloc.keyPassword", "STUNTLOC_KEY_PASSWORD") ?: storePassword
            }
        }
    }

    buildTypes {
        debug {
            // x86_64 is for the emulator (tools/ci-emulator.sh); no phone has it.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            // MapLibre ships four ABIs of about 8 MB each; one of them makes the APK less than half the size. The cost: the
            // few entry-level Android 12 phones with a 32-bit system cannot install it (README, 需求).
            ndk { abiFilters += "arm64-v8a" }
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
