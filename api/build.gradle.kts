plugins {
    `java-library`
    alias(libs.plugins.maven.publish)
}

description = "panSync API for Paper plugins."

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

dependencies {
    compileOnly(libs.paper.api)
    compileOnly(libs.jspecify)
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.add("-parameters")
    }
    withType<Javadoc>().configureEach {
        (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:all,-missing", "-quiet")
    }
}

// -SNAPSHOT versions go to the Central snapshot repository, others are released automatically.
mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    // CI brings the key; without it publishToMavenLocal still works, unsigned
    if (providers.gradleProperty("signingInMemoryKey").orNull?.isNotBlank() == true) signAllPublications()
    coordinates("de.kalypzo", "pansync-api", project.version.toString())
    pom {
        name = "pansync-api"
        description = provider { project.description }
        inceptionYear = "2026"
        url = "https://github.com/KalypzoMC/panSync"
        licenses {
            license {
                name = "MIT License"
                url = "https://opensource.org/licenses/MIT"
                distribution = "repo"
            }
        }
        developers {
            developer {
                id = "kalypzo"
                name = "Kalypzo"
                url = "https://github.com/KalypzoMC"
            }
        }
        scm {
            url = "https://github.com/KalypzoMC/panSync"
            connection = "scm:git:https://github.com/KalypzoMC/panSync.git"
            developerConnection = "scm:git:ssh://git@github.com/KalypzoMC/panSync.git"
        }
    }
}

base.archivesName = "pansync-api"
