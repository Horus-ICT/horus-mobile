plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.horusict.shield"
    // the API the code is compiled against; what Android applies to the app is targetSdk below, raised on its own
    compileSdk { version = release(37) { minorApiLevel = 1 } }   // Compose 1.13 asks for 37.1

    defaultConfig {
        applicationId = "com.horusict.shield"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")
    }

    // Two ways to ship the same app:
    //  direct  the APK on GitHub releases, as today: self-update and the optional root tools.
    //  play    the Google Play build: Play delivers updates, so no Updater and no
    //          REQUEST_INSTALL_PACKAGES, and no root tools (su is never run).
    flavorDimensions += "dist"
    productFlavors {
        create("direct") {
            dimension = "dist"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("boolean", "ROOT_TOOLS", "true")
        }
        create("play") {
            dimension = "dist"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("boolean", "ROOT_TOOLS", "false")
        }
    }

    // Test-build signing only (debug builds for the emulator). The test keystore is public on purpose;
    // release builds are signed only with the official key below.
    signingConfigs {
        // Official release key: only on the owner's machine and as a GitHub secret.
        val relFile = System.getenv("HORUS_RELEASE_KEYSTORE_FILE")
        if (relFile != null && file(relFile).exists()) {
            create("horusRelease") {
                storeFile = file(relFile)
                storePassword = System.getenv("HORUS_RELEASE_STORE_PASSWORD")
                keyAlias = "horussec"
                keyPassword = System.getenv("HORUS_RELEASE_STORE_PASSWORD")
            }
        }
        getByName("debug") {
            storeFile = file("horus-test.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        // The debug build is shrunk the same way as the release build, so the emulator test runs the same code.
        debug {
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Official key only. Without it the release build stays unsigned and cannot be installed,
            // so a build signed with the public test key can never be shipped by mistake.
            signingConfig = signingConfigs.findByName("horusRelease")
        }
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // QR check: reads QR codes from a picture on the phone (Apache-2.0, pure Java, no camera permission)
    implementation("com.google.zxing:core:3.6.0")
    // unit tests for the security checks (app/src/test): signature, local-target guard, link signals
    testImplementation("junit:junit:4.13.2")
    // org.json for unit tests (Android's own copy is a stub off-device): ControlTest parses real control files
    testImplementation("org.json:json:20261213")
}
