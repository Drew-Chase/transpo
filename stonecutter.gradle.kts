plugins {
	id("dev.kikugie.stonecutter")
	id("net.fabricmc.fabric-loom-remap") version "1.20.2" apply false
	id("net.neoforged.moddev.legacyforge") version "2.0.151" apply false
	id("net.neoforged.moddev") version "2.0.151" apply false
}

stonecutter active "1.20.1-fabric"

stonecutter parameters {
	val loader = current.project.substringAfterLast('-')
	constants.match(loader, "fabric", "forge", "neoforge")

	// Names that only changed their package or spelling. Everything else is decided in the code itself.
	replacements.string(loader == "neoforge") {
		replace("net.minecraftforge.fml.", "net.neoforged.fml.")
		replace("net.minecraftforge.eventbus.", "net.neoforged.bus.")
		replace("net.minecraftforge.api.distmarker.", "net.neoforged.api.distmarker.")
		replace("net.minecraftforge.client.", "net.neoforged.neoforge.client.")
		replace("net.minecraftforge.common.util.", "net.neoforged.neoforge.common.util.")
		replace("net.minecraftforge.common.extensions.IForgeMenuType", "net.neoforged.neoforge.common.extensions.IMenuTypeExtension")
		replace("net.minecraftforge.common.MinecraftForge", "net.neoforged.neoforge.common.NeoForge")
		replace("net.minecraftforge.energy.", "net.neoforged.neoforge.energy.")
		replace("net.minecraftforge.event.", "net.neoforged.neoforge.event.")
		replace("net.minecraftforge.fluids.", "net.neoforged.neoforge.fluids.")
		replace("net.minecraftforge.items.", "net.neoforged.neoforge.items.")
		replace("net.minecraftforge.registries.", "net.neoforged.neoforge.registries.")
		replace("IForgeMenuType.create", "IMenuTypeExtension.create")
		replace("MinecraftForge.EVENT_BUS", "NeoForge.EVENT_BUS")
	}
}

/** The targets picked with -Ptargets=1.20.1-fabric,1.21.1-neoforge, or all of them. */
val picked = providers.gradleProperty("targets").orNull?.split(',')?.map { it.trim() }
val names = childProjects.keys.sorted()
picked?.filter { it !in names }?.let { require(it.isEmpty()) { "Unknown targets: $it. Run ./gradlew targets to list them." } }

tasks.register("targets") {
	group = "help"
	description = "Lists every loader and Minecraft version"
	val lines = names.joinToString("\n")
	doLast { println(lines) }
}

val tested = picked ?: names

/** One task that runs a kind of test for all these targets, and prints a table with the results. */
fun testAll(name: String, test: String, reportName: String, about: String) {
	// Without this, a target that fails to build would show the result of its last run.
	val clear = tasks.register<Delete>("${name}Clear") { delete(tested.map { "versions/$it/build/reports/$reportName.txt" }) }
	val tests = stonecutter.tasks.names(test) { metadata.project in tested }
	val summary = tasks.register<transpo.TestSummary>("${name}Summary") {
		reports = tested.associateWith { layout.projectDirectory.file("versions/$it/build/reports/$reportName.txt").asFile.path }
		mustRunAfter(tests)
	}
	tasks.register(name) {
		group = "verification"
		description = "$about. Use -Ptargets=1.20.1-fabric,... for some targets"
		dependsOn(clear, tests)
		finalizedBy(summary)
	}
}
testAll("testAll", "testServer", "server", "Runs the server checks")
testAll("testClients", "testClient", "client", "Opens every screen in real clients")
