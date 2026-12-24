// Forge up to 1.20.1.
plugins {
	id("transpo")
	id("net.neoforged.moddev.legacyforge")
}

val forge = property("deps.forge").toString()

/** Where dev runs keep their worlds and settings. -PrunDir=<folder> takes another one, because a world of a newer Minecraft cannot go back. */
val runFolder = rootProject.file(providers.gradleProperty("runDir").getOrElse("run"))

base.archivesName = "transpo-${sc.current.project}"

legacyForge {
	version = forge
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

// The plugin expects these for everything it remaps.
for (name in listOf("testRuntimeElements", "testApiElements")) configurations.consumable(name)
val testJar = tasks.named<Jar>("testJar")
val reobfTestJar = obfuscation.reobfuscate(testJar, sourceSets.test.get()) {
	archiveClassifier = "test"
	destinationDirectory = layout.buildDirectory.dir("testlibs")
}

tasks.named<transpo.RelocateTests>("flatTestJar") { tests = reobfTestJar.flatMap { it.archiveFile } }
val installer = "https://maven.minecraftforge.net/net/minecraftforge/forge/$forge/forge-$forge-installer.jar"
tasks.withType<transpo.ServerTest>().configureEach {
	installerUrl = installer
	installerArguments = "--installServer"
}
tasks.named<transpo.ClientTest>("testClient") {
	installerUrl = installer
}
