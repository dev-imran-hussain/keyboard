import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val releaseKeystoreFilePath: String? = run {
    val propsFile = rootProject.file("keystore.properties")
    val props = Properties()
    if (propsFile.exists()) {
        propsFile.inputStream().use { props.load(it) }
    }
    props.getProperty("storeFile") ?: System.getenv("MYKEYBOARD_KEYSTORE_PATH")
}

android {
    namespace = "com.mykeyboard.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mykeyboard.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.0.0-rc1"

        resourceConfigurations += listOf("en", "hi")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.version",
                "META-INF/proguard/*",
                "**/*.kotlin_metadata",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
                "**/*.proto"
            )
        }
    }

    signingConfigs {
        if (!releaseKeystoreFilePath.isNullOrBlank()) {
            val propsFile = rootProject.file("keystore.properties")
            val props = Properties()
            if (propsFile.exists()) {
                propsFile.inputStream().use { props.load(it) }
            }
            val keystoreFile = rootProject.file(releaseKeystoreFilePath)
            if (keystoreFile.exists()) {
                create("release") {
                    storeFile = keystoreFile
                    storePassword = props.getProperty("storePassword") ?: System.getenv("MYKEYBOARD_KEYSTORE_PASSWORD")
                    keyAlias = props.getProperty("keyAlias") ?: System.getenv("MYKEYBOARD_KEY_ALIAS")
                    keyPassword = props.getProperty("keyPassword") ?: System.getenv("MYKEYBOARD_KEY_PASSWORD")
                    enableV1Signing = true
                    enableV2Signing = true
                    enableV3Signing = true
                }
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.findByName("release")?.let { signingConfig = it }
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

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":ime"))
    implementation(project(":ui"))
    implementation(project(":data"))
    implementation(project(":language"))
    implementation(project(":intelligence"))
    implementation(project(":privacy"))

    implementation(libs.androidx.core.ktx)
}
