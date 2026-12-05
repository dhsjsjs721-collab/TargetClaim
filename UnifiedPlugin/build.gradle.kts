plugins { java }
group = "dev.unified"
version = "1.1.22"

repositories {
mavenCentral()
maven("https://repo.papermc.io/repository/maven-public/")
maven("https://maven.maxhenkel.de/repository/public")
maven("https://maven.lavalink.dev/releases")
}
dependencies {
compileOnly("io.papermc.paper:paper-api:26.3.build.+")
compileOnly("de.maxhenkel.voicechat:voicechat-api:2.6.25")
implementation("dev.arbjerg:lavaplayer:2.2.7")
implementation("dev.lavalink.youtube:v2:1.18.2")
}
java { toolchain.languageVersion.set(JavaLanguageVersion.of(25)) }
sourceSets {
main {
java.srcDir("build/generated-sources")
resources.srcDir("build/generated-resources")
}
}
tasks.withType<JavaCompile> { options.encoding = "UTF-8" }
tasks.jar {
archiveFileName.set("MinecraftUnified-1.1.22.jar")
duplicatesStrategy = DuplicatesStrategy.EXCLUDE
from({ configurations.runtimeClasspath.get().map { if(it.isDirectory) it else zipTree(it) } }) {
exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "module-info.class", "META-INF/versions/**/module-info.class", "org/slf4j/**")
}
}
