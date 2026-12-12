rootProject.name = "mytop-downloads"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

// The download job's state and numbers (plain JVM).
include(":downloads")

// A small HTTP client for a server that is not GitHub: https only, redirects by hand, bounded answers (plain JVM).
include(":http")
