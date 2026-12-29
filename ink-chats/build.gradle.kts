import java.util.Properties

plugins {
    id("com.android.application")
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun telegramKey(name: String): String? =
    (localProperties.getProperty("telegram.$name") ?: providers.gradleProperty("telegram.$name").orNull)?.trim()

android {
    namespace = "io.github.andreygladkov.inkchats"
    compileSdk = 36

    signingConfigs {
        val storeFile = localProperties.getProperty("signing.chats.storeFile")
        if (storeFile != null) {
            create("github") {
                this.storeFile = file(storeFile)
                storePassword = localProperties.getProperty("signing.chats.storePassword")
                keyAlias = localProperties.getProperty("signing.chats.keyAlias")
                keyPassword = localProperties.getProperty("signing.chats.keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "io.github.andreygladkov.inkchats"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("int", "API_ID", telegramKey("apiId") ?: "0")
        buildConfigField("String", "API_HASH", "\"${telegramKey("apiHash").orEmpty()}\"")
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("github")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    sourceSets["main"].jniLibs.directories.add("tdlib/libs")

    androidResources {
        localeFilters += listOf("en", "ru", "de", "fr", "es", "it", "pl")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        abortOnError = true
    }
}

base {
    archivesName.set("InkChats-${android.defaultConfig.versionName}")
}

dependencies {
    implementation(project(":ink-ui"))
    implementation(project(":ink-chats:tdlib"))
    implementation(libs.androidx.core)

    testImplementation(kotlin("test"))
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(testFixtures(project(":ink-ui")))
}
