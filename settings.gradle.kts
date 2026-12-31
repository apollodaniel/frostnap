pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "frostnap"

// :core has the rules, in plain Kotlin. :app is the Android app.
// :e2e drives the finished APK from the outside, like a person would. :sleeper is the app it freezes.
include(":core", ":app", ":e2e", ":sleeper")
