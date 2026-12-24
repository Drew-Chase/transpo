package transpo;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.gradle.api.GradleException;

/**
 * Installs and starts Minecraft clients the way the official launcher does, in a folder of their own. The versions share their
 * libraries and assets there. Players sign in with the launcher, the tests play offline.
 */
final class Launcher {
	private static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
	private static final String ASSETS = "https://resources.download.minecraft.net/";

	private final Path root;
	private final String java;

	Launcher(Path root, String java) {
		this.root = root;
		this.java = java;
	}

	/** Installs a version with a loader and returns the name of what to start. One at a time, because the folder is shared. */
	String install(String minecraft, String loader, String loaderVersion, String installer) throws IOException, InterruptedException {
		synchronized (Launcher.class) {
			Files.createDirectories(root);
			vanilla(minecraft);
			return loader.equals("fabric") ? fabric(minecraft, loaderVersion) : forge(minecraft, installer);
		}
	}

	private Path versionFile(String version) {
		return root.resolve("versions").resolve(version).resolve(version + ".json");
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object value) {
		return (Map<String, Object>) value;
	}

	@SuppressWarnings("unchecked")
	private static List<Object> list(Object value) {
		return value == null ? List.of() : (List<Object>) value;
	}

	private void vanilla(String version) throws IOException, InterruptedException {
		Path marker = root.resolve("versions").resolve(version).resolve("complete");
		if (Files.exists(marker)) return;
		Path manifest = root.resolve("version_manifest.json");
		GameFiles.download(MANIFEST, manifest);
		String url = list(map(GameFiles.json(manifest)).get("versions")).stream().map(Launcher::map).filter(entry -> entry.get("id").equals(version))
			.map(entry -> entry.get("url").toString()).findFirst().orElseThrow(() -> new GradleException("Unknown Minecraft version " + version));
		GameFiles.download(url, versionFile(version));
		Map<String, Object> json = map(GameFiles.json(versionFile(version)));
		Map<String, String> files = new LinkedHashMap<>();
		files.put("versions/" + version + "/" + version + ".jar", map(map(json.get("downloads")).get("client")).get("url").toString());
		for (Object library : list(json.get("libraries"))) {
			if (!allowed(map(library).get("rules"))) continue;
			for (Map<String, Object> artifact : artifacts(map(library))) files.put("libraries/" + artifact.get("path"), artifact.get("url").toString());
		}
		Map<String, Object> index = map(json.get("assetIndex"));
		Path indexFile = root.resolve("assets/indexes/" + index.get("id") + ".json");
		GameFiles.download(index.get("url").toString(), indexFile);
		for (Object asset : map(map(GameFiles.json(indexFile)).get("objects")).values()) {
			String hash = map(asset).get("hash").toString();
			String path = hash.substring(0, 2) + "/" + hash;
			files.put("assets/objects/" + path, ASSETS + path);
		}
		downloadAll(files);
		Files.writeString(marker, "");
	}

	private void downloadAll(Map<String, String> files) throws IOException, InterruptedException {
		ExecutorService pool = Executors.newFixedThreadPool(16);
		try {
			List<Future<?>> downloads = new ArrayList<>();
			files.forEach((path, url) -> downloads.add(pool.submit(() -> GameFiles.downloadOnce(url, root.resolve(path)))));
			for (Future<?> download : downloads) download.get();
		} catch (java.util.concurrent.ExecutionException e) {
			throw new IOException(e.getCause());
		} finally {
			pool.shutdownNow();
		}
	}

	/** The library itself, and its native files for this system in the format of old versions. */
	private static List<Map<String, Object>> artifacts(Map<String, Object> library) {
		List<Map<String, Object>> artifacts = new ArrayList<>();
		if (library.get("downloads") == null) return artifacts;
		Map<String, Object> downloads = map(library.get("downloads"));
		if (downloads.get("artifact") != null) artifacts.add(map(downloads.get("artifact")));
		Object natives = library.get("natives") == null ? null : map(library.get("natives")).get(system());
		if (natives != null) artifacts.add(map(map(downloads.get("classifiers")).get(natives.toString().replace("${arch}", "64"))));
		return artifacts;
	}

	private String fabric(String minecraft, String loader) throws IOException, InterruptedException {
		String name = "fabric-loader-" + loader + "-" + minecraft;
		GameFiles.downloadOnce("https://meta.fabricmc.net/v2/versions/loader/" + minecraft + "/" + loader + "/profile/json", versionFile(name));
		Map<String, String> files = new LinkedHashMap<>();
		for (Object library : list(map(GameFiles.json(versionFile(name))).get("libraries"))) {
			String path = path(map(library).get("name").toString());
			files.put("libraries/" + path, map(library).get("url") + path);
		}
		downloadAll(files);
		return name;
	}

	/** Forge and NeoForge build their files on the computer of the player, so their own installer has to do it. */
	private String forge(String minecraft, String installer) throws IOException, InterruptedException {
		String file = installer.substring(installer.lastIndexOf('/') + 1);
		Path marker = root.resolve("installers").resolve(file + ".txt");
		if (Files.exists(marker)) return Files.readString(marker);
		Path jar = GameFiles.downloadOnce(installer, root.resolve("installers").resolve(file));
		Path profiles = root.resolve("launcher_profiles.json");
		if (!Files.exists(profiles)) Files.writeString(profiles, "{\"profiles\":{}}");
		List<String> before = versions();
		GameFiles.install(List.of(java, "-jar", jar.toString(), "--installClient", root.toString()), root.resolve("installers"), root.resolve("installers").resolve(file + ".log"));
		List<String> added = new ArrayList<>(versions());
		added.removeAll(before);
		if (added.size() != 1) throw new GradleException("The installer " + file + " added these versions: " + added);
		String name = added.get(0);
		// The launcher does this too, and the loader skips the game's jar by this name.
		Files.copy(root.resolve("versions").resolve(minecraft).resolve(minecraft + ".jar"), root.resolve("versions").resolve(name).resolve(name + ".jar"));
		Files.writeString(marker, name);
		return name;
	}

	private List<String> versions() {
		String[] names = root.resolve("versions").toFile().list();
		return names == null ? List.of() : List.of(names);
	}

	/** The command that starts an installed version in a folder. */
	List<String> command(String version, Path game, List<String> jvm, List<String> arguments) throws IOException {
		Map<String, Object> json = map(GameFiles.json(versionFile(version)));
		Map<String, Object> parent = json.get("inheritsFrom") == null ? Map.of() : map(GameFiles.json(versionFile(json.get("inheritsFrom").toString())));
		Path natives = game.resolve("natives");
		Files.createDirectories(natives);
		// A loader's version of a library replaces the one of the game.
		Map<String, String> classpath = new LinkedHashMap<>();
		for (Map<String, Object> source : List.of(json, parent)) for (Object entry : list(source.get("libraries"))) {
			Map<String, Object> library = map(entry);
			if (!allowed(library.get("rules"))) continue;
			String name = library.get("name").toString();
			String[] parts = name.split("@")[0].split(":");
			String key = parts[0] + ":" + parts[1] + (parts.length > 3 ? ":" + parts[3] : "");
			if (library.get("natives") != null) {
				for (Map<String, Object> artifact : artifacts(library)) if (artifact.get("path").toString().contains("natives")) unpack(root.resolve("libraries/" + artifact.get("path")), natives);
				if (map(library.get("downloads")).get("artifact") == null) continue;
			}
			Path file = root.resolve("libraries").resolve(path(name));
			if (Files.exists(file)) classpath.putIfAbsent(key, file.toString());
		}
		Path jar = root.resolve("versions").resolve(version).resolve(version + ".jar");
		if (!Files.exists(jar)) jar = root.resolve("versions/" + json.get("inheritsFrom") + "/" + json.get("inheritsFrom") + ".jar");
		List<String> paths = new ArrayList<>(classpath.values());
		paths.add(jar.toString());

		Map<String, String> values = new LinkedHashMap<>();
		values.put("natives_directory", natives.toString());
		values.put("launcher_name", "transpo-tests");
		values.put("launcher_version", "1");
		values.put("classpath", String.join(File.pathSeparator, paths));
		values.put("classpath_separator", File.pathSeparator);
		values.put("library_directory", root.resolve("libraries").toString());
		values.put("version_name", version);
		values.put("version_type", "release");
		values.put("game_directory", game.toString());
		values.put("assets_root", root.resolve("assets").toString());
		values.put("assets_index_name", map(parent.getOrDefault("assetIndex", json.get("assetIndex"))).get("id").toString());
		values.put("auth_player_name", "dev");
		values.put("auth_uuid", "00000000000000000000000000000000");
		values.put("auth_access_token", "0");
		values.put("clientid", "0");
		values.put("auth_xuid", "0");
		values.put("user_type", "legacy");

		List<String> command = new ArrayList<>(List.of(java));
		command.addAll(jvm);
		// Forge 1.20.3 looks for the libraries in the game folder, where the normal launcher has them.
		if (version.startsWith("1.20.3-forge")) command.add("-DlibraryDirectory=" + root.resolve("libraries"));
		for (Map<String, Object> source : List.of(parent, json)) command.addAll(arguments(source, "jvm", values));
		command.add(json.get("mainClass").toString());
		for (Map<String, Object> source : List.of(parent, json)) command.addAll(arguments(source, "game", values));
		command.addAll(arguments);
		return command;
	}

	private static List<String> arguments(Map<String, Object> version, String kind, Map<String, String> values) {
		List<String> arguments = new ArrayList<>();
		if (version.get("arguments") == null) return arguments;
		for (Object entry : list(map(version.get("arguments")).get(kind))) {
			Object value = entry;
			if (entry instanceof Map<?, ?> conditional) {
				if (!allowed(conditional.get("rules"))) continue;
				value = conditional.get("value");
			}
			for (Object argument : value instanceof List<?> several ? several : List.of(value)) {
				String text = argument.toString();
				for (Map.Entry<String, String> replacement : values.entrySet()) text = text.replace("${" + replacement.getKey() + "}", replacement.getValue());
				arguments.add(text);
			}
		}
		return arguments;
	}

	private static String system() {
		String name = System.getProperty("os.name").toLowerCase();
		return name.startsWith("windows") ? "windows" : name.startsWith("mac") ? "osx" : "linux";
	}

	/** Rules that ask for a feature of the launcher, such as a demo, never apply. */
	private static boolean allowed(Object rules) {
		if (rules == null) return true;
		boolean allowed = false;
		for (Object entry : list(rules)) {
			Map<String, Object> rule = map(entry);
			if (rule.get("features") != null) continue;
			Map<String, Object> os = rule.get("os") == null ? Map.of() : map(rule.get("os"));
			if (os.get("name") != null && !os.get("name").equals(system())) continue;
			if (os.get("arch") != null && !System.getProperty("os.arch").equals(os.get("arch"))) continue;
			if (os.get("version") != null && !System.getProperty("os.version").matches(os.get("version") + ".*")) continue;
			allowed = "allow".equals(rule.get("action"));
		}
		return allowed;
	}

	/** The place of a library: group:name:version[:classifier][@extension]. */
	private static String path(String name) {
		String[] at = name.split("@");
		String[] parts = at[0].split(":");
		return parts[0].replace('.', '/') + "/" + parts[1] + "/" + parts[2] + "/" + parts[1] + "-" + parts[2]
			+ (parts.length > 3 ? "-" + parts[3] : "") + "." + (at.length > 1 ? at[1] : "jar");
	}

	private static void unpack(Path jar, Path folder) throws IOException {
		try (InputStream in = Files.newInputStream(jar); ZipInputStream zip = new ZipInputStream(in)) {
			for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
				if (entry.isDirectory() || entry.getName().startsWith("META-INF")) continue;
				// Only the name, so an entry can never end up outside the folder.
				Path target = folder.resolve(Path.of(entry.getName()).getFileName().toString());
				if (!Files.exists(target)) Files.copy(zip, target);
			}
		}
	}
}
