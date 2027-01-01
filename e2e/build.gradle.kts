import com.android.apksig.ApkSigner
import com.android.apksig.util.DataSources
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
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

/**
 * The apps to freeze travel inside the APK of the tests, so there is only one file to hand around.
 * The last one, number 100, is copied until there are 200: only its name and label change, which is much faster than building each.
 */
abstract class PackSleepers : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val folders: ConfigurableFileCollection

    /** The public key of the test APKs. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val keystore: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun pack() {
        val folder = output.dir("sleepers").get().asFile
        files.sync {
            from(folders) { include("*.apk") }
            into(folder)
        }
        val key = signer()
        // The same app, signed by someone else.
        sign(folder.resolve("sleeper-n3-debug.apk").readBytes(), folder.resolve("sleeper-n3-other.apk"), key)
        val model = folder.resolve("sleeper-n$FIRST-debug.apk")
        for (n in FIRST + 1..LAST) sign(renamed(model, n), folder.resolve("sleeper-n$n-debug.apk"), key)
    }

    /** All the numbers have 3 digits, so nothing else in the file has to move. */
    private fun renamed(model: File, number: Int): ByteArray {
        val copy = ByteArrayOutputStream()
        ZipOutputStream(copy).use { to ->
            ZipFile(model).use { from ->
                for (entry in from.entries()) {
                    val bytes = from.getInputStream(entry).use { it.readBytes() }
                    to.putNextEntry(ZipEntry(entry).apply { if (method == ZipEntry.DEFLATED) compressedSize = -1 })
                    to.write(if (entry.name == "AndroidManifest.xml") renumber(bytes, number) else bytes)
                    to.closeEntry()
                }
            }
        }
        return copy.toByteArray()
    }

    private fun renumber(manifest: ByteArray, number: Int): ByteArray {
        // One character for each byte, so that the texts can be replaced without reading the format.
        var text = manifest.toString(Charsets.ISO_8859_1)
        for (name in listOf(".n", "Sleeper ")) {
            val (old, new) = listOf(FIRST, number).map { "$name$it".toByteArray(Charsets.UTF_16LE).toString(Charsets.ISO_8859_1) }
            check(old in text) { "\"$name$FIRST\" is not in the manifest." }
            text = text.replace(old, new)
        }
        return text.toByteArray(Charsets.ISO_8859_1)
    }

    private fun signer(): ApkSigner.SignerConfig {
        val password = "frostnap-preview".toCharArray()
        val store = KeyStore.getInstance(keystore.get().asFile, password)
        return ApkSigner.SignerConfig.Builder(
            "preview",
            store.getKey("preview", password) as PrivateKey,
            listOf(store.getCertificate("preview") as X509Certificate)
        ).build()
    }

    private fun sign(apk: ByteArray, file: File, key: ApkSigner.SignerConfig) = ApkSigner.Builder(listOf(key))
        .setInputApk(DataSources.asDataSource(ByteBuffer.wrap(apk)))
        .setOutputApk(file)
        .setMinSdkVersion(31)
        .setV1SigningEnabled(false)
        .setV3SigningEnabled(false)
        .build()
        .sign()

    private companion object {
        const val FIRST = 100
        const val LAST = 299
    }
}

val packSleepers = tasks.register<PackSleepers>("packSleepers") {
    folders.from(sleeperApks)
    keystore = rootProject.layout.projectDirectory.file("keys/preview.keystore")
}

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
