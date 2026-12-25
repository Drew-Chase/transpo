package transpo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.file.Directory;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.bundling.Jar;
import org.gradle.api.tasks.compile.JavaCompile;
import org.gradle.jvm.toolchain.JavaLanguageVersion;
import org.gradle.jvm.toolchain.JavaToolchainService;
import org.gradle.language.jvm.tasks.ProcessResources;

/** What the builds of all loaders have in common. Each target is a project named like 1.20.1-fabric. */
public class TranspoPlugin implements Plugin<Project> {
	/** The first version Transpo ran on. Its worlds must survive an update to any newer one. */
	private static final String OLD_WORLD = "1.20.1";
	/** Compiles all targets, so the same source gives the same class. Newer than any version of Minecraft needs. */
	private static final int COMPILER = 25;
	private static final List<String> OURS = List.of("compileJava", "compileTestJava");

	@Override
	public void apply(Project project) {
		project.getPluginManager().apply("java-library");
		int dash = project.getName().lastIndexOf('-');
		String minecraft = project.getName().substring(0, dash);
		String loader = project.getName().substring(dash + 1);
		int java = java(minecraft);
		var layout = project.getRootProject().getLayout().getProjectDirectory();

		SourceSetContainer sources = project.getExtensions().getByType(SourceSetContainer.class);
		// Forge and NeoForge share their code. NeoForge began as a copy of Forge.
		String folder = loader.equals("fabric") ? "fabric" : "forge";
		// Declared below the target itself, because Stonecutter finds the shared folder from there and processes it.
		var own = project.getLayout().getProjectDirectory();
		share(sources, "main", own.dir("src/" + folder));
		share(sources, "test", own.dir("src/" + folder + "Test"));

		project.getExtensions().getByType(JavaPluginExtension.class).getToolchain().getLanguageVersion().set(JavaLanguageVersion.of(java));
		// Newer versions of Minecraft and their libraries need more than the Java 17 that our classes are compiled for.
		project.getExtensions().getByType(JavaPluginExtension.class).disableAutoTargetJvm();
		// Not all tasks of this kind, because some loaders also compile Minecraft with one.
		project.getTasks().withType(JavaCompile.class).matching(task -> OURS.contains(task.getName())).configureEach(task -> {
			task.getOptions().setEncoding("UTF-8");
			// Moving to another version shows all problems at once.
			task.getOptions().getCompilerArgs().addAll(List.of("-Xmaxerrs", "2000"));
			// One jar holds the classes for all versions, and the oldest ones run on Java 17.
			task.getOptions().getRelease().set(17);
			task.getJavaCompiler().set(project.getExtensions().getByType(JavaToolchainService.class).compilerFor(spec -> spec.getLanguageVersion().set(JavaLanguageVersion.of(COMPILER))));
			// A target that fails to build must not keep the report of its last run.
			task.mustRunAfter(":testAllClear", ":testClientsClear");
		});
		project.getTasks().withType(ProcessResources.class).configureEach(task -> {
			List<String> targets = FlatJar.sorted(allTargets(project));
			Map<String, Object> values = Map.of("version", project.getVersion().toString(),
				"oldest", FlatJar.minecraft(targets.get(0)), "newest", FlatJar.minecraft(targets.get(targets.size() - 1)),
				"mixins", mixins(minecraft),
				"clientMixins", clientMixins(loader, minecraft));
			task.getInputs().properties(values);
			task.filesMatching(List.of("fabric.mod.json", "transpo.mixins.json", "META-INF/*.toml"), file -> file.expand(values));
		});
		var data = project.getTasks().register("convertData", ConvertData.class, task -> {
			task.getSource().set(layout.dir("src/main/resources/data"));
			task.getOutput().set(project.getLayout().getBuildDirectory().dir("generated/data"));
		});
		var items = project.getTasks().register("itemDefinitions", ItemDefinitions.class, task -> {
			task.getModels().set(layout.dir("src/main/resources/assets/transpo/models/item"));
			task.getOutput().set(project.getLayout().getBuildDirectory().dir("generated/items"));
		});
		sources.getByName("main").getResources().exclude("data/**");
		project.getTasks().named("processResources", ProcessResources.class, task -> {
			task.from(data);
			task.from(items, spec -> spec.into("assets/transpo/items"));
		});
		project.getTasks().named("jar", Jar.class, jar -> {
			jar.from(layout.file("LICENSE"), spec -> spec.rename(name -> name + "_transpo"));
			jar.from(layout.file("LICENSE_owo-lib"));
		});
		// The tests are a mod of their own, so they run next to the real jar on a real server.
		project.getTasks().register("testJar", Jar.class, jar -> {
			jar.from(sources.getByName("test").getOutput());
			jar.getArchiveClassifier().set("test-dev");
			jar.getDestinationDirectory().set(project.getLayout().getBuildDirectory().dir("devlibs"));
		});
		var tests = project.getTasks().register("flatTestJar", RelocateTests.class, task -> {
			task.dependsOn(":flatJar");
			task.getTarget().set(project.getName());
			task.getNames().set(layout.dir("build/flat/names"));
			task.getOutput().set(project.getLayout().getBuildDirectory().file("flat/transpo-tests-" + project.getName() + ".jar"));
		});
		// JUnit cannot start a Minecraft server. testServer runs the checks instead.
		project.getTasks().named("test", task -> task.setEnabled(false));

		var providers = project.getProviders();
		/* Each server takes about 2 GB, so only a few run at once. */
		var slots = project.getGradle().getSharedServices().registerIfAbsent("testServerSlots", Slots.class,
			spec -> spec.getMaxParallelUsages().set(providers.gradleProperty("testServers").map(Integer::parseInt).orElse(6)));
		var toolchains = project.getExtensions().getByType(JavaToolchainService.class);
		project.getTasks().withType(ServerTest.class).configureEach(task -> {
			task.setGroup("verification");
			task.getLauncher().set(toolchains.launcherFor(spec -> spec.getLanguageVersion().set(JavaLanguageVersion.of(java))));
			task.getMods().from(tests, project.getRootProject().getTasks().named("flatJar", FlatJar.class).flatMap(FlatJar::getOutput));
			task.getEula().set(providers.gradleProperty("eula").map("true"::equals)
				.orElse(providers.fileContents(layout.file("run/eula.txt")).getAsText().map(text -> text.contains("eula=true")))
				.orElse(false));
			task.getServers().set(layout.dir(".gradle/test-servers"));
			task.getGameVersion().set(minecraft);
			task.usesService(slots);
		});
		project.getTasks().register("testServer", ServerTest.class, task -> {
			task.setDescription("Runs the server checks for this version on a real server");
			task.getTarget().set(project.getName());
			task.getPort().set(25700 + allTargets(project).stream().sorted().toList().indexOf(project.getName()));
			task.getReport().set(project.getLayout().getBuildDirectory().file("reports/server.txt"));
			if (compare(minecraft, OLD_WORLD) <= 0) return;
			task.dependsOn(":" + OLD_WORLD + "-fabric:saveWorld");
			task.getOldWorlds().from(layout.file("versions/" + OLD_WORLD + "-fabric/build/worlds/" + OLD_WORLD + ".zip"));
		});
		if (project.getName().equals(OLD_WORLD + "-fabric")) project.getTasks().register("saveWorld", ServerTest.class, task -> {
			task.setDescription("Keeps the world of the server checks, which newer versions open in theirs");
			task.getTarget().set("world-of-" + OLD_WORLD);
			task.getPort().set(25699);
			task.getReport().set(project.getLayout().getBuildDirectory().file("reports/world.txt"));
			task.getSavedWorld().set(project.getLayout().getBuildDirectory().file("worlds/" + OLD_WORLD + ".zip"));
		});
		/* Jars of other mods, for testWithMods and for clients. */
		var others = providers.gradleProperty("with").map(jars -> project.fileTree(jars, files -> files.include("*.jar"))).orElse(project.fileTree("no-mods"));
		project.getTasks().register("testWithMods", ServerTest.class, task -> {
			task.setDescription("Runs our blocks next to pipes and cables of other mods. Needs -Pwith=<folder with their jars>");
			task.getTarget().set("mods-on-" + project.getName());
			task.getPort().set(25600 + allTargets(project).stream().sorted().toList().indexOf(project.getName()));
			task.getReport().set(project.getLayout().getBuildDirectory().file("reports/mods.txt"));
			task.getMode().set("mods");
			task.getMods().from(others);
		});
		/* Each of these starts three clients. */
		var clients = project.getGradle().getSharedServices().registerIfAbsent("testClientSlots", Slots.class,
			spec -> spec.getMaxParallelUsages().set(providers.gradleProperty("testClients").map(Integer::parseInt).orElse(2)));
		project.getTasks().register("testClient", ClientTest.class, task -> {
			task.setGroup("verification");
			task.setDescription("Opens every screen for this version in real clients and takes pictures");
			task.getTarget().set(project.getName());
			task.getMinecraft().set(minecraft);
			task.getLoader().set(loader);
			task.getParts().set(providers.gradleProperty("parts").orElse("items,blocks,portals").map(parts -> List.of(parts.split(","))));
			task.getMods().from(tests, project.getRootProject().getTasks().named("flatJar", FlatJar.class).flatMap(FlatJar::getOutput));
			task.getMods().from(others);
			task.getPrefix().set(providers.gradleProperty("clientPrefix").map(prefix -> List.of(prefix.split(" "))).orElse(List.of()));
			task.getMemory().set(providers.gradleProperty("testMemory").orElse("2G"));
			task.getLauncher().set(toolchains.launcherFor(spec -> spec.getLanguageVersion().set(JavaLanguageVersion.of(java))));
			task.getInstalled().set(layout.dir(".gradle/test-minecraft"));
			task.getGames().set(layout.dir(".gradle/test-clients"));
			task.getPictures().set(project.getLayout().getBuildDirectory().dir("reports/pictures"));
			task.getReport().set(project.getLayout().getBuildDirectory().file("reports/client.txt"));
			task.usesService(clients);
			if (project.getName().equals(OLD_WORLD + "-fabric")) return;
			task.dependsOn(":" + OLD_WORLD + "-fabric:testClient");
			task.getReference().from(layout.dir("versions/" + OLD_WORLD + "-fabric/build/reports/pictures"));
		});
	}

	/** Also those that are not set up in this build. See settings.gradle.kts. */
	@SuppressWarnings("unchecked")
	private static List<String> allTargets(Project project) {
		return (List<String>) project.getGradle().getExtensions().getExtraProperties().get("targets");
	}

	private static String mixins(String minecraft) {
		List<String> names = new ArrayList<>();
		if (compare(minecraft, "1.20.5") >= 0) names.add("SavedBlockItemsMixin");
		if (compare(minecraft, "1.21") >= 0 && compare(minecraft, "1.21.2") < 0) names.add("ChunkUnloadMixin");
		if (compare(minecraft, "1.21.5") >= 0) names.add("ChunkMixin");
		return quoted(names);
	}

	private static String quoted(List<String> names) {
		return names.stream().map(name -> '"' + name + '"').collect(java.util.stream.Collectors.joining(", "));
	}

	private static String clientMixins(String loader, String minecraft) {
		List<String> names = new ArrayList<>();
		if (loader.equals("fabric")) {
			names.addAll(List.of("DevWindowTitleMixin", "MouseHandlerMixin"));
			if (compare(minecraft, "1.21.9") >= 0) names.add("LevelMixin");
		} else if (loader.equals("forge")) {
			if (compare(minecraft, "1.20.5") >= 0) names.add("HudMixin");
			if (compare(minecraft, "1.21.2") >= 0) names.add("LevelMixin");
		}
		return quoted(names);
	}

	/** Compares versions such as 1.20.1 and 26.4 by their numbers. */
	static int compare(String first, String second) {
		String[] a = first.split("\\."), b = second.split("\\.");
		for (int i = 0; i < Math.max(a.length, b.length); i++) {
			int difference = (i < a.length ? Integer.parseInt(a[i]) : 0) - (i < b.length ? Integer.parseInt(b[i]) : 0);
			if (difference != 0) return difference;
		}
		return 0;
	}

	/** The Java version a Minecraft version runs on. */
	public static int java(String minecraft) {
		return compare(minecraft, "26") >= 0 ? 25 : compare(minecraft, "1.20.5") >= 0 ? 21 : 17;
	}

	/** Adds the folder of a loader to the code that all loaders share. Stonecutter processes every folder of a source set. */
	private static void share(SourceSetContainer sources, String shared, Directory folder) {
		sources.named(shared, set -> {
			set.getJava().srcDir(folder.dir("java"));
			set.getResources().srcDir(folder.dir("resources"));
		});
	}
}
