import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.test)
}

android {
    namespace = "io.github.apollodaniel.frostnap.e2e"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "36.0.0"

    defaultConfig {
        minSdk = 31
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The tests run in their own process and touch the app only through the screen and the shell.
    // That way they can drive any APK, including the minified and signed one people install.
    targetProjectPath = ":app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    buildTypes {
        create("preview") {
            isDebuggable = true
            signingConfig = signingConfigs["debug"]
        }
    }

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

val sleepers = configurations.dependencyScope("sleepers")
val sleeperApks = configurations.resolvable("sleeperApks") { extendsFrom(sleepers.get()) }

/** The apps to freeze travel inside the APK of the tests, so there is only one file to hand around. */
abstract class PackSleepers : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val folders: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun pack() {
        files.sync {
            from(folders) { include("*.apk") }
            into(output.dir("sleepers"))
        }
    }
}

val packSleepers = tasks.register<PackSleepers>("packSleepers") { folders.from(sleeperApks) }

// Only the variant that follows the preview APK is of use.
androidComponents {
    beforeVariants { it.enable = it.buildType == "preview" }
    onVariants { it.sources.assets?.addGeneratedSourceDirectory(packSleepers, PackSleepers::output) }
}

dependencies {
    sleepers(project(path = ":sleeper", configuration = "sleeperApks"))
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.junit)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.accessibility.test.framework)
    implementation(libs.guava)
}
