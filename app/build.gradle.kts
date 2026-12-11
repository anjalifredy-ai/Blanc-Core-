plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "dev.blanc.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.blanc.core"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.2.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    externalNativeBuild {
        cmake { path = file("../native/CMakeLists.txt") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    // Keep bundled .tar.xz runtime packs as-is (they are already compressed).
    androidResources {
        noCompress += "xz"
    }
}

dependencies {
    implementation(project(":core"))
}
