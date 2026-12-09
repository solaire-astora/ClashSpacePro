plugins {
    kotlin("android")
    id("com.android.library")
    id("kotlinx-serialization")
}

// The Go core is prebuilt by build-libclash.sh and kept in the repository:
// src/main/jniLibs/arm64-v8a/libclash.so (packaged as is), src/main/cpp/libclash.h and
// src/main/cpp/version.h. The PICO Vibe Lab cloud build runs Gradle only, without Go or git,
// so this module only compiles the JNI bridge (src/main/cpp) against the prebuilt library.
android {
    defaultConfig {
        // The version the core reports (mihomo version string, and the User-Agent
        // "ClashMetaForAndroid/<version>" of subscription downloads, which subscription servers
        // use to pick the config format). It is the ClashMetaForAndroid release this core comes
        // from, not the app's own versionName.
        buildConfigField("String", "CMFA_VERSION", "\"2.11.37\"")
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }
}

dependencies {
    implementation(project(":common"))

    implementation(libs.androidx.core)
    implementation(libs.kotlin.coroutine)
    implementation(libs.kotlin.serialization.json)
}
