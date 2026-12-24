plugins {
	id("dev.kikugie.stonecutter")
	id("net.fabricmc.fabric-loom-remap") version "1.20.2" apply false
}

stonecutter active "1.20.1-fabric"

stonecutter parameters {
	constants.match(current.project.substringAfterLast('-'), "fabric", "forge", "neoforge")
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

// Without this, a target that fails to build would show the result of its last run.
val clearTestReports by tasks.registering(Delete::class) {
	delete(tested.map { "versions/$it/build/reports/server.txt" })
}
val testServers = stonecutter.tasks.names("testServer") { metadata.project in tested }
val testSummary by tasks.registering(transpo.TestSummary::class) {
	reports = tested.associateWith { layout.projectDirectory.file("versions/$it/build/reports/server.txt").asFile.path }
	mustRunAfter(testServers)
}
tasks.register("testAll") {
	group = "verification"
	description = "Runs the server checks. Use -Ptargets=1.20.1-fabric,... for some targets"
	dependsOn(clearTestReports, testServers)
	finalizedBy(testSummary)
}
