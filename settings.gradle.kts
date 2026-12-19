rootProject.name = "you2"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":androidApp")
include(":desktopApp")
include(":shared")
include(":webApp")

include(":core:data")
include(":core:designsystem")
include(":core:domain")
include(":core:model")
include(":core:storage:common")
include(":core:storage:datastore")
include(":core:storage:js")
include(":core:ui")
include(":resources")

include(":feature:auth")
include(":feature:cloud")
include(":feature:guest")
include(":feature:image-viewer")
include(":feature:memories")
include(":feature:memory-editor")
include(":feature:nfc")
include(":feature:settings")
include(":feature:unpaired")
include(":feature:us")
include(":feature:wish-details")
include(":feature:wish-form")
include(":feature:wishes")
