@file:Suppress("UNUSED_VARIABLE")

import com.android.build.gradle.BaseExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile
import java.util.*

// Build requirements of the PICO Vibe Lab cloud packager (see README.md, "Vibe Lab"):
// public Maven repositories only, JDK 17 targets, NDK 27.2, a single release APK, and no
// tools other than Gradle during the build (the Go core is prebuilt, see core/prebuilt.sh).

buildscript {
    repositories {
        mavenCentral()
        google()
    }
    dependencies {
        classpath(libs.build.android)
        classpath(libs.build.kotlin.common)
        classpath(libs.build.kotlin.serialization)
        classpath(libs.build.kotlin.compose)
        classpath(libs.build.ksp)
    }
}

subprojects {
    repositories {
        // kaidl is not published to Maven Central; its artifacts are kept in this repository.
        exclusiveContent {
            forRepository {
                maven(rootProject.file("third_party/maven"))
            }
            filter {
                includeGroup("com.github.kr328.kaidl")
            }
        }
        mavenCentral()
        google()
        // Public PICO Spatial SDK repository (see PICO Spatial SDK docs: 项目结构与依赖配置)
        maven("https://artifact.bytedance.com/repository/Volcengine") {
            content {
                includeGroupByRegex("com\\.pico(\\..*)?")
            }
        }
    }

    // The only application module is the PICO Swan spatial front end; everything else is a library.
    val isApp = name == "spatial"

    apply(plugin = if (isApp) "com.android.application" else "com.android.library")

    fun queryConfigProperty(key: String): Any? {
        val localProperties = Properties()
        val localPropertiesFile = rootProject.file("local.properties")
        if (localPropertiesFile.exists()) {
            localProperties.load(localPropertiesFile.inputStream())
        } else {
            return null
        }
        return localProperties.getProperty(key)
    }

    extensions.configure<BaseExtension> {
        buildFeatures.buildConfig = true
        defaultConfig {
            if (isApp) {
                val customApplicationId = queryConfigProperty("custom.application.id") as? String?
                // Fixed from the first Vibe Lab submission on: a new ID makes a different app.
                applicationId = customApplicationId.takeIf { it?.isNotBlank() == true } ?: "io.github.solaire_astora.junctionxr"
            }

            // The app keeps the original package so that service notifications, which open
            // com.github.kr328.clash.MainActivity by class name, still resolve.
            namespace = if (isApp) "com.github.kr328.clash"
            else "com.github.kr328.clash.${project.name}"

            // PICO Spatial SDK requires minSdk 35 (PICO OS 6).
            minSdk = 35
            targetSdk = 35

            // The app's own version; versionCode = major * 1000000 + minor * 1000 + patch.
            // The core still identifies itself as ClashMetaForAndroid 2.11.37 (core/build.gradle.kts).
            versionName = "1.0.0"
            versionCode = 1000000

            resValue("string", "release_name", "v$versionName")
            resValue("integer", "release_code", "$versionCode")

            // PICO devices are arm64 only, and PICO Store accepts 64-bit packages only.
            ndk {
                abiFilters += listOf("arm64-v8a")
            }

            externalNativeBuild {
                cmake {
                    abiFilters("arm64-v8a")
                }
            }

            if (!isApp) {
                consumerProguardFiles("consumer-rules.pro")
            } else {
                setProperty("archivesBaseName", "JunctionXR-$versionName")
            }
        }

        // The NDK version Vibe Lab recommends; core/prebuilt.sh builds the Go core with it too.
        ndkVersion = "27.2.12479018"

        compileSdkVersion(defaultConfig.targetSdk!!)

        if (isApp) {
            packagingOptions {
                resources {
                    excludes.add("DebugProbesKt.bin")
                }
            }
        }

        signingConfigs {
            val keystore = rootProject.file("signing.properties")
            if (keystore.exists()) {
                create("release") {
                    val prop = Properties().apply {
                        keystore.inputStream().use(this::load)
                    }

                    storeFile = rootProject.file("release.keystore")
                    storePassword = prop.getProperty("keystore.password")!!
                    keyAlias = prop.getProperty("key.alias")!!
                    keyPassword = prop.getProperty("key.password")!!
                }
            }
        }

        buildTypes {
            named("release") {
                isMinifyEnabled = isApp
                isShrinkResources = isApp
                // Vibe Lab signs the APK itself: without signing.properties the release build
                // falls back to the debug key, so it still builds there.
                signingConfig = signingConfigs.findByName("release") ?: signingConfigs["debug"]
                proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
            }
            named("debug") {
                versionNameSuffix = ".debug"
            }
        }

        // The Vibe Lab cloud builds with JDK 17: Java and Kotlin targets must not exceed 17.
        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_17
            targetCompatibility = JavaVersion.VERSION_17
        }
    }

    tasks.withType<KotlinJvmCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
}

task("clean", type = Delete::class) {
    delete(rootProject.layout.buildDirectory)
}

tasks.wrapper {
    distributionType = Wrapper.DistributionType.BIN
}
