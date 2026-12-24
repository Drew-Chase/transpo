package transpo;

import groovy.json.JsonOutput;
import groovy.json.JsonSlurper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/**
 * Turns our recipes, loot tables, advancements and tags, which are written for 1.20.1, into data that every version can read.
 * Each version ignores what it does not know, so most files simply say everything in the old and in the new way. The few that
 * would need the same place for both are in the overlays that pack.mcmeta lists.
 */
@CacheableTask
public abstract class ConvertData extends DefaultTask {
	/** Folders that lost their plural in 1.21. */
	private static final Map<String, String> SINGULAR = Map.of("recipes", "recipe", "loot_tables", "loot_table", "advancements", "advancement");
	private static final Map<String, String> SINGULAR_TAGS = Map.of("items", "item", "blocks", "block", "entity_types", "entity_type", "fluids", "fluid");
	/** For 1.20.5 and 1.20.6, and for 1.21 and 1.21.1. */
	private static final String OVERLAY_1_20_5 = "transpo_1_20_5", OVERLAY_1_21 = "transpo_1_21";

	@InputDirectory
	@PathSensitive(PathSensitivity.RELATIVE)
	public abstract DirectoryProperty getSource();

	@OutputDirectory
	public abstract DirectoryProperty getOutput();

	@TaskAction
	public void convert() throws IOException {
		Path source = getSource().get().getAsFile().toPath();
		Path output = getOutput().get().getAsFile().toPath();
		GameFiles.delete(output);
		List<Path> files;
		try (Stream<Path> found = Files.walk(source)) {
			files = found.filter(Files::isRegularFile).toList();
		}
		for (Path file : files) {
			String[] parts = source.relativize(file).toString().replace('\\', '/').split("/");
			String old = String.join("/", parts), folder = parts[1];
			parts[1] = SINGULAR.getOrDefault(folder, folder);
			if (folder.equals("tags")) parts[2] = SINGULAR_TAGS.getOrDefault(parts[2], parts[2]);
			String now = String.join("/", parts);
			Path root = output.resolve("data");
			switch (folder) {
				case "recipes" -> {
					Map<String, Object> recipe = map(read(file));
					if (recipe.get("result") instanceof Map<?, ?>) {
						Map<String, Object> result = map(recipe.get("result"));
						result.put("id", result.get("item"));
					}
					write(root.resolve(old), recipe);
					write(output.resolve(OVERLAY_1_21).resolve("data").resolve(now), recipe);
					ingredients(recipe);
					write(root.resolve(now), recipe);
				}
				case "loot_tables" -> {
					write(root.resolve(old), read(file));
					Object loot = components(read(file));
					write(output.resolve(OVERLAY_1_20_5).resolve("data").resolve(old), loot);
					write(root.resolve(now), typed(loot));
				}
				case "advancements" -> {
					write(root.resolve(old), read(file));
					Map<String, Object> advancement = map(read(file));
					advancement(advancement);
					write(root.resolve(now), advancement);
				}
				default -> {
					write(root.resolve(old), read(file));
					write(root.resolve(now), read(file));
				}
			}
		}
	}

	private static Object read(Path file) throws IOException {
		return new JsonSlurper().parseText(Files.readString(file));
	}

	private static void write(Path file, Object json) throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, JsonOutput.toJson(json));
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object value) {
		return (Map<String, Object>) value;
	}

	/** Ingredients became plain text in 1.21.2: an item, or a tag after a #. */
	private static void ingredients(Map<String, Object> recipe) {
		if (recipe.get("key") instanceof Map<?, ?>) map(recipe.get("key")).replaceAll((key, value) -> ingredient(value));
		if (recipe.get("ingredient") != null) recipe.put("ingredient", ingredient(recipe.get("ingredient")));
		if (recipe.get("ingredients") instanceof List<?> list) recipe.put("ingredients", list.stream().map(ConvertData::ingredient).toList());
	}

	private static Object ingredient(Object value) {
		if (value instanceof List<?> list) return list.stream().map(ConvertData::ingredient).toList();
		if (!(value instanceof Map<?, ?>)) return value;
		Object tag = map(value).get("tag");
		return tag == null ? map(value).get("item") : "#" + tag;
	}

	/** Since 26.3 an unlocked recipe is one of several. */
	private static void advancement(Map<String, Object> advancement) {
		for (Object criterion : map(advancement.get("criteria")).values()) {
			if (!"minecraft:recipe_unlocked".equals(map(criterion).get("trigger"))) continue;
			Map<String, Object> conditions = map(map(criterion).get("conditions"));
			conditions.put("recipes", conditions.get("recipe"));
		}
	}

	/** Since 26.3 an entry has one condition and one modifier next to each other, instead of lists of conditions and functions. */
	private static Object typed(Object value) {
		if (value instanceof List<?> list) return list.stream().map(ConvertData::typed).toList();
		if (!(value instanceof Map<?, ?>)) return value;
		Map<String, Object> converted = new LinkedHashMap<>();
		map(value).forEach((key, element) -> {
			converted.put(key, typed(element));
			if (key.equals("conditions")) {
				if (((List<?>) element).size() != 1) throw new IllegalArgumentException("Only one condition can be converted: " + value);
				converted.put("condition", named(((List<?>) element).get(0), "condition"));
			}
			if (key.equals("functions")) converted.put("modifier", ((List<?>) element).stream().map(function -> named(function, "function")).toList());
		});
		return converted;
	}

	/** What a condition or function is, was its own key and is now its type. */
	private static Object named(Object value, String key) {
		Map<String, Object> converted = new LinkedHashMap<>(map(value));
		converted.put("type", converted.remove(key));
		return converted;
	}

	/** What a block keeps is part of the data that {@code ModBlockEntity} gives to its item since 1.20.5. */
	private static Object components(Object value) {
		if (value instanceof List<?> list) return new ArrayList<>(list.stream().map(ConvertData::components).toList());
		if (!(value instanceof Map<?, ?>)) return value;
		if ("minecraft:copy_nbt".equals(map(value).get("function"))) {
			Map<String, Object> copy = new LinkedHashMap<>();
			copy.put("function", "minecraft:copy_components");
			copy.put("source", "block_entity");
			copy.put("include", List.of("minecraft:block_entity_data"));
			return copy;
		}
		map(value).replaceAll((key, element) -> components(element));
		return value;
	}
}
