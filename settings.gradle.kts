pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "w800-companion"

// Android companion app (Kotlin) for the smartphone.
// include(":app") -- enabled once the Android module exists
// J2ME MIDlet for the Sony Ericsson W800i (CLDC 1.1 / MIDP 2.0 / JSR-82).
include(":midlet")
