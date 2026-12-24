// Forge from 1.20.2 on.
import net.minecraftforge.renamer.gradle.RenamerExtension

plugins {
	id("transpo")
	id("net.minecraftforge.gradle")
	id("net.minecraftforge.renamer")
}

val mc = sc.current.version
val forge = property("deps.forge").toString()

/** Where dev runs keep their worlds and settings. -PrunDir=<folder> takes another one, because a world of a newer Minecraft cannot go back. */
val runFolder = rootProject.file(providers.gradleProperty("runDir").getOrElse("run"))

base.archivesName = "transpo-${sc.current.project}"

repositories {
	minecraft.mavenizer(this)
	maven(fg.forgeMaven)
	maven(fg.minecraftLibsMaven)
	mavenCentral()
}

// In a dev run, Forge finds a mod only if its classes and resources are in one folder.
sourceSets.configureEach {
	val folder = layout.buildDirectory.dir("sourceSets/$name")
	output.setResourcesDir(folder)
	java.destinationDirectory = folder
}

minecraft {
	// Newer versions come with readable names.
	if (sc.current.parsed < "26") mappings("official", mc)
	runs {
		configureEach { workingDir = runFolder }
		register("client")
		register("server")
	}
}

dependencies {
	implementation(minecraft.dependency("net.minecraftforge:forge:$forge"))
}

tasks.jar {
	manifest.attributes("MixinConfigs" to "transpo.mixins.json")
}

/** Up to 1.20.4, Forge runs mods with other names than the ones we write our code with. */
val renamed = sc.current.parsed < "1.20.5"
val testJar = tasks.named<Jar>("testJar")
val jars = if (renamed) {
	val renamer = extensions.getByType<RenamerExtension>()
	renamer.mappings(minecraft.dependency.toSrgFile)
	tasks.jar { archiveClassifier = "dev"; destinationDirectory = layout.buildDirectory.dir("devlibs") }
	listOf(
		renamer.classes(tasks.jar) { output = layout.buildDirectory.file("libs/${base.archivesName.get()}-$version.jar") },
		renamer.classes(testJar) {
			output = layout.buildDirectory.file("testlibs/${base.archivesName.get()}-$version-test.jar")
			// The tests call what our classes inherit from Minecraft.
			libraries.from(tasks.jar)
		},
	)
} else listOf(tasks.jar, testJar)
tasks.assemble { dependsOn(jars) }

tasks.named<transpo.RelocateTests>("flatTestJar") {
	dependsOn(jars[1])
	tests = if (renamed) layout.buildDirectory.file("testlibs/${base.archivesName.get()}-$version-test.jar") else testJar.flatMap { it.archiveFile }
}
val installer = "https://maven.minecraftforge.net/net/minecraftforge/forge/$forge/forge-$forge-installer.jar"
tasks.withType<transpo.ServerTest>().configureEach {
	installerUrl = installer
	installerArguments = "--installServer"
}
tasks.named<transpo.ClientTest>("testClient") {
	installerUrl = installer
}
