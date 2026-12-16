plugins {
    java
    application
}

application {
    mainClass = "org.powernukkitx.bedrockextractor.verification.Main"
}

tasks.named<JavaExec>("run") {
    workingDir = rootDir
}

dependencies {
    implementation(project(":api"))
    implementation(project(":extractor"))
    implementation(libs.bedrock.connection)
}
