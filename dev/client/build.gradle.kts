// Only resolves Minecraft and Fabric; start.sh launches the two clients from the files launchFiles writes.
plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

dependencies {
    minecraft("com.mojang:minecraft:26.3")
    implementation("net.fabricmc:fabric-loader:0.20.1")
    implementation("net.fabricmc.fabric-api:fabric-api:0.170.0+26.3")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.register("launchFiles") {
    dependsOn("configureClientLaunch")
    val classpath = configurations.runtimeClasspath.get() + configurations["loomDevelopmentDependencies"]
    val out = layout.buildDirectory.file("classpath.txt")
    inputs.files(classpath)
    outputs.file(out)
    doLast { out.get().asFile.writeText(classpath.joinToString(File.pathSeparator)) }
}
