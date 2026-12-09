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
        maven("https://mvn.routeconverter.com/") {
            content { includeGroup("org.btools") }
        }
        maven("https://jitpack.io")
    }
}

rootProject.name = "kawahari"

include(":app")
include(":core:model")
include(":dash:link")
include(":dash:render")
include(":nav:engine")
include(":nav:data")
