plugins {
	id("transpo")
	id("net.fabricmc.fabric-loom-remap")
}

val minecraft = sc.current.version
fun dep(name: String) = property("deps.$name").toString()

/** Where dev runs keep their worlds and settings. -PrunDir=<folder> takes another one, because a world of a newer Minecraft cannot go back. */
val runFolder = rootProject.file(providers.gradleProperty("runDir").getOrElse("run"))

base.archivesName = "transpo-${sc.current.project}"

repositories {
	exclusiveContent {
		forRepository { maven("https://api.modrinth.com/maven") { name = "Modrinth" } }
		filter { includeGroup("maven.modrinth") }
	}
	maven("https://maven.fabricmc.net") { name = "Fabric" }
}

loom {
	runConfigs.configureEach {
		// Stonecutter gives each version its own folder, but dev worlds stay in one place.
		runDir = runFolder.relativeTo(projectDir).path
		isIdeConfigGenerated = true
	}
	mods {
		register("transpo") { sourceSet(sourceSets.main.get()) }
		register("transpo_test") { sourceSet(sourceSets.test.get()) }
	}
	runs {
		named("client") {
			programArgs("--username", "dev")
			// Pass -PquickPlayWorld=<save name> to boot straight into a singleplayer world in run/saves/.
			providers.gradleProperty("quickPlayWorld").orNull?.let { programArgs("--quickPlaySingleplayer", it) }
		}
	}
}

/** Mods that run next to Transpo on the test server. */
val testMods by configurations.creating {
	// These releases of Fabric API came to its Maven without their modules inside, so they are added one by one.
	isTransitive = minecraft in listOf("1.18.2", "1.19", "1.19.1")
	exclude("net.fabricmc", "fabric-loader")
}

/** The clients run without these, because Transpo has to work without the energy API too. */
val energyMods by configurations.creating {
	exclude("net.fabricmc", "fabric-loader")
	exclude("net.fabricmc.fabric-api")
}

/** Shows the button that opens our settings. The clients have it where there is one for their version. */
val menuMods by configurations.creating { isTransitive = false }

dependencies {
	minecraft("com.mojang:minecraft:$minecraft")
	mappings(loom.officialMojangMappings())
	modImplementation("net.fabricmc:fabric-loader:${dep("fabric_loader")}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${dep("fabric_api")}")
	// Only used if another mod brings it. See TeamRebornEnergy.
	modImplementation("teamreborn:energy:${dep("energy")}")
	// Only for ModMenuEntry. It uses nothing that differs between versions, so one is enough for all.
	compileOnly("maven.modrinth:modmenu:7.2.2") { isTransitive = false }

	// Companions for development runs. The mod does not need them, and -Pcompanions=false leaves them out.
	if (providers.gradleProperty("companions").orNull != "false") for (name in listOf("modmenu", "techreborn", "reborncore", "emi", "jade", "cloth-config"))
		if (hasProperty("deps.$name")) modLocalRuntime("maven.modrinth:$name:${dep(name)}")

	testMods("net.fabricmc.fabric-api:fabric-api:${dep("fabric_api")}")
	if (hasProperty("deps.modmenu")) menuMods("maven.modrinth:modmenu:${dep("modmenu")}")
	energyMods("teamreborn:energy:${dep("energy")}") { isTransitive = false }
	for (name in listOf("techreborn", "reborncore")) if (hasProperty("deps.$name")) energyMods("maven.modrinth:$name:${dep(name)}")
}

val remapTestJar by tasks.registering(net.fabricmc.loom.task.RemapJarTask::class) {
	inputFile = tasks.named<Jar>("testJar").flatMap { it.archiveFile }
	classpath.from(sourceSets.main.get().output)
	archiveClassifier = "test"
	destinationDirectory = layout.buildDirectory.dir("testlibs")
	addNestedDependencies = false
}

tasks.named<transpo.RelocateTests>("flatTestJar") { tests = remapTestJar.flatMap { it.archiveFile } }
tasks.withType<transpo.ServerTest>().configureEach {
	installerUrl = "https://maven.fabricmc.net/net/fabricmc/fabric-installer/2.0.1/fabric-installer-2.0.1.jar"
	installerArguments = "server -mcversion $minecraft -loader ${dep("fabric_loader")} -downloadMinecraft -dir @dir@"
	mods.from(testMods, energyMods)
}
tasks.named<transpo.ClientTest>("testClient") {
	loaderVersion = dep("fabric_loader")
	mods.from(testMods, menuMods)
}
