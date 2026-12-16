plugins {
    java
    application
}

application {
    mainClass = "org.powernukkitx.bedrockextractor.extractor.Main"
}

tasks.named<JavaExec>("run") {
    workingDir = rootDir
}

dependencies {
    implementation(project(":api"))
    implementation(libs.bedrock.connection)
    implementation(libs.netty.transport.nethernet)
    runtimeOnly(libs.libdatachannel.arch.detect)
}
