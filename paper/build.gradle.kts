plugins {
    java
    alias(libs.plugins.shadow)
}

description = "panSync plugin for Paper."

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

dependencies {
    implementation(project(":api"))
    implementation(libs.adventure.nbt)
    compileOnly(libs.paper.api)
    compileOnly(libs.pantheon.api)
    compileOnly(libs.jspecify)

    testImplementation(libs.paper.api)
    testImplementation(libs.pantheon.api)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

base.archivesName = "pansync-paper"

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.add("-parameters")
    }
    test { useJUnitPlatform() }
    jar { archiveClassifier = "plain" }
    shadowJar {
        archiveClassifier = ""
        // The server brings Adventure itself, only the nbt part is missing there
        dependencies {
            include(project(":api"))
            include(dependency("net.kyori:adventure-nbt"))
        }
        relocate("net.kyori.adventure.nbt", "de.kalypzo.pansync.lib.nbt")
    }
    build { dependsOn(shadowJar) }
    processResources {
        val version = project.version.toString()
        inputs.property("version", version)
        filesMatching("plugin.yml") { expand("version" to version) }
    }
}
