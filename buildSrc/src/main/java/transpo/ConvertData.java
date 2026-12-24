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
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

/** Turns our recipes, loot tables, advancements and tags, which are written for 1.20.1, into the form another version reads. */
@CacheableTask
public abstract class ConvertData extends DefaultTask {
	/** Folders that lost their plural in 1.21. */
	private static final Map<String, String> SINGULAR = Map.of("recipes", "recipe", "loot_tables", "loot_table", "advancements", "advancement");
	private static final Map<String, String> SINGULAR_TAGS = Map.of("items", "item", "blocks", "block", "entity_types", "entity_type", "fluids", "fluid");

	@InputDirectory
	@PathSensitive(PathSensitivity.RELATIVE)
	public abstract DirectoryProperty getSource();

	@Input
	public abstract Property<String> getMinecraft();

	@OutputDirectory
	public abstract DirectoryProperty getOutput();

	private boolean since(String version) {
		return TranspoPlugin.compare(getMinecraft().get(), version) >= 0;
	}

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
			String folder = parts[1];
			if (since("1.21")) {
				parts[1] = SINGULAR.getOrDefault(folder, folder);
				if (folder.equals("tags")) parts[2] = SINGULAR_TAGS.getOrDefault(parts[2], parts[2]);
			}
			Object json = new JsonSlurper().parseText(Files.readString(file));
			switch (folder) {
				case "recipes" -> recipe(map(json));
				case "loot_tables" -> json = since("26.3") ? typed(loot(json)) : loot(json);
				case "advancements" -> advancement(map(json));
				default -> {
				}
			}
			Path target = output.resolve(String.join("/", parts));
			Files.createDirectories(target.getParent());
			Files.writeString(target, JsonOutput.toJson(json));
		}
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> map(Object value) {
		return (Map<String, Object>) value;
	}

	private void recipe(Map<String, Object> recipe) {
		if (since("1.21.2")) ingredients(recipe);
		if (!since("1.20.5") || !(recipe.get("result") instanceof Map<?, ?>)) return;
		Map<String, Object> result = map(recipe.get("result"));
		result.put("id", result.remove("item"));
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
	private void advancement(Map<String, Object> advancement) {
		if (!since("26.3")) return;
		for (Object criterion : map(advancement.get("criteria")).values()) {
			if (!"minecraft:recipe_unlocked".equals(map(criterion).get("trigger"))) continue;
			Map<String, Object> conditions = map(map(criterion).get("conditions"));
			conditions.put("recipes", conditions.remove("recipe"));
		}
	}

	/** Since 26.3 an entry has one condition and one function, and both name their kind as a type. */
	private static Object typed(Object value) {
		if (value instanceof List<?> list) return list.stream().map(ConvertData::typed).toList();
		if (!(value instanceof Map<?, ?>)) return value;
		Map<String, Object> converted = new LinkedHashMap<>();
		map(value).forEach((key, element) -> {
			switch (key) {
				case "conditions" -> converted.put("condition", only(element));
				case "functions" -> converted.put("modifier", element instanceof List<?> list && list.size() == 1 ? typed(list.get(0)) : typed(element));
				case "condition", "function" -> converted.put("type", element);
				default -> converted.put(key, typed(element));
			}
		});
		return converted;
	}

	private static Object only(Object value) {
		if (!(value instanceof List<?> list) || list.size() != 1) throw new IllegalArgumentException("Only one condition can be converted: " + value);
		return typed(list.get(0));
	}

	/** What a block keeps is part of the data that {@code ModBlockEntity} gives to its item since 1.20.5. */
	private Object loot(Object value) {
		if (!since("1.20.5")) return value;
		if (value instanceof List<?> list) {
			List<Object> converted = new ArrayList<>();
			for (Object element : list) converted.add(loot(element));
			return converted;
		}
		if (!(value instanceof Map<?, ?>)) return value;
		if ("minecraft:copy_nbt".equals(map(value).get("function"))) {
			Map<String, Object> copy = new LinkedHashMap<>();
			copy.put("function", "minecraft:copy_components");
			copy.put("source", "block_entity");
			copy.put("include", List.of("minecraft:block_entity_data"));
			return copy;
		}
		map(value).replaceAll((key, element) -> loot(element));
		return value;
	}
}
