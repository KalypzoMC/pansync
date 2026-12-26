plugins {
    java
    alias(libs.plugins.shadow)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

dependencies {
    compileOnly(libs.paper.api)
    compileOnly(libs.pantheon.api)
    compileOnly(project(":api"))
    compileOnly(libs.jspecify)
    // From dev/fetch-jars.sh, there is no public artifact of this version
    compileOnly(files("../jars/craft-engine-paper-plugin-26.11.jar"))
    implementation(libs.adventure.nbt)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks {
    withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
    test { useJUnitPlatform() }
    jar { archiveClassifier = "plain" }
    shadowJar {
        archiveFileName = "probe.jar"
        // Only adventure-nbt: the server has its own Adventure
        dependencies { include(dependency("net.kyori:adventure-nbt")) }
        relocate("net.kyori.adventure.nbt", "de.kalypzo.pansync.probe.lib.nbt")
    }
    build { dependsOn(shadowJar) }
}
