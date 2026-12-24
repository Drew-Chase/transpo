// NeoForge, except the versions that need NeoGradle.
plugins {
	id("transpo")
	id("net.neoforged.moddev")
}

val neoforge = property("deps.neoforge").toString()

/** Where dev runs keep their worlds and settings. -PrunDir=<folder> takes another one, because a world of a newer Minecraft cannot go back. */
val runFolder = rootProject.file(providers.gradleProperty("runDir").getOrElse("run"))

base.archivesName = "transpo-${sc.current.project}"

neoForge {
	version = neoforge
	mods {
		register("transpo") { sourceSet(sourceSets.main.get()) }
		register("transpo_test") { sourceSet(sourceSets.test.get()) }
	}
	runs {
		register("client") {
			client()
			gameDirectory = runFolder
			loadedMods = listOf(mods["transpo"])
		}
		register("server") {
			server()
			gameDirectory = runFolder
			loadedMods = listOf(mods["transpo"])
		}
	}
	addModdingDependenciesTo(sourceSets.test.get())
}
tasks.named("createMinecraftArtifacts") { dependsOn("stonecutterGenerate") }

tasks.named<transpo.RelocateTests>("flatTestJar") { tests = tasks.named<Jar>("testJar").flatMap { it.archiveFile } }
val installer = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$neoforge/neoforge-$neoforge-installer.jar"
tasks.withType<transpo.ServerTest>().configureEach {
	installerUrl = installer
	installerArguments = "--installServer"
}
tasks.named<transpo.ClientTest>("testClient") {
	installerUrl = installer
}
