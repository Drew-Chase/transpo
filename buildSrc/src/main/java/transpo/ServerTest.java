package transpo;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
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
	private static final Pattern RESULT = Pattern.compile("RIG DONE passed=(\\d+) failed=(\\d+)");
	private static final int TIMEOUT_MINUTES = 6;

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
		Result checks = start(server, "");
		Result reload = checks.done ? start(server, "restart") : new Result(false, 0, 0, List.of());
		boolean passed = checks.succeeded() && reload.succeeded();
		String line = (passed ? "passed: " : "failed: ") + "checks " + checks + ", restart " + reload;
		Files.writeString(report, line + "\n");
		getLogger().lifecycle("{} {}", getTarget().get(), line);
		if (passed) return;
		List<String> problems = new ArrayList<>(checks.problems);
		problems.addAll(reload.problems);
		throw new GradleException(getTarget().get() + " " + line + "\n" + String.join("\n", problems)
			+ "\nLogs: " + server.resolve("checks.log") + " and " + server.resolve("restart.log"));
	}

	private String java() {
		return getLauncher().get().getExecutablePath().getAsFile().toString();
	}

	private void install(Path server) throws IOException, InterruptedException {
		Path marker = server.resolve("installed.txt");
		String url = getInstallerUrl().get();
		String wanted = url + " " + getInstallerArguments().get();
		if (Files.exists(marker) && Files.readString(marker).equals(wanted)) return;
		delete(server);
		Files.createDirectories(server);
		Path installer = server.resolve("installer.jar");
		download(url, installer);
		List<String> command = new ArrayList<>(List.of(java(), "-jar", installer.toString()));
		for (String argument : getInstallerArguments().get().split(" ")) command.add(argument.replace("@dir@", server.toString()));
		Path log = server.resolve("install.log");
		Process process = new ProcessBuilder(command).directory(server.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
		if (!await(process, TIMEOUT_MINUTES) || process.exitValue() != 0) throw new GradleException("Could not install " + getTarget().get() + ", see " + log);
		Files.writeString(server.resolve("eula.txt"), "eula=true\n");
		Files.writeString(marker, wanted);
	}

	private static void download(String url, Path file) throws IOException {
		URLConnection connection = URI.create(url).toURL().openConnection();
		connection.setConnectTimeout(30_000);
		connection.setReadTimeout(60_000);
		Path part = file.resolveSibling(file.getFileName() + ".part");
		try (InputStream in = connection.getInputStream()) {
			Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
		}
		Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Every run starts from an empty world and exactly the mods under test. */
	private void reset(Path server) throws IOException {
		for (String name : List.of("world", "mods", "config", ".cache", "logs", "crash-reports")) delete(server.resolve(name));
		Files.createDirectories(server.resolve("mods"));
		for (var mod : getMods()) Files.copy(mod.toPath(), server.resolve("mods").resolve(mod.getName()), StandardCopyOption.REPLACE_EXISTING);
		Files.writeString(server.resolve("user_jvm_args.txt"), "-Xmx2G\n");
		Files.writeString(server.resolve("server.properties"), String.join("\n",
			"server-ip=127.0.0.1", "server-port=" + getPort().get(), "online-mode=false", "level-type=minecraft\\:flat",
			"generate-structures=false", "view-distance=4",
			"max-tick-time=-1", "sync-chunk-writes=false", "") );
	}

	private Result start(Path server, String mode) throws IOException, InterruptedException {
		Path log = server.resolve(mode.isEmpty() ? "checks.log" : mode + ".log");
		List<String> command = new ArrayList<>(List.of(java(), "-Xmx2G", "-Dtranspo.test=" + mode));
		command.addAll(arguments(server));
		command.add("nogui");
		Process process = new ProcessBuilder(command).directory(server.toFile()).redirectErrorStream(true).redirectOutput(log.toFile())
			.redirectInput(ProcessBuilder.Redirect.PIPE).start();
		boolean ended = await(process, TIMEOUT_MINUTES);
		List<String> problems = new ArrayList<>();
		if (!ended) problems.add("The server did not stop after " + TIMEOUT_MINUTES + " minutes");
		boolean done = false;
		int passed = 0, failed = 0;
		for (String line : Files.readString(log).split("\n")) {
			Matcher result = RESULT.matcher(line);
			if (result.find()) {
				done = true;
				passed = Integer.parseInt(result.group(1));
				failed = Integer.parseInt(result.group(2));
			}
			if (line.contains("RIG FAIL")) problems.add(line.substring(line.indexOf("RIG FAIL")));
		}
		if (!done) problems.add("The checks did not finish, see " + log);
		return new Result(done && ended, passed, failed, problems);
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
		return List.of("-jar", "fabric-server-launch.jar");
	}

	private static boolean await(Process process, int minutes) throws InterruptedException {
		try {
			if (process.waitFor(minutes, TimeUnit.MINUTES)) return true;
		} finally {
			// Also reached when Gradle is cancelled, so no server is left behind.
			if (process.isAlive()) {
				process.descendants().forEach(ProcessHandle::destroyForcibly);
				process.destroyForcibly().waitFor(20, TimeUnit.SECONDS);
			}
		}
		return false;
	}

	private static void delete(Path path) throws IOException {
		if (!Files.exists(path)) return;
		Files.walkFileTree(path, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				Files.delete(file);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult postVisitDirectory(Path directory, IOException failure) throws IOException {
				Files.delete(directory);
				return FileVisitResult.CONTINUE;
			}
		});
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
