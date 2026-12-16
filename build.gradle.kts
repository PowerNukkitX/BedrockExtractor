allprojects {
    group = "org.powernukkitx.bedrockextractor"
    version = "1.0-SNAPSHOT"
}

subprojects {
    repositories {
        mavenCentral()
        maven("https://repo.opencollab.dev/maven-releases/")
        maven("https://repo.opencollab.dev/maven-snapshots/")
        maven("https://jitpack.io") {
            content {
                includeGroupByRegex("com\\.github\\.CloudburstMC.*")
            }
        }
    }

    pluginManager.withPlugin("java") {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion = JavaLanguageVersion.of(25)
        }

        dependencies {
            "testImplementation"(platform("org.junit:junit-bom:6.0.0"))
            "testImplementation"("org.junit.jupiter:junit-jupiter")
            "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
        }

        tasks.withType<Test>().configureEach {
            val live = System.getProperty("live") == "true"
            useJUnitPlatform {
                if (!live) {
                    excludeTags("live")
                }
            }
            systemProperty("live", live.toString())
            System.getProperty("bds.dir")?.let { systemProperty("bds.dir", it) }
            System.getProperty("live.record")?.let { systemProperty("live.record", it) }
            System.getProperty("verify.output")?.let { systemProperty("verify.output", it) }
        }
    }
}
