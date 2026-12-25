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
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
    private static Map<String, String> texts;

    private ConfigFile() {
    }

    /** Reads the settings while the game starts, and writes the file if it is missing or needs corrections. */
    public static synchronized void start(Path folder) {
        file = folder.resolve(NAME);
        if (!Files.exists(file)) {
            save();
            return;
        }
        try {
            reload();
        } catch (IOException | JsonParseException e) {
            Path copy = broken();
            Transpo.LOGGER.error("Cannot read {}, so Transpo uses its defaults. The file is kept as {}", file, copy.getFileName(), e);
            try {
                Files.move(file, copy);
                save();
            } catch (IOException failed) {
                Transpo.LOGGER.error("Cannot rename {}, so it stays as it is", file, failed);
            }
        }
    }

    private static Path broken() {
        Path copy = file.resolveSibling(NAME + ".broken");
        for (int i = 2; Files.exists(copy); i++) copy = file.resolveSibling(NAME + ".broken-" + i);
        return copy;
    }

    /** Reads the file again. Returns what was wrong in it, which is corrected in the file as well. Changes nothing if the file cannot be read. */
    public static synchronized List<String> reload() throws IOException {
        JsonObject read;
        try (Reader reader = Files.newBufferedReader(file)) {
            // Gson accepts comments here.
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) throw new JsonParseException("The file does not start with {");
            read = root.getAsJsonObject();
        } catch (IllegalStateException e) {
            throw new JsonParseException(e);
        }
        content = read;
        List<String> corrections = new ArrayList<>();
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
            if (value == null || value != used) corrections.add(setting.key() + ": " + element + " -> " + setting.format(used));
            values.put(setting, used);
        }
        for (String correction : corrections) Transpo.LOGGER.warn("Corrected a value in {}: {}", NAME, correction);
        Settings.change(values);
        if (missing || !corrections.isEmpty()) save();
        return corrections;
    }

    private static JsonElement find(JsonObject root, String key) {
        JsonElement current = root;
        for (String part : key.split("\\.")) {
            if (current == null || !current.isJsonObject()) return null;
            current = current.getAsJsonObject().get(part);
        }
        return current;
    }

    /** Writes this computer's own values. False if that failed, which is logged. */
    public static synchronized boolean save() {
        if (file == null) return false;
        JsonObject updated = content.deepCopy();
        for (Setting setting : Settings.all()) {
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
            Files.writeString(written, write(updated));
            // Complete or not at all, even if the game dies meanwhile.
            Files.move(written, file, StandardCopyOption.REPLACE_EXISTING);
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
