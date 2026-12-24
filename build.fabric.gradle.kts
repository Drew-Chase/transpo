plugins {
	id("net.fabricmc.fabric-loom-remap")
}

val minecraft = sc.current.version
val javaVersion = 17
fun dep(name: String) = property("deps.$name").toString()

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
		runDir = rootProject.file("run").relativeTo(projectDir).path
		isIdeConfigGenerated = true
	}
	runs {
		named("client") {
			programArgs("--username", "dev")
			// Pass -PquickPlayWorld=<save name> to boot straight into a singleplayer world in run/saves/.
			providers.gradleProperty("quickPlayWorld").orNull?.let { programArgs("--quickPlaySingleplayer", it) }
		}
	}
}

dependencies {
	minecraft("com.mojang:minecraft:$minecraft")
	mappings(loom.officialMojangMappings())
	modImplementation("net.fabricmc:fabric-loader:${dep("fabric_loader")}")
	modImplementation("net.fabricmc.fabric-api:fabric-api:${dep("fabric_api")}")
	modImplementation("maven.modrinth:owo-lib:${dep("owo")}")
	modImplementation("teamreborn:energy:${dep("energy")}")
	include("maven.modrinth:owo-lib:${dep("owo")}")
	include("teamreborn:energy:${dep("energy")}")

	// Companions for development runs. The mod does not need them.
	modLocalRuntime("blue.endless:jankson:1.2.2")
	for (name in listOf("modmenu", "techreborn", "reborncore", "emi", "jade", "cloth-config"))
		modLocalRuntime("maven.modrinth:$name:${dep(name)}")
}

tasks.processResources {
	val properties = mapOf("version" to project.version)
	inputs.properties(properties)
	// Design drafts, not used by the game.
	exclude("references/**")
	filesMatching("fabric.mod.json") { expand(properties) }
}

tasks.withType<JavaCompile>().configureEach {
	options.encoding = "UTF-8"
	options.release = javaVersion
}

java {
	toolchain.languageVersion = JavaLanguageVersion.of(javaVersion)
}

tasks.jar {
	from(rootProject.file("LICENSE")) { rename { "${it}_transpo" } }
}

// The tests are a mod of their own, so they run next to the real jar on a real server.
val testJar by tasks.registering(Jar::class) {
	from(sourceSets.test.get().output)
	archiveClassifier = "test-dev"
	destinationDirectory = layout.buildDirectory.dir("devlibs")
}
val remapTestJar by tasks.registering(net.fabricmc.loom.task.RemapJarTask::class) {
	inputFile = testJar.flatMap { it.archiveFile }
	classpath.from(sourceSets.main.get().output)
	archiveClassifier = "test"
	destinationDirectory = layout.buildDirectory.dir("testlibs")
	addNestedDependencies = false
}
// JUnit cannot start a Minecraft server. testServer below runs the checks instead.
tasks.test { enabled = false }

/** Mods that run next to Transpo on the test server. */
val testMods by configurations.creating { isTransitive = false }
dependencies {
	testMods("net.fabricmc.fabric-api:fabric-api:${dep("fabric_api")}")
	testMods("maven.modrinth:techreborn:${dep("techreborn")}")
	testMods("maven.modrinth:reborncore:${dep("reborncore")}")
}

/** Each server takes about 2 GB, so only a few run at once. */
val testServerSlots = gradle.sharedServices.registerIfAbsent("testServerSlots", transpo.Slots::class) {
	maxParallelUsages = providers.gradleProperty("testServers").map { it.toInt() }.orElse(6)
}
// A target that fails to build must not keep the report of its last run.
tasks.withType<JavaCompile>().configureEach { mustRunAfter(":clearTestReports") }

tasks.register<transpo.ServerTest>("testServer") {
	group = "verification"
	description = "Runs the server checks for this version on a real server"
	target = sc.current.project
	installerUrl = "https://maven.fabricmc.net/net/fabricmc/fabric-installer/2.0.1/fabric-installer-2.0.1.jar"
	installerArguments = "server -mcversion $minecraft -loader ${dep("fabric_loader")} -downloadMinecraft -dir @dir@"
	port = 25700 + rootProject.childProjects.keys.sorted().indexOf(project.name)
	mods.from(tasks.remapJar, remapTestJar, testMods)
	launcher = javaToolchains.launcherFor(java.toolchain)
	eula = providers.gradleProperty("eula").map { it == "true" }
		.orElse(providers.fileContents(rootProject.layout.projectDirectory.file("run/eula.txt")).asText.map { "eula=true" in it })
		.orElse(false)
	servers = rootProject.layout.projectDirectory.dir(".gradle/test-servers")
	report = layout.buildDirectory.file("reports/server.txt")
	usesService(testServerSlots)
}
