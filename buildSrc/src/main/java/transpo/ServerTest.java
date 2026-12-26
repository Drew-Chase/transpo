package transpo;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Nested;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.jvm.toolchain.JavaLauncher;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;

/**
 * Runs the server checks on a real, installed server: the same loader, folder and jar that a player uses.
 * The first run plays every check and stops the server, the second one loads that world again.
 */
@DisableCachingByDefault(because = "Starts a server")
public abstract class ServerTest extends DefaultTask {
	/** What the game logs about recipes, tags and other data of ours that it cannot load. */
	private static final Pattern OUR_DATA = Pattern.compile("(ERROR|WARN)[^\\]]*\\].*(\\btranspo:|\\(from transpo|\\btranspo_|Error (loading|saving) saved data)", Pattern.CASE_INSENSITIVE);

	private static final Pattern RESULT = Pattern.compile("RIG DONE passed=(\\d+) failed=(\\d+)");
	private static final int TIMEOUT_MINUTES = 6;
	/** Minecraft 26.1 also saves everything when it starts, so only what comes after the checks counts. */
	private static final Pattern SAVED = Pattern.compile("RIG DONE[\\s\\S]*All dimensions are saved");

	/** The target, such as 1.20.1-fabric. */
	@Input
	public abstract Property<String> getTarget();

	@Input
	public abstract Property<String> getInstallerUrl();

	/** Installer arguments, separated by spaces. {@code @dir@} stands for the server folder. */
	@Input
	public abstract Property<String> getInstallerArguments();

	@Input
	public abstract Property<Integer> getPort();

	@InputFiles
	@PathSensitive(PathSensitivity.NAME_ONLY)
	public abstract ConfigurableFileCollection getMods();

	@Input
	public abstract Property<String> getGameVersion();

	/** If set, the task only plays the checks and puts their world here, for {@link #getOldWorlds()} of newer versions. */
	@Optional
	@OutputFile
	public abstract RegularFileProperty getSavedWorld();

	/** Worlds of older versions, named like 1.20.1.zip. Each must still be complete after the update to this version. */
	@InputFiles
	@PathSensitive(PathSensitivity.NAME_ONLY)
	public abstract ConfigurableFileCollection getOldWorlds();

	/** If set, the task plays only the checks of this mode, once. */
	@Optional
	@Input
	public abstract Property<String> getMode();

	@Nested
	public abstract Property<JavaLauncher> getLauncher();

	/** Whether the person running the tests accepted Minecraft's EULA. The servers refuse to start without it. */
	@Input
	public abstract Property<Boolean> getEula();

	/** Installed servers are kept here between runs. */
	@Internal
	public abstract DirectoryProperty getServers();

	@OutputFile
	public abstract RegularFileProperty getReport();

	@TaskAction
	public void run() throws IOException, InterruptedException {
		if (!getEula().get()) throw new GradleException("The tests start Minecraft servers, which needs your agreement to the EULA (https://aka.ms/MinecraftEULA). "
			+ "If you agree, set eula=true in run/eula.txt or pass -Peula=true.");
		Path report = getReport().get().getAsFile().toPath();
		Files.createDirectories(report.getParent());
		Files.writeString(report, "failed: did not finish\n");
		Path server = getServers().get().getAsFile().toPath().resolve(getTarget().get());
		install(server);
		reset(server);
		if (getMode().isPresent()) {
			Result result = start(server, getMode().get(), "checks");
			String line = (result.succeeded() ? "passed: " : "failed: ") + "checks " + result;
			Files.writeString(report, line + "\n");
			getLogger().lifecycle("{} {}", getTarget().get(), line);
			if (!result.succeeded()) throw new GradleException(getTarget().get() + " " + line + "\n" + String.join("\n", result.problems) + "\nLogs: " + server);
			return;
		}
		Result checks = start(server, "", "checks");
		if (getSavedWorld().isPresent()) {
			if (!checks.succeeded()) throw new GradleException("The checks failed, so their world was not saved: " + checks + "\n" + String.join("\n", checks.problems));
			GameFiles.zip(server, getSavedWorld().get().getAsFile().toPath(), file -> file.startsWith("world/") && !file.endsWith("session.lock") || file.startsWith("expect"));
			Files.writeString(report, "passed: checks " + checks + "\n");
			return;
		}
		Result reload = checks.done ? start(server, "restart", "restart") : new Result(false, 0, 0, List.of());
		boolean passed = checks.succeeded() && reload.succeeded();
		StringBuilder results = new StringBuilder("checks " + checks + ", restart " + reload);
		List<String> problems = new ArrayList<>(checks.problems);
		problems.addAll(reload.problems);
		for (var file : getOldWorlds().getFiles().stream().sorted().toList()) {
			String version = file.getName().replace(".zip", "");
			if (TranspoPlugin.compare(version, getGameVersion().get()) >= 0) continue;
			GameFiles.delete(server.resolve("world"));
			GameFiles.unzip(file.toPath(), server);
			Result update = start(server, "restart", "from-" + version);
			passed &= update.succeeded();
			problems.addAll(update.problems);
			results.append(", world of ").append(version).append(' ').append(update);
		}
		String line = (passed ? "passed: " : "failed: ") + results;
		Files.writeString(report, line + "\n");
		getLogger().lifecycle("{} {}", getTarget().get(), line);
		if (passed) return;
		throw new GradleException(getTarget().get() + " " + line + "\n" + String.join("\n", problems)
			+ "\nLogs: " + server);
	}

	private String java() {
		return getLauncher().get().getExecutablePath().getAsFile().toString();
	}

	private void install(Path server) throws IOException, InterruptedException {
		Path marker = server.resolve("installed.txt");
		String url = getInstallerUrl().get();
		String wanted = url + " " + getInstallerArguments().get();
		if (Files.exists(marker) && Files.readString(marker).equals(wanted)) return;
		GameFiles.delete(server);
		Files.createDirectories(server);
		Path installer = server.resolve("installer.jar");
		GameFiles.download(url, installer);
		List<String> command = new ArrayList<>(List.of(java(), "-jar", installer.toString()));
		for (String argument : getInstallerArguments().get().split(" ")) command.add(argument.replace("@dir@", server.toString()));
		GameFiles.install(command, server, server.resolve("install.log"));
		Files.writeString(server.resolve("eula.txt"), "eula=true\n");
		Files.writeString(marker, wanted);
	}

	/** Every run starts from an empty world and exactly the mods under test. An operator that a stopped run left would switch on the spawn protection. */
	private void reset(Path server) throws IOException {
		for (String name : List.of("world", "mods", "config", ".cache", "logs", "crash-reports", "ops.json")) GameFiles.delete(server.resolve(name));
		Files.createDirectories(server.resolve("mods"));
		for (var mod : getMods()) Files.copy(mod.toPath(), server.resolve("mods").resolve(mod.getName()), StandardCopyOption.REPLACE_EXISTING);
		Files.writeString(server.resolve("user_jvm_args.txt"), "-Xmx2G\n");
		Files.writeString(server.resolve("server.properties"), String.join("\n",
			"server-ip=127.0.0.1", "server-port=" + getPort().get(), "online-mode=false", "level-type=" + (TranspoPlugin.compare(getGameVersion().get(), "1.19") >= 0 ? "minecraft\\:flat" : "flat"),
			"generate-structures=false", "view-distance=4",
			"max-tick-time=-1", "sync-chunk-writes=false", "") );
	}

	private Result start(Path server, String mode, String name) throws IOException, InterruptedException {
		Path log = server.resolve(name + ".log");
		List<String> command = new ArrayList<>(List.of(java(), "-Xmx2G", "-Dtranspo.test=" + mode));
		command.addAll(arguments(server));
		command.add("nogui");
		Process process = new ProcessBuilder(command).directory(server.toFile()).redirectErrorStream(true).redirectOutput(log.toFile())
			.redirectInput(ProcessBuilder.Redirect.PIPE).start();
		boolean ended = GameFiles.await(process, TIMEOUT_MINUTES, log, SAVED);
		List<String> problems = new ArrayList<>();
		if (!ended && SAVED.matcher(Files.readString(log)).find()) {
			// Forge 1.21 sometimes leaves a thread of its own behind. Our code starts none.
			getLogger().lifecycle("{} saved its world in {}, but its process did not end by itself", getTarget().get(), name);
			ended = true;
		}
		if (!ended) problems.add("The server did not stop after " + TIMEOUT_MINUTES + " minutes");
		boolean done = false;
		int passed = 0, failed = 0, broken = 0;
		for (String line : Files.readString(log).split("\n")) {
			Matcher result = RESULT.matcher(line);
			if (result.find()) {
				done = true;
				passed = Integer.parseInt(result.group(1));
				failed = Integer.parseInt(result.group(2));
			}
			// Before 1.20.5 the update of old items says this about blocks of mods, and leaves their contents alone.
			// And 26.1 that it leaves our files where they were. Our own code moves them.
			// NeoForge 1.20.5 misses the packs of all mods at first, its own too, and then loads them.
			if (OUR_DATA.matcher(line).find() && !line.contains("Missing data pack mod:") && !line.contains("Unable to resolve BlockEntity") && !line.contains("Failed to delete directory")) {
				broken++;
				problems.add("Data did not load: " + line);
			}
			if (line.contains("RIG FAIL")) problems.add(line.substring(line.indexOf("RIG FAIL")));
		}
		if (!done) problems.add("The checks did not finish, see " + log);
		return new Result(done && ended, passed, failed + broken, problems);
	}

	/** What starts the server: a jar, or the argument file newer Forge and NeoForge servers come with. */
	private static List<String> arguments(Path server) throws IOException {
		Path libraries = server.resolve("libraries");
		for (String vendor : List.of("net/minecraftforge/forge", "net/neoforged/neoforge")) {
			if (!Files.isDirectory(libraries.resolve(vendor))) continue;
			try (DirectoryStream<Path> versions = Files.newDirectoryStream(libraries.resolve(vendor))) {
				String name = System.getProperty("os.name").startsWith("Windows") ? "win_args.txt" : "unix_args.txt";
				for (Path version : versions) if (Files.exists(version.resolve(name))) return List.of("@" + server.relativize(version.resolve(name)));
			}
		}
		// Forge 1.20.3 comes with nothing but a jar.
		try (DirectoryStream<Path> shims = Files.newDirectoryStream(server, "forge-*-shim.jar")) {
			for (Path shim : shims) return List.of("-jar", shim.getFileName().toString());
		}
		return List.of("-jar", "fabric-server-launch.jar");
	}

	private record Result(boolean done, int passed, int failed, List<String> problems) {
		boolean succeeded() {
			return done && failed == 0 && passed > 0;
		}

		@Override
		public String toString() {
			return done ? passed + "/" + (passed + failed) : "did not finish";
		}
	}
}
