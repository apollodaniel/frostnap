import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val appVersion = providers.gradleProperty("frostnap.versionName").get()

/** 0.1.0 becomes 100, 1.2.3 becomes 10203. */
fun versionCodeOf(name: String): Int {
    val (major, minor, patch) = Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(name)!!.destructured
    return major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
}

val appVersionCode = providers.gradleProperty("frostnap.versionCode").get().toInt()
check(appVersionCode == versionCodeOf(appVersion)) {
    "In gradle.properties, the versionCode of $appVersion has to be ${versionCodeOf(appVersion)}."
}

android {
    namespace = "io.github.apollodaniel.frostnap"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "io.github.apollodaniel.frostnap"
        minSdk = 31
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
    }

    signingConfigs {
        // A public key, only for the test APKs of pull requests. See docs/testing.md.
        create("preview") {
            storeFile = rootProject.file("keys/preview.keystore")
            storePassword = "frostnap-preview"
            keyAlias = "preview"
            keyPassword = "frostnap-preview"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs["preview"]
        }
        release {
            // Not signed here: only the release workflow has the key.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release build with the test key and its own name, so it installs next to the real app.
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = providers.gradleProperty("frostnap.previewSuffix").getOrElse("-preview")
            signingConfig = signingConfigs["preview"]
            matchingFallbacks += "release"
        }
    }

    buildFeatures {
        aidl = true
        buildConfig = true
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        generateLocaleConfig = true
        // The libraries bring dozens of languages that the app itself does not speak.
        localeFilters += listOf("en", "pt-rBR")
    }

    // Google Play metadata, encrypted for Google. It has no use here and F-Droid refuses it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        warningsAsErrors = true
        checkDependencies = true
        // Dependabot takes care of versions.
        disable += listOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable", "OldTargetApi")
    }

    testOptions.unitTests {
        // The log of Android does nothing in a test on the computer, instead of failing.
        isReturnDefaultValues = true
        all { it.useJUnitPlatform() }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        allWarningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.dhizuku.api)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit.launcher)
}
