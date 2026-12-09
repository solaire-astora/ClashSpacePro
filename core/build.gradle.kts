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
