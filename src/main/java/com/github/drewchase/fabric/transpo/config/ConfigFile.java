package com.github.drewchase.fabric.transpo.config;

import com.github.drewchase.fabric.transpo.Transpo;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Reads and writes config/transpo.json5. The file explains every value. What it holds beyond our settings is kept, such as
 * settings of a newer version, but not comments.
 */
public final class ConfigFile {
    private static final String NAME = "transpo.json5";
    private static final String LANGUAGE = "/assets/transpo/lang/en_us.json";

    private static Path file;
    /** What was in the file, for the parts that are not ours. */
    private static JsonObject content = new JsonObject();
    /** The text last read or written. Anything else in the file was typed there since. */
    private static String known;
    /** Changed in the game, but not in the file yet, because it could not be written. */
    private static final Set<Setting> unsaved = new HashSet<>();
    private static Map<String, String> texts;

    private ConfigFile() {
    }

    /** Reads the settings while the game starts, and writes the file if it is missing or needs corrections. */
    public static synchronized void start(Path folder) {
        file = folder.resolve(NAME);
        content = new JsonObject();
        known = null;
        unsaved.clear();
        // All settings are missing then, so all of them are written.
        if (!Files.exists(file)) {
            save(List.of());
            return;
        }
        try {
            reload();
        } catch (IOException | JsonParseException e) {
            Transpo.LOGGER.error("Cannot read {}, so Transpo uses its defaults", file, e);
            save(List.of());
        }
    }

    /** Puts a file that cannot be read aside, so nothing typed there is lost. False if that failed, and then it must not be written. */
    private static boolean keepBroken() {
        Path copy = broken();
        try {
            Files.move(file, copy);
        } catch (IOException e) {
            Transpo.LOGGER.error("Cannot rename {}, so it stays as it is", file, e);
            return false;
        }
        Transpo.LOGGER.warn("{} could not be read, so it is kept as {}", file, copy.getFileName());
        return true;
    }

    private static Path broken() {
        Path copy = file.resolveSibling(NAME + ".broken");
        for (int i = 2; Files.exists(copy); i++) copy = file.resolveSibling(NAME + ".broken-" + i);
        return copy;
    }

    /** Reads the file again. Returns what was wrong in it, which is corrected in the file as well. Changes nothing if the file cannot be read. */
    public static synchronized List<String> reload() throws IOException {
        String text = Files.readString(file);
        JsonObject read = parse(text);
        content = read;
        known = text;
        unsaved.clear();
        List<String> corrections = new ArrayList<>();
        List<Setting> corrected = new ArrayList<>();
        Map<Setting, Long> values = new LinkedHashMap<>();
        boolean missing = false;
        for (Setting setting : Settings.all()) {
            JsonElement element = find(read, setting.key());
            if (element == null) {
                missing = true;
                values.put(setting, setting.fallback());
                continue;
            }
            Long value = element.isJsonPrimitive() ? setting.parse(element.getAsString()) : null;
            long used = value == null ? setting.fallback() : setting.clamp(value);
            if (value == null || value != used) {
                corrections.add(setting.key() + ": " + element + " -> " + setting.format(used));
                corrected.add(setting);
            }
            values.put(setting, used);
        }
        for (String correction : corrections) Transpo.LOGGER.warn("Corrected a value in {}: {}", NAME, correction);
        Settings.change(values);
        if (missing || !corrections.isEmpty()) save(corrected);
        return corrections;
    }

    private static JsonObject parse(String text) {
        try {
            // Gson accepts comments here.
            JsonElement root = JsonParser.parseString(text);
            if (root.isJsonObject()) return root.getAsJsonObject();
        } catch (IllegalStateException e) {
            throw new JsonParseException(e);
        }
        throw new JsonParseException("The file does not start with {");
    }

    private static JsonElement find(JsonObject root, String key) {
        JsonElement current = root;
        for (String part : key.split("\\.")) {
            if (current == null || !current.isJsonObject()) return null;
            current = current.getAsJsonObject().get(part);
        }
        return current;
    }

    /**
     * Writes this computer's own values of some settings, and of those that are missing. Whatever else was typed into the file meanwhile
     * stays there, and counts once it is read again. False if that failed, which is logged.
     */
    public static synchronized boolean save(Collection<Setting> changed) {
        if (file == null) return false;
        unsaved.addAll(changed);
        JsonObject updated = content.deepCopy();
        if (Files.exists(file)) {
            try {
                String text = Files.readString(file);
                if (!text.equals(known)) {
                    JsonObject typed = parse(text);
                    // What was typed later counts more than what could not be written before.
                    unsaved.removeIf(setting -> !changed.contains(setting) && !Objects.equals(find(typed, setting.key()), find(content, setting.key())));
                    // From here on this counts as seen, also if writing fails.
                    content = typed;
                    known = text;
                    updated = typed.deepCopy();
                }
            } catch (IOException | JsonParseException e) {
                if (!keepBroken()) return false;
            }
        }
        for (Setting setting : Settings.all()) {
            if (!unsaved.contains(setting) && find(updated, setting.key()) != null) continue;
            JsonObject parent = updated;
            String[] parts = setting.key().split("\\.");
            for (int i = 0; i < parts.length - 1; i++) {
                if (!(parent.get(parts[i]) instanceof JsonObject)) parent.add(parts[i], new JsonObject());
                parent = parent.getAsJsonObject(parts[i]);
            }
            parent.add(parts[parts.length - 1], setting.isSwitch() ? new JsonPrimitive(setting.own() != 0) : new JsonPrimitive(setting.own()));
        }
        Path written = file.resolveSibling(NAME + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            String text = write(updated);
            Files.writeString(written, text);
            // Complete or not at all, even if the game dies meanwhile.
            Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
            known = text;
            unsaved.clear();
        } catch (IOException e) {
            Transpo.LOGGER.error("Cannot write {}", file, e);
            return false;
        }
        content = updated;
        return true;
    }

    private static String write(JsonObject root) {
        StringBuilder out = new StringBuilder();
        comment(out, "", text("config.transpo.file"));
        out.append("{\n");
        Map<String, List<Setting>> groups = Settings.groups();
        List<String> names = order(groups.keySet(), root);
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            List<Setting> group = groups.getOrDefault(name, List.of());
            if (i > 0) out.append('\n');
            if (!group.isEmpty()) {
                comment(out, "  ", text("config.transpo." + name) + ": " + text("config.transpo." + name + ".info"));
                Set<String> explained = new LinkedHashSet<>();
                // The tiers share one explanation, above all of them.
                for (Setting setting : group) if (setting.tier() > 0 && explained.add(setting.text())) comment(out, "  ", "- " + last(setting) + ": " + explain(setting));
            }
            out.append("  ").append(new JsonPrimitive(name)).append(": ");
            element(out, "  ", name, root.get(name));
            out.append(i < names.size() - 1 ? ",\n" : "\n");
        }
        return out.append("}\n").toString();
    }

    private static void element(StringBuilder out, String indent, String path, JsonElement element) {
        if (!(element instanceof JsonObject object)) {
            out.append(element);
            return;
        }
        out.append("{\n");
        String inner = indent + "  ";
        List<String> names = order(Set.of(), object);
        for (int i = 0; i < names.size(); i++) {
            String key = path + "." + names.get(i);
            Setting setting = Settings.find(key);
            if (setting != null && setting.tier() == 0) comment(out, inner, explain(setting));
            out.append(inner).append(new JsonPrimitive(names.get(i))).append(": ");
            element(out, inner, key, object.get(names.get(i)));
            if (i < names.size() - 1) out.append(',');
            if (setting != null) out.append(" // ").append("default: ").append(setting.format(setting.fallback()));
            out.append('\n');
        }
        out.append(indent).append('}');
    }

    /** The names in the order of the settings, then those that are not ours. */
    private static List<String> order(Set<String> first, JsonObject object) {
        Set<String> names = new LinkedHashSet<>(first);
        names.addAll(object.keySet());
        return List.copyOf(names);
    }

    private static String last(Setting setting) {
        return setting.key().substring(setting.key().lastIndexOf('.') + 1);
    }

    private static String explain(Setting setting) {
        String text = text(setting.text() + ".info");
        return setting.isSwitch() ? text : text + " From " + setting.least() + " to " + setting.most() + ".";
    }

    private static void comment(StringBuilder out, String indent, String text) {
        for (String line : text.split("\n")) out.append(indent).append("// ").append(line).append('\n');
    }

    /** The English text for a translation key. Servers do not always load the texts of mods, so this reads them itself. */
    public static synchronized String text(String key) {
        if (texts == null) {
            texts = new LinkedHashMap<>();
            try (InputStream in = ConfigFile.class.getResourceAsStream(LANGUAGE)) {
                if (in != null) {
                    JsonObject all = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> entry : all.entrySet()) texts.put(entry.getKey(), entry.getValue().getAsString());
                }
            } catch (IOException e) {
                Transpo.LOGGER.error("Cannot read the texts of Transpo", e);
            }
        }
        return texts.getOrDefault(key, key);
    }
}
