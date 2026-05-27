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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Yandex Maven repository (раскомментировать для Yandex Login SDK)
        maven { url = uri("https://maven.yandex.net/repository/yandex-android/") }
    }
}

rootProject.name = "MeetWay"
include(":app")
