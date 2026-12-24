pluginManagement {
	repositories {
		mavenCentral()
		gradlePluginPortal()
		maven("https://maven.fabricmc.net/") { name = "Fabric" }
		maven("https://maven.kikugie.dev/releases") { name = "KikuGie" }
	}
}

plugins {
	id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
	id("dev.kikugie.stonecutter") version "0.10.1"
}

rootProject.name = "transpo"

stonecutter {
	create(rootProject) {
		/** One node per loader and Minecraft version, named like 1.20.1-fabric. */
		fun loader(name: String, vararg versions: String) =
			versions.forEach { version("$it-$name", it).buildscript = "build.$name.gradle.kts" }

		loader("fabric", "1.20.1")
		vcsVersion = "1.20.1-fabric"
	}
}
