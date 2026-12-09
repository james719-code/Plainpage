plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.james.plainpage"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.james.plainpage"
        minSdk = 24
        targetSdk = 37
        // CI sets these from the git tag (v1.2.3) and run number; local builds use the defaults.
        versionCode = System.getenv("PLAINPAGE_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("PLAINPAGE_VERSION_NAME") ?: "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Shown in About → credits, so the listed versions always match what is shipped.
        buildConfigField("String", "ONNX_VERSION", "\"${libs.versions.onnxruntime.get()}\"")
        buildConfigField("String", "CAMERAX_VERSION", "\"${libs.versions.camerax.get()}\"")
        buildConfigField("String", "COMPOSE_BOM", "\"${libs.versions.composeBom.get()}\"")
        buildConfigField("String", "KOTLIN_VERSION", "\"${libs.versions.kotlin.get()}\"")
    }

    // Release signing comes from environment variables (set by CI); local release builds stay unsigned.
    val keystorePath = System.getenv("PLAINPAGE_KEYSTORE")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("PLAINPAGE_STORE_PASSWORD")
                keyAlias = System.getenv("PLAINPAGE_KEY_ALIAS")
                keyPassword = System.getenv("PLAINPAGE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Whole-app R8. A packageScope limited to androidx/kotlin made R8 split Kotlin's
            // CollectionsKt facade across packages, and the release build crashed on launch.
            optimization {
                enable = true
            }
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
        // Release-speed build (not debuggable, so ART compiles the code as it would for users)
        // that instrumented benchmarks can run against. R8 stays off so the test APK can still
        // call the app's classes by name. Use it with: ./gradlew -PtestBuildType=benchmark ...
        create("benchmark") {
            initWith(getByName("release"))
            optimization { enable = false }
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }
    testBuildType = providers.gradleProperty("testBuildType").getOrElse("debug")

    // One APK per CPU family keeps each download small; the universal APK is for sideloading anywhere.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    androidResources {
        noCompress += "onnx"
    }

    // Store native libraries compressed: ONNX Runtime shrinks from ~35 MB to ~14 MB in the download.
    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // -PupdateFingerprints rewrites FilterLookTest's expected filter outputs (after a deliberate look change).
    testOptions.unitTests.all {
        if (providers.gradleProperty("updateFingerprints").isPresent) it.systemProperty("updateFingerprints", "1")
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.exifinterface)
    implementation(libs.onnxruntime.android)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
