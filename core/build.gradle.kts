plugins {
    alias(libs.plugins.kotlin.jvm)
}

// No Android dependency anywhere in this module. If an `android.*` import ever appears here, the module has lost
// the one property it exists for: being testable on a JVM without the Android SDK.
kotlin {
    jvmToolchain(21)
}

dependencies {
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
