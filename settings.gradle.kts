pluginManagement {
    plugins {
        id("com.android.library") version "9.1.1"
    }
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "RitavAgiAgent"
include(":app")

include(":llama-kt")
project(":llama-kt").projectDir = file("third_party/llama.kt/llama-kt")
