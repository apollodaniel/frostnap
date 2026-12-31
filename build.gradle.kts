plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

val ktlint: Configuration by configurations.creating

dependencies {
    ktlint(libs.ktlint.cli) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED)) }
    }
}

fun registerKtlint(name: String, about: String, vararg extra: String) = tasks.register<JavaExec>(name) {
    group = "verification"
    description = about
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    args(*extra, "**/*.kt", "**/*.kts", "!**/build/**", "!node_modules/**")
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED")
}

registerKtlint("ktlintCheck", "Checks the format of the Kotlin code.")
registerKtlint("ktlintFormat", "Fixes the format of the Kotlin code.", "--format")
