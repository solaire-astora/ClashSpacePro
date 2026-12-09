rootProject.name = "JunctionXR"

// PICO Swan (PICO OS 6) spatial front end.
// core / service / common come from ClashMetaForAndroid (GPL-3.0), see README.md.
include(":spatial")
include(":client")
include(":core")
include(":service")
include(":common")

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}
