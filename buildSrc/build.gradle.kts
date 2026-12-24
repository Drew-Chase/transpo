plugins {
	`java-gradle-plugin`
}

gradlePlugin {
	plugins.create("transpo") {
		id = "transpo"
		implementationClass = "transpo.TranspoPlugin"
	}
}

dependencies {
	implementation(localGroovy())
}
