import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

/** The tests need several apps to freeze. They are the same one, under other package names. The last is the model of the crowd that `:e2e` makes. */
val copies = listOf(1, 2, 3, 100)

android {
    namespace = "io.github.apollodaniel.frostnap.sleeper"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "io.github.apollodaniel.frostnap.sleeper"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }

    flavorDimensions += "copy"
    productFlavors {
        for (n in copies) {
            create("n$n") {
                dimension = "copy"
                applicationIdSuffix = ".n$n"
                manifestPlaceholders["label"] = "Sleeper $n"
            }
        }
        // Takes the place of a store, so that the tests do not need the real one.
        create("droidify") {
            dimension = "copy"
            applicationId = "com.looker.droidify"
            manifestPlaceholders["label"] = "Store"
        }
    }

    buildTypes {
        // Without the parts of Kotlin that it does not use, each copy has 11 KB instead of 2.7 MB.
        debug { isMinifyEnabled = true }
    }

    packaging.resources.excludes += "kotlin/**"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        allWarningsAsErrors = true
    }
}

val apks = configurations.consumable("sleeperApks")

androidComponents {
    beforeVariants { it.enable = it.buildType == "debug" }
    onVariants { variant -> artifacts.add(apks.name, variant.artifacts.get(SingleArtifact.APK)) }
}
