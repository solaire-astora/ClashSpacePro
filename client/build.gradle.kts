plugins {
    kotlin("android")
    id("com.android.library")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":service"))
    implementation(project(":common"))

    implementation(libs.kotlin.coroutine)
    implementation(libs.androidx.core)
    implementation(libs.kaidl.runtime)
}
