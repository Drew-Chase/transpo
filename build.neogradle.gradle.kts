// The NeoForge versions that ModDevGradle cannot build: 20.2, 20.3 and 20.5.
plugins {
	id("transpo")
	id("net.neoforged.gradle.userdev")
}

val neoforge = property("deps.neoforge").toString()

base.archivesName = "transpo-${sc.current.project}"

// Its tools need Java 21, also for versions that run on 17. So do the dev runs, because it compiles NeoForge itself with that.
java.toolchain.languageVersion = JavaLanguageVersion.of(21)

/** Where dev runs keep their worlds and settings. -PrunDir=<folder> takes another one, because a world of a newer Minecraft cannot go back. */
val runFolder = rootProject.file(providers.gradleProperty("runDir").getOrElse("run"))
runs.configureEach { workingDirectory = runFolder }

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
