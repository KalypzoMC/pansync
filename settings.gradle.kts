plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

rootProject.name = "pansync"

include("api", "paper")

// Throwaway test plugin for the local network, never published. Needs CraftEngine from dev/fetch-jars.sh, which the
// GitHub runners do not have.
if (file("dev/jars/craft-engine-paper-plugin-26.11.jar").exists()) {
    include("probe")
    project(":probe").projectDir = file("dev/probe")
}
