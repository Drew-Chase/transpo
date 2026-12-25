package transpo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Nested;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.jvm.toolchain.JavaLauncher;
import org.gradle.work.DisableCachingByDefault;

/** Opens every screen in a real, installed client with the finished jar, and takes pictures. The parts run at the same time. */
@DisableCachingByDefault(because = "Starts clients")
public abstract class ClientTest extends DefaultTask {
	private static final Pattern RESULT = Pattern.compile("RIG DONE passed=(\\d+) failed=(\\d+)");
	/** What the game logs about models and textures it cannot find. */
	private static final Pattern MISSING = Pattern.compile("(?i)(missing|unable to|could not|failed to|using missing).*transpo[:/].*");
	private static final int TIMEOUT_MINUTES = 10;
	/** How much of its log is shown if a client never finished. */
	private static final int LAST_LINES = 40;

	@Input
	public abstract Property<String> getTarget();

	@Input
	public abstract Property<String> getMinecraft();

	/** fabric, forge or neoforge. */
	@Input
	public abstract Property<String> getLoader();

	/** Only for Fabric, which needs no installer. */
	@Input
	@Optional
	public abstract Property<String> getLoaderVersion();

	@Input
	@Optional
	public abstract Property<String> getInstallerUrl();

	@Input
	public abstract ListProperty<String> getParts();

	/** Goes before the command, for example to run the game without showing a window. */
	@Input
	public abstract ListProperty<String> getPrefix();

	@Input
	public abstract Property<String> getMemory();

	@InputFiles
	@PathSensitive(PathSensitivity.NAME_ONLY)
	public abstract ConfigurableFileCollection getMods();

	@Nested
	public abstract Property<JavaLauncher> getLauncher();

	/** Installed clients are kept here between runs. */
	@Internal
	public abstract DirectoryProperty getInstalled();

	@Internal
	public abstract DirectoryProperty getGames();

	/** The same pictures from another version, to compare with. */
	@InputFiles
	@PathSensitive(PathSensitivity.NONE)
	public abstract ConfigurableFileCollection getReference();

	@OutputDirectory
	public abstract DirectoryProperty getPictures();

	@OutputFile
	public abstract RegularFileProperty getReport();

	@TaskAction
	public void run() throws IOException, InterruptedException {
		Path report = getReport().get().getAsFile().toPath();
		Files.createDirectories(report.getParent());
		Files.writeString(report, "failed: did not finish\n");
		Path pictures = getPictures().get().getAsFile().toPath();
		GameFiles.delete(pictures);
		Files.createDirectories(pictures);
		Launcher launcher = new Launcher(getInstalled().get().getAsFile().toPath(), getLauncher().get().getExecutablePath().getAsFile().toString());
		String version = launcher.install(getMinecraft().get(), getLoader().get(), getLoaderVersion().getOrElse(""), getInstallerUrl().getOrElse(""));
		List<CompletableFuture<Result>> running = new ArrayList<>();
		for (String part : getParts().get()) running.add(CompletableFuture.supplyAsync(() -> play(launcher, version, part, pictures), task -> new Thread(task, "client " + part).start()));
		int passed = 0, failed = 0;
		List<String> problems = new ArrayList<>();
		for (CompletableFuture<Result> part : running) {
			Result result = part.join();
			passed += result.passed;
			failed += result.failed;
			problems.addAll(result.problems);
		}
		for (var reference : getReference()) problems.addAll(Pictures.compare(pictures, reference.toPath()));
		String line = (problems.isEmpty() && failed == 0 ? "passed: " : "failed: ") + "screens " + passed + "/" + (passed + failed);
		Files.writeString(report, line + "\n");
		getLogger().lifecycle("{} {}", getTarget().get(), line);
		if (!line.startsWith("passed")) throw new GradleException(getTarget().get() + " " + line + "\n" + String.join("\n", problems));
	}

	private Result play(Launcher launcher, String version, String part, Path pictures) {
		try {
			Path game = getGames().get().getAsFile().toPath().resolve(getTarget().get()).resolve(part);
			GameFiles.delete(game);
			Files.createDirectories(game.resolve("mods"));
			for (var mod : getMods()) Files.copy(mod.toPath(), game.resolve("mods").resolve(mod.getName()), StandardCopyOption.REPLACE_EXISTING);
			Files.writeString(game.resolve("options.txt"), String.join("\n", "onboardAccessibility:false", "pauseOnLostFocus:false", "tutorialStep:none",
				"renderDistance:6", "guiScale:2", "maxFps:60", "soundCategory_master:0.0", ""));
			List<String> command = new ArrayList<>(getPrefix().get());
			command.addAll(launcher.command(version, game, List.of("-Xmx" + getMemory().get(), "-Dtranspo.test=client", "-Dtranspo.part=" + part), List.of("--width", "1920", "--height", "1080")));
			Path log = game.resolve("client.log");
			Process process = new ProcessBuilder(command).directory(game.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
			boolean ended = GameFiles.await(process, TIMEOUT_MINUTES);
			Path shots = game.resolve("screenshots");
			if (Files.isDirectory(shots)) try (Stream<Path> files = Files.list(shots)) {
				for (Path shot : files.toList()) Files.copy(shot, pictures.resolve(shot.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			}
			return result(part, log, ended);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new Result(0, 1, List.of(part + ": interrupted"));
		}
	}

	private static Result result(String part, Path log, boolean ended) throws IOException {
		int passed = 0, failed = 0;
		boolean done = false;
		List<String> problems = new ArrayList<>();
		List<String> lines = List.of(Files.readString(log).split("\n"));
		for (String line : lines) {
			Matcher result = RESULT.matcher(line);
			if (result.find()) {
				done = true;
				passed = Integer.parseInt(result.group(1));
				failed = Integer.parseInt(result.group(2));
			}
			if (line.contains("RIG FAIL")) problems.add(part + ": " + line.substring(line.indexOf("RIG FAIL")));
			else if (MISSING.matcher(line).find()) problems.add(part + ": " + line);
		}
		if (!ended) problems.add(part + ": the client did not stop after " + TIMEOUT_MINUTES + " minutes, see " + log);
		else if (!done) problems.add(part + ": the client did not finish, see " + log);
		// The log stays on the computer that ran the test, which is gone after a run on GitHub.
		if (!ended || !done) for (String line : lines.subList(Math.max(0, lines.size() - LAST_LINES), lines.size())) problems.add(part + "> " + line);
		return new Result(passed, done ? failed : failed + 1, problems);
	}

	private record Result(int passed, int failed, List<String> problems) {
	}
}
