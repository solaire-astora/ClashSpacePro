rootProject.name = "ClashSpacePro"

// PICO Swan (PICO OS 6) spatial front end.
// core / service / common / hideapi come from ClashMetaForAndroid (GPL-3.0), see README.md.
include(":spatial")
include(":client")
include(":core")
include(":service")
include(":common")
include(":hideapi")

pluginManagement {
    repositories {
        mavenLocal()
        mavenCentral()
        gradlePluginPortal()
    }
}
