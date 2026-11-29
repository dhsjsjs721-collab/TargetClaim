plugins { java }
group = "dev.unified"
version = "1.0.0"
repositories { mavenCentral(); maven("https://repo.papermc.io/repository/maven-public/") }
dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }
tasks.withType<JavaCompile> { options.encoding = "UTF-8" }
tasks.test { useJUnitPlatform() }
tasks.jar { archiveFileName.set("UnifiedTest-Gateway-1.0.0.jar") }
val sandboxJar by tasks.registering(Jar::class) {
    dependsOn(tasks.classes)
    archiveFileName.set("UnifiedTest-Sandbox-1.0.0.jar")
    from(sourceSets.main.get().output) { exclude("plugin.yml") }
    from("src/sandbox/resources") { include("plugin.yml") }
}
tasks.assemble { dependsOn(sandboxJar) }
