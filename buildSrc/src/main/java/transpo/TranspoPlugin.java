package transpo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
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
		share(sources, "main", layout.dir("src/" + folder));
		share(sources, "test", layout.dir("src/" + folder + "Test"));

		project.getExtensions().getByType(JavaPluginExtension.class).getToolchain().getLanguageVersion().set(JavaLanguageVersion.of(java));
		project.getTasks().withType(JavaCompile.class).configureEach(task -> {
			task.getOptions().setEncoding("UTF-8");
			task.getOptions().getRelease().set(java);
			// A target that fails to build must not keep the report of its last run.
			task.mustRunAfter(":testAllClear", ":testClientsClear");
		});
		project.getTasks().withType(ProcessResources.class).configureEach(task -> {
			Map<String, Object> values = Map.of("version", project.getVersion().toString(), "minecraft", minecraft);
			task.getInputs().properties(values);
			// Design drafts, not used by the game.
			task.exclude("references/**");
			task.filesMatching(List.of("fabric.mod.json", "META-INF/*.toml"), file -> file.expand(values));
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
		// JUnit cannot start a Minecraft server. testServer runs the checks instead.
		project.getTasks().named("test", task -> task.setEnabled(false));

		var providers = project.getProviders();
		/* Each server takes about 2 GB, so only a few run at once. */
		var slots = project.getGradle().getSharedServices().registerIfAbsent("testServerSlots", Slots.class,
			spec -> spec.getMaxParallelUsages().set(providers.gradleProperty("testServers").map(Integer::parseInt).orElse(6)));
		var toolchains = project.getExtensions().getByType(JavaToolchainService.class);
		project.getTasks().register("testServer", ServerTest.class, task -> {
			task.setGroup("verification");
			task.setDescription("Runs the server checks for this version on a real server");
			task.getTarget().set(project.getName());
			task.getPort().set(25700 + new ArrayList<>(new TreeSet<>(project.getRootProject().getChildProjects().keySet())).indexOf(project.getName()));
			task.getLauncher().set(toolchains.launcherFor(spec -> spec.getLanguageVersion().set(JavaLanguageVersion.of(java))));
			task.getEula().set(providers.gradleProperty("eula").map("true"::equals)
				.orElse(providers.fileContents(layout.file("run/eula.txt")).getAsText().map(text -> text.contains("eula=true")))
				.orElse(false));
			task.getServers().set(layout.dir(".gradle/test-servers"));
			task.getReport().set(project.getLayout().getBuildDirectory().file("reports/server.txt"));
			task.usesService(slots);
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
			task.getPrefix().set(providers.gradleProperty("clientPrefix").map(prefix -> List.of(prefix.split(" "))).orElse(List.of()));
			task.getMemory().set(providers.gradleProperty("testMemory").orElse("2G"));
			task.getLauncher().set(toolchains.launcherFor(spec -> spec.getLanguageVersion().set(JavaLanguageVersion.of(java))));
			task.getInstalled().set(layout.dir(".gradle/test-minecraft"));
			task.getGames().set(layout.dir(".gradle/test-clients"));
			task.getPictures().set(project.getLayout().getBuildDirectory().dir("reports/pictures"));
			task.getReport().set(project.getLayout().getBuildDirectory().file("reports/client.txt"));
			task.usesService(clients);
		});
	}

	/** The Java version a Minecraft version runs on. */
	public static int java(String minecraft) {
		String[] parts = minecraft.split("\\.");
		if (Integer.parseInt(parts[0]) >= 26) return 25;
		int minor = Integer.parseInt(parts[1]);
		int patch = parts.length > 2 ? Integer.parseInt(parts[2]) : 0;
		return minor > 20 || minor == 20 && patch >= 5 ? 21 : 17;
	}

	/** Adds the folder of a loader to the code that all loaders share. Stonecutter processes every folder of a source set. */
	private static void share(SourceSetContainer sources, String shared, Directory folder) {
		sources.named(shared, set -> {
			set.getJava().srcDir(folder.dir("java"));
			set.getResources().srcDir(folder.dir("resources"));
		});
	}
}
