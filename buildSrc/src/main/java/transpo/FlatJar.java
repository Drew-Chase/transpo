package transpo;

import groovy.json.JsonSlurper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Puts the jars of all targets into one, without jars inside it.
 *
 * <p>Two targets share a class if it is the same in both, and so is everything of ours that it uses. Each shared class exists once,
 * in {@code common} if several loaders use it, otherwise in the package of the oldest version that does, such as
 * {@code fabric.v1_20_1}. {@code transpo.builds} tells {@code common.Builds} where each version starts.
 */
@CacheableTask
public abstract class FlatJar extends DefaultTask {
	private static final String BASE = Relocation.BASE;
	private static final String MIXINS = BASE + "mixin/";
	/** These start the mod, so they stay where they are and must be the same everywhere. */
	private static final List<String> FIXED = List.of(BASE + "common/", BASE + "fabric/", BASE + "forge/", BASE + "neoforge/");
	/** Only for development. */
	private static final Set<String> LEFT_OUT = Set.of("DevWindowTitleMixin");
	/** The jar must also load on Java 17, and old loaders read every class in it. */
	private static final int JAVA_17 = 61;

	/** The targets, oldest first. */
	@Input
	public abstract ListProperty<String> getTargets();

	/** Their jars, in the same order. */
	@InputFiles
	@PathSensitive(PathSensitivity.NAME_ONLY)
	public abstract ConfigurableFileCollection getJars();

	@Input
	public abstract Property<String> getVersion();

	@OutputFile
	public abstract RegularFileProperty getOutput();

	/** For each target, where its classes went. The tests need this to find them. */
	@OutputDirectory
	public abstract DirectoryProperty getNames();

	/** One class as one target has it. */
	private static final class Version {
		private final String name;
		private final byte[] bytes;
		private final Set<String> uses = new TreeSet<>();
		private String label;

		private Version(String name, byte[] bytes) {
			this.name = name;
			this.bytes = bytes;
			// Written again without its own order of constants, so only the content counts.
			byte[] plain = Relocation.apply(bytes, used -> {
				if (used.startsWith(BASE) && !used.equals(name)) uses.add(used);
				return used;
			}, false);
			label = hash(name.getBytes(StandardCharsets.UTF_8), plain);
		}
	}

	@TaskAction
	public void merge() throws IOException {
		List<String> targets = getTargets().get();
		List<Path> jars = getJars().getFiles().stream().map(java.io.File::toPath).toList();
		if (targets.size() != jars.size()) throw new GradleException("There are " + targets.size() + " targets, but " + jars.size() + " jars");
		Map<String, byte[]> output = new TreeMap<>();
		List<Map<String, Version>> all = new ArrayList<>();
		List<List<List<String>>> mixins = new ArrayList<>();
		for (int i = 0; i < jars.size(); i++) {
			Map<String, Version> classes = new TreeMap<>();
			for (Map.Entry<String, byte[]> file : Relocation.read(jars.get(i)).entrySet()) {
				String path = file.getKey();
				if (path.equals("transpo.mixins.json")) mixins.add(mixins(file.getValue()));
				else if (!path.endsWith(".class")) resource(output, targets.get(i), path, file.getValue());
				else {
					String name = path.substring(0, path.length() - ".class".length());
					if (!name.startsWith(BASE)) throw new GradleException(targets.get(i) + " has a class that is not ours: " + name);
					if (file.getValue()[7] != JAVA_17) throw new GradleException(targets.get(i) + " was not compiled for Java 17: " + name);
					if (FIXED.stream().anyMatch(name::startsWith)) resource(output, targets.get(i), path, Relocation.apply(file.getValue(), used -> used, false));
					else if (!LEFT_OUT.contains(name.substring(name.lastIndexOf('/') + 1))) classes.put(name, new Version(name, file.getValue()));
				}
			}
			all.add(classes);
		}
		label(all);

		Map<String, List<Integer>> users = new HashMap<>();
		for (int i = 0; i < all.size(); i++) for (Version version : all.get(i).values()) users.computeIfAbsent(version.label, label -> new ArrayList<>()).add(i);
		StringBuilder table = new StringBuilder();
		Path names = getNames().get().getAsFile().toPath();
		GameFiles.delete(names);
		Files.createDirectories(names);
		for (int i = 0; i < all.size(); i++) {
			Map<String, String> moved = new LinkedHashMap<>();
			for (Version version : all.get(i).values()) moved.put(version.name, place(version.name, users.get(version.label), targets));
			for (Version version : all.get(i).values()) {
				if (users.get(version.label).get(0) == i) output.put(moved.get(version.name) + ".class", Relocation.apply(version.bytes, used -> moved.getOrDefault(used, used), true));
			}
			List<String> lines = new ArrayList<>();
			moved.forEach((from, to) -> lines.add(from + " " + to));
			Files.write(names.resolve(targets.get(i) + ".txt"), lines);
			table.append(loader(targets.get(i))).append(' ').append(minecraft(targets.get(i)))
				.append(' ').append(moved.get(BASE + "platform/LoaderBuild").replace('/', '.'));
			for (List<String> kind : mixins.get(i)) {
				String list = String.join(",", kind.stream().filter(name -> !LEFT_OUT.contains(name)).map(name -> moved.get(MIXINS + name).substring(MIXINS.length()).replace('/', '.')).toList());
				table.append(' ').append(list.isEmpty() ? "-" : list);
			}
			table.append('\n');
		}
		output.put("transpo.builds", table.toString().getBytes(StandardCharsets.UTF_8));
		output.put("transpo.mixins.json", """
			{
			  "required": true,
			  "package": "com.github.drewchase.fabric.transpo.mixin",
			  "plugin": "com.github.drewchase.fabric.transpo.common.MixinPicker",
			  "compatibilityLevel": "JAVA_17",
			  "mixins": [],
			  "injectors": {
			    "defaultRequire": 1
			  },
			  "overwrites": {
			    "requireAnnotations": true
			  }
			}
			""".getBytes(StandardCharsets.UTF_8));
		output.put("META-INF/MANIFEST.MF", ("Manifest-Version: 1.0\r\nImplementation-Title: Transpo\r\nImplementation-Version: " + getVersion().get()
			+ "\r\nMixinConfigs: transpo.mixins.json\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		complete(output);
		Path jar = getOutput().get().getAsFile().toPath();
		Relocation.write(jar, output);
		long classes = output.keySet().stream().filter(path -> path.endsWith(".class")).count();
		getLogger().lifecycle("{}: {} classes for {} targets, {} MB", jar.getFileName(), classes, targets.size(), Math.round(Files.size(jar) / 1e5) / 10.0);
	}

	/** A class that is missing would only show when a player needs it. */
	private static void complete(Map<String, byte[]> output) {
		Set<String> missing = new TreeSet<>();
		output.forEach((path, bytes) -> {
			if (!path.endsWith(".class")) return;
			Relocation.apply(bytes, used -> {
				if (used.startsWith(BASE) && !output.containsKey(used + ".class")) missing.add(used + " for " + path);
				return used;
			}, false);
		});
		if (!missing.isEmpty()) throw new GradleException("The jar lacks classes that it uses:\n" + String.join("\n", missing));
	}

	/**
	 * Gives the same label to classes that are the same including everything of ours that they use. Classes use each other in circles,
	 * so all start with a label for their own content, and labels are told apart further until nothing changes.
	 */
	private static void label(List<Map<String, Version>> all) {
		for (int before = 0; ; ) {
			Set<String> labels = new HashSet<>();
			for (Map<String, Version> classes : all) for (Version version : classes.values()) labels.add(version.label);
			if (labels.size() == before) return;
			before = labels.size();
			Map<Version, String> next = new HashMap<>();
			for (Map<String, Version> classes : all) for (Version version : classes.values()) {
				List<byte[]> parts = new ArrayList<>(List.of(version.label.getBytes(StandardCharsets.UTF_8)));
				for (String used : version.uses) if (classes.containsKey(used)) parts.add(classes.get(used).label.getBytes(StandardCharsets.UTF_8));
				next.put(version, hash(parts.toArray(byte[][]::new)));
			}
			next.forEach((version, label) -> version.label = label);
		}
	}

	/** Where a class goes that these targets share. */
	private static String place(String name, List<Integer> users, List<String> targets) {
		String first = targets.get(users.get(0));
		String build = loader(first) + "/v" + minecraft(first).replace('.', '_');
		// Mixins need a package without other classes.
		if (name.startsWith(MIXINS)) return MIXINS + build + name.substring(MIXINS.length() - 1);
		boolean mixed = users.stream().map(user -> loader(targets.get(user))).distinct().count() > 1;
		if (users.size() == targets.size() && targets.size() > 1) build = "common";
		else if (mixed) build = "common/" + loader(first) + "_" + minecraft(first).replace('.', '_');
		return BASE + build + "/" + name.substring(BASE.length());
	}

	private void resource(Map<String, byte[]> output, String target, String path, byte[] bytes) {
		if (path.startsWith("META-INF/MANIFEST") || path.equals("fernflower_abstract_parameter_names.txt")) return;
		byte[] other = output.putIfAbsent(path, bytes);
		if (other != null && !Arrays.equals(other, bytes)) throw new GradleException(path + " of " + target + " differs from the one of an older target");
	}

	@SuppressWarnings("unchecked")
	private static List<List<String>> mixins(byte[] config) {
		Map<String, Object> json = (Map<String, Object>) new JsonSlurper().parse(config);
		return List.of((List<String>) json.get("mixins"), (List<String>) json.get("client"));
	}

	private static String hash(byte[]... parts) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			for (byte[] part : parts) {
				digest.update(part);
				digest.update((byte) 0);
			}
			return HexFormat.of().formatHex(digest.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String loader(String target) {
		return target.substring(target.lastIndexOf('-') + 1);
	}

	static String minecraft(String target) {
		return target.substring(0, target.lastIndexOf('-'));
	}

	/** Oldest first, and Fabric before Forge before NeoForge. */
	public static List<String> sorted(Iterable<String> targets) {
		List<String> sorted = new ArrayList<>();
		targets.forEach(sorted::add);
		sorted.sort(Comparator.comparing(FlatJar::minecraft, TranspoPlugin::compare).thenComparing(FlatJar::loader));
		return sorted;
	}
}
