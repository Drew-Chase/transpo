// Fabric from 26.1 on, where Minecraft comes with readable names and nothing is renamed any more.
plugins {
	id("transpo")
	id("net.fabricmc.fabric-loom")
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
	exclude("net.fabricmc", "fabric-loader")
}

/** The clients run without these, because Transpo has to work without the energy API too. */
val energyMods by configurations.creating {
	exclude("net.fabricmc", "fabric-loader")
	exclude("net.fabricmc.fabric-api")
}

dependencies {
	minecraft("com.mojang:minecraft:$minecraft")
	implementation("net.fabricmc:fabric-loader:${dep("fabric_loader")}")
	implementation("net.fabricmc.fabric-api:fabric-api:${dep("fabric_api")}")
	// Only used if another mod brings it. See TeamRebornEnergy.
	implementation("teamreborn:energy:${dep("energy")}")
	// Only for ModMenuEntry. It uses nothing that differs between versions, so one is enough for all.
	compileOnly("maven.modrinth:modmenu:7.2.2") { isTransitive = false }

	// Companions for development runs. The mod does not need them, and -Pcompanions=false leaves them out.
	if (providers.gradleProperty("companions").orNull != "false") for (name in listOf("modmenu", "techreborn", "reborncore", "emi", "jade", "cloth-config"))
		if (hasProperty("deps.$name")) localRuntime("maven.modrinth:$name:${dep(name)}")

	testMods("net.fabricmc.fabric-api:fabric-api:${dep("fabric_api")}")
	energyMods("teamreborn:energy:${dep("energy")}") { isTransitive = false }
	for (name in listOf("techreborn", "reborncore")) if (hasProperty("deps.$name")) energyMods("maven.modrinth:$name:${dep(name)}")
}

tasks.named<transpo.RelocateTests>("flatTestJar") { tests = tasks.named<Jar>("testJar").flatMap { it.archiveFile } }
tasks.withType<transpo.ServerTest>().configureEach {
	installerUrl = "https://maven.fabricmc.net/net/fabricmc/fabric-installer/2.0.1/fabric-installer-2.0.1.jar"
	installerArguments = "server -mcversion $minecraft -loader ${dep("fabric_loader")} -downloadMinecraft -dir @dir@"
	mods.from(testMods, energyMods)
}
tasks.named<transpo.ClientTest>("testClient") {
	loaderVersion = dep("fabric_loader")
	mods.from(testMods)
}
