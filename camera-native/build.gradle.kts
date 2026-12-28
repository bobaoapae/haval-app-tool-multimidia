// The AVM camera's native side (libimpulsecam.so + AisCamera). A module of its own so its CMake
// build stays apart from the CarPlay bridge's (app/build.gradle.kts).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "br.com.redesurftank.havalshisuku.cameranative"
    compileSdk = 36
    ndkVersion = "27.1.12297006"

    defaultConfig {
        minSdk = 28
        consumerProguardFiles("consumer-rules.pro")
        externalNativeBuild {
            cmake {
                abiFilters += listOf("arm64-v8a")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
