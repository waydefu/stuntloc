pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "stuntloc"

// core is a plain Kotlin/JVM module on purpose: its tests run without the Android SDK, which is what makes the
// "pure logic is testable" split in DESIGN.md §3 real rather than aspirational.
include(":core")
include(":app")
