plugins {
	`java-gradle-plugin`
}

gradlePlugin {
	plugins.create("transpo") {
		id = "transpo"
		implementationClass = "transpo.TranspoPlugin"
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation(localGroovy())
	implementation("org.ow2.asm:asm-commons:9.10.1")
}
