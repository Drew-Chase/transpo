// The NeoForge versions that ModDevGradle cannot build: 20.2, 20.3 and 20.5.
plugins {
	id("transpo")
	id("net.neoforged.gradle.userdev")
}

val neoforge = property("deps.neoforge").toString()

base.archivesName = "transpo-${sc.current.project}"

// Its tools need Java 21, also for versions that run on 17.
java.toolchain.languageVersion = JavaLanguageVersion.of(21)

dependencies {
	implementation("net.neoforged:neoforge:$neoforge")
}

tasks.named<transpo.RelocateTests>("flatTestJar") { tests = tasks.named<Jar>("testJar").flatMap { it.archiveFile } }
val installer = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$neoforge/neoforge-$neoforge-installer.jar"
tasks.withType<transpo.ServerTest>().configureEach {
	installerUrl = installer
	installerArguments = "--installServer"
}
tasks.named<transpo.ClientTest>("testClient") {
	installerUrl = installer
}
