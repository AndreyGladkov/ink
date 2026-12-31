import java.util.Properties

plugins {
    id("com.android.application")
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "io.github.andreygladkov.inkbrowser"
    compileSdk = 37

    signingConfigs {
        val storeFile = localProperties.getProperty("signing.browser.storeFile")
        if (storeFile != null) {
            create("github") {
                this.storeFile = file(storeFile)
                storePassword = localProperties.getProperty("signing.browser.storePassword")
                keyAlias = localProperties.getProperty("signing.browser.keyAlias")
                keyPassword = localProperties.getProperty("signing.browser.keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "io.github.andreygladkov.inkbrowser"
        minSdk = 30
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("github")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    androidResources {
        localeFilters += listOf("en", "ru", "de", "fr", "es", "it", "pl")
        // The default pattern leaves out folders starting with an underscore, such as an extension's _locales.
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs.useLegacyPackaging = true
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
    archivesName.set("InkBrowser-${android.defaultConfig.versionName}")
}

val checkInkDisplay = tasks.register("checkInkDisplay") {
    val manifest = file("src/main/assets/ink-display/manifest.json")
    doLast { check(manifest.exists()) { "Ink Display is not in the assets, and pages could not be turned without it: run ink-browser/ink-display.sh" } }
}

tasks.matching { it.name == "packageDebug" || it.name == "packageRelease" }.configureEach { dependsOn(checkInkDisplay) }

dependencies {
    implementation(project(":ink-ui"))
    implementation(libs.androidx.core)
    implementation(libs.geckoview)

    testImplementation(kotlin("test"))
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(testFixtures(project(":ink-ui")))
}
