pluginManagement {
	repositories {
		mavenCentral()
		gradlePluginPortal()
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
		maven("https://maven.minecraftforge.net") { name = "Forge" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie" }
	}
}

plugins {
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
	id("dev.kikugie.stonecutter") version "0.10.1"
}

rootProject.name = "transpo"

/** Every target, also those that are left out below. */
val all = mutableListOf<String>()
gradle.extra["targets"] = all

/**
 * The targets to set up. Each one takes time and disk space, so -Ptargets leaves out the others, unless -Pjar=full has to build
 * them. With -Pbuilt, a folder with jars that were built before, nothing else has to be built.
 */
val built = providers.gradleProperty("built").isPresent
val chosen = providers.gradleProperty("targets").orNull?.split(',')?.map { it.trim() }
	?.takeIf { built || providers.gradleProperty("jar").orNull != "full" }
	?: if (built) emptyList() else null

stonecutter {
	create(rootProject) {
		/** One node per loader and Minecraft version, named like 1.20.1-fabric. */
		fun targets(loader: String, script: String, vararg versions: String) =
			versions.forEach {
				val name = "$it-$loader"
				all += name
				if (chosen == null || name in chosen || name == "1.20.1-fabric") version(name, it).buildscript = "build.$script.gradle.kts"
			}

		targets("fabric", "fabric", "1.18.2", "1.19", "1.19.1", "1.19.2", "1.19.3", "1.19.4", "1.20", "1.20.1", "1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6", "1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11")
		targets("fabric", "fabric26", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1")
		targets("forge", "legacyforge", "1.18.2", "1.19", "1.19.1", "1.19.2", "1.19.3", "1.19.4", "1.20", "1.20.1")
		targets("forge", "forge", "1.20.2", "1.20.3", "1.20.4", "1.20.6", "1.21", "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1")
		targets("neoforge", "neogradle", "1.20.2", "1.20.3", "1.20.5")
		targets("neoforge", "neoforge", "1.20.4", "1.20.6", "1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1")
		vcsVersion = "1.20.1-fabric"
	}
}
