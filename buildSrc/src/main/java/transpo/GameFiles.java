package transpo;

import java.util.stream.Stream;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import groovy.json.JsonSlurper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.gradle.api.GradleException;

/** Downloads and processes, for the tests that run real servers and clients. */
final class GameFiles {
	private static final int ATTEMPTS = 3;

	private GameFiles() {
	}

	static void download(String url, Path file) throws IOException {
		Files.createDirectories(file.getParent());
		// Its own name, because two targets can want the same file at the same time.
		Path part = Files.createTempFile(file.getParent(), "download", ".part");
		for (int attempt = 1; ; attempt++) {
			try {
				URLConnection connection = URI.create(url).toURL().openConnection();
				connection.setConnectTimeout(30_000);
				connection.setReadTimeout(60_000);
				try (InputStream in = connection.getInputStream()) {
					Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
				}
				Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
				return;
			} catch (IOException e) {
				if (attempt < ATTEMPTS) continue;
				Files.deleteIfExists(part);
				throw new IOException("Could not download " + url, e);
			}
		}
	}

	static Path downloadOnce(String url, Path file) throws IOException {
		if (!Files.exists(file)) download(url, file);
		return file;
	}

	static Object json(Path file) throws IOException {
		return new JsonSlurper().parseText(Files.readString(file));
	}

	/** Runs a loader's installer. */
	static void install(List<String> command, Path folder, Path log) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
		if (!await(process, 6) || process.exitValue() != 0) throw new GradleException("The installation failed, see " + log);
	}

	static boolean await(Process process, int minutes) throws InterruptedException {
		try {
			if (process.waitFor(minutes, TimeUnit.MINUTES)) return true;
		} finally {
			// Also reached when Gradle is cancelled, so no game is left behind.
			if (process.isAlive()) {
				process.descendants().forEach(ProcessHandle::destroyForcibly);
				process.destroyForcibly().waitFor(20, TimeUnit.SECONDS);
			}
		}
		return false;
	}

	/** Like {@link #await}, but only waits a while longer once the log says that the game is done. False if it was still running then. */
	static boolean await(Process process, int minutes, Path log, Pattern done) throws InterruptedException, IOException {
		long end = System.nanoTime() + TimeUnit.MINUTES.toNanos(minutes);
		try {
			while (System.nanoTime() < end) {
				if (process.waitFor(2, TimeUnit.SECONDS)) return true;
				if (done.matcher(Files.readString(log)).find()) return process.waitFor(30, TimeUnit.SECONDS);
			}
		} finally {
			await(process, 0);
		}
		return false;
	}

	static void delete(Path path) throws IOException {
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

	/** Packs the files of a folder whose path in it is wanted. */
	static void zip(Path folder, Path zip, Predicate<String> wanted) throws IOException {
		Files.createDirectories(zip.getParent());
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip)); Stream<Path> files = Files.walk(folder)) {
			for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
				String name = folder.relativize(file).toString().replace('\\', '/');
				if (!wanted.test(name)) continue;
				out.putNextEntry(new ZipEntry(name));
				Files.copy(file, out);
			}
		}
	}

	static void unzip(Path zip, Path folder) throws IOException {
		try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
			for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				Path file = folder.resolve(entry.getName()).normalize();
				if (!file.startsWith(folder)) throw new IOException("Entry outside of the folder: " + entry.getName());
				if (entry.isDirectory()) continue;
				Files.createDirectories(file.getParent());
				Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
			}
		}
	}
}
