pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // TDLib for Android (prebuilt): https://github.com/tdlibx/td
        maven("https://jitpack.io") { content { includeGroup("com.github.tdlibx") } }
    }
}
rootProject.name = "Vault"
include(":app")
