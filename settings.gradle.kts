pluginManagement {
    repositories {
        // Keep Kotlin, Compose Desktop and ordinary Maven dependencies away
        // from Google Maven. AndroidX is not exclusive: JVM/desktop variants
        // can still resolve from Maven Central.
        google {
            content {
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("androidx(\\..*)?")
                includeGroupByRegex("com\\.google\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.testing\\.platform(\\..*)?")
                includeGroup("com.google.prefab")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Keep Kotlin, Compose Desktop and ordinary Maven dependencies away
        // from Google Maven. AndroidX is not exclusive: JVM/desktop variants
        // can still resolve from Maven Central.
        google {
            content {
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("androidx(\\..*)?")
                includeGroupByRegex("com\\.google\\.android(\\..*)?")
                includeGroupByRegex("com\\.google\\.testing\\.platform(\\..*)?")
                includeGroup("com.google.prefab")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "properpcloud"

include(":app")
include(":core-model")
include(":metadata-online")
include(":metadata-tags")
include(":source-pcloud")
include(":source-server")
include(":source-webdav")
include(":desktop-app")
include(":server")
