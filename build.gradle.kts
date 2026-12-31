plugins {
    `java-library`
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
    id("com.gradleup.shadow") version "9.6.1"
}

val paperVersion: String by project
val floodgateVersion: String by project

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.opencollab.dev/main/")
}

dependencies {
    // The dev bundle contains paper-api plus the server internals, which are needed to ask a block how it
    // would orient itself when placed. One jar serves all versions: the few internals that differ
    // between them are looked up at runtime, mostly in compat/Internals.
    paperweight.paperDevBundle(paperVersion)
    compileOnly("org.geysermc.floodgate:api:$floodgateVersion") { isTransitive = false }

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

// The compiler and the tests run on Java 25, so libraries for it are fine even though the output is for 21.
configurations.matching { it.name.endsWith("Classpath") }.configureEach {
    attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        // Paper 1.21.x runs on Java 21. The dev bundle needs a Java 25 compiler, but not Java 25 output.
        options.release = 21
    }
    processResources {
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filesMatching("plugin.yml") { expand(props) }
    }
    test {
        useJUnitPlatform()
        maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
    }
    withType<Jar>().configureEach {
        metaInf { from("LICENSE", "COPYING") }
    }
    jar {
        // The shadow jar is the one to install; both have the same contents because nothing is bundled.
        archiveClassifier = "plain"
        manifest.attributes("paperweight-mappings-namespace" to "mojang")
    }
    shadowJar {
        archiveClassifier = ""
        manifest.attributes("paperweight-mappings-namespace" to "mojang")
    }
    assemble { dependsOn(shadowJar) }
}
