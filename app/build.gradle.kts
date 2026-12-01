import java.util.Properties

plugins {
    id("com.android.application")
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

val allAbis = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
val onlyAbi: String = providers.gradleProperty("onlyAbi").orNull?.takeIf { it in allAbis } ?: "arm64-v8a"

val envStorePath = providers.environmentVariable("KEYSTORE_PATH").orNull?.takeIf { it.isNotBlank() }
val envStorePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull?.takeIf { it.isNotBlank() }
val envKeyAlias = providers.environmentVariable("KEY_ALIAS").orNull?.takeIf { it.isNotBlank() }
val envKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull?.takeIf { it.isNotBlank() }
val hasEnvSigning = envStorePath != null && envStorePassword != null && envKeyAlias != null && envKeyPassword != null

android {
    namespace = "io.github.rastislavpapp.justopenlinksinabrowser"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "io.github.rastislavpapp.justopenlinksinabrowser"
        minSdk = 23
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
    }

    signingConfigs {
        when {
            hasEnvSigning -> {
                create("release") {
                    storeFile = file(envStorePath!!)
                    storePassword = envStorePassword
                    keyAlias = envKeyAlias
                    keyPassword = envKeyPassword
                }
            }
            keystoreProperties.isNotEmpty() -> {
                create("release") {
                    storeFile = file(keystoreProperties.getProperty("storeFile"))
                    storePassword = keystoreProperties.getProperty("storePassword")
                    keyAlias = keystoreProperties.getProperty("keyAlias")
                    keyPassword = keystoreProperties.getProperty("keyPassword")
                    storeType = "PKCS12"
                }
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(onlyAbi)
            isUniversalApk = false
        }
    }

    buildFeatures {
        viewBinding = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")

            // AGP stamps the current git commit into the APK by default. F-Droid
            // builds from a shallow checkout of the release tag, so that stamp
            // would differ from ours and the build would not be reproducible.
            vcsInfo { include = false }

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        checkDependencies = false
    }
}

dependencies {
    // AppCompat makes the action bar part of the view hierarchy rather than
    // window decor, so it takes part in normal layout and inset handling.
    // activity provides enableEdgeToEdge(), which applies the same edge to edge
    // behaviour on every release instead of only on Android 15 and later.
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.activity:activity-ktx:1.13.0")

    testImplementation("junit:junit:4.13.2")
}

// Kotlin is compiled by AGP's built-in Kotlin support, so no Kotlin plugin
// is applied and jvmTarget follows compileOptions.targetCompatibility above.
