import java.security.KeyStore
import java.util.Base64

plugins {
    id("com.android.application")
    kotlin("android")
}

// Fixed debug signing key. CI machines are fresh every run, so without this each build would
// get a different signature and Android would force an uninstall (deleting the downloaded game).
// This key is public in the repo: it is for debug builds only, never for a release.
val keystoreB64 = file("blanc-debug.p12.b64")
val debugKeystore = layout.buildDirectory.file("blanc-debug.p12").get().asFile
val useFixedKey = keystoreB64.exists() && runCatching {
    debugKeystore.parentFile.mkdirs()
    debugKeystore.writeBytes(Base64.getMimeDecoder().decode(keystoreB64.readText()))
    val ks = KeyStore.getInstance("PKCS12")
    debugKeystore.inputStream().use { ks.load(it, "blancdebug".toCharArray()) }
    ks.containsAlias("blanc")
}.getOrDefault(false)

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

    // Explicitly include the Android-side Java bridge classes used by the Kotlin launcher.
    sourceSets.getByName("main").java.srcDir("src/main/java")

    if (useFixedKey) {
        signingConfigs.getByName("debug") {
            storeFile = debugKeystore
            storeType = "pkcs12"
            storePassword = "blancdebug"
            keyAlias = "blanc"
            keyPassword = "blancdebug"
        }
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
