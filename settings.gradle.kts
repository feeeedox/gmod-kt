pluginManagement {
    includeBuild("build-logic")
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "gmod-kt-core"
include("demo", "gmod-kt-utils")
