plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.launchermetro"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.metroLauncher"
        minSdk = 24
        targetSdk = 37
        versionCode = 4
        versionName = "1.1.0"
    }

    // "full" = sideload APK (VPN switch on); "play" = Google Play AAB (VPN switch off).
    flavorDimensions += "store"
    productFlavors {
        create("full") {
            dimension = "store"
            isDefault = true
            buildConfigField("boolean", "VPN_SWITCH", "true")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "VPN_SWITCH", "false")
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
        // Test build that installs next to the published app: same optimization as release,
        // own applicationId, debug key. Only the "full" flavour builds it (see androidComponents below).
        create("dev") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    androidComponents {
        beforeVariants { variantBuilder ->
            if (variantBuilder.name == "playDev") variantBuilder.enable = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Keep all app languages in the AAB so the in-app language menu works on every install.
    bundle {
        language {
            enableSplit = false
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.tv.foundation)
    implementation(libs.androidx.tv.material)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
