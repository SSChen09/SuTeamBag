plugins {
    java
}

group = "com.suteambag"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    // Compile against the oldest supported API (Paper 26.3) so the same jar
    // runs on both Paper 26.3.x and Paper 26.4.x (latest 26.3 build as of 2026-12-29).
    compileOnly("io.papermc.paper:paper-api:26.3.build.278-stable")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(25)
}

tasks.processResources {
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}
