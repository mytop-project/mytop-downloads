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
