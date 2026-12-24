package com.github.drewchase.fabric.transpo.common;

import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Finds the build for the loader and the version of Minecraft that are running. The released jar holds all of them, each in
 * packages of its own, and lists them in a table. Without that table there is only the one that was just compiled.
 * This runs before Minecraft exists, so it must not use any class of the game, and none of a loader by name.
 */
public final class Builds {
    /** One line per build: loader, version, the class that starts it, its mixins, and those for clients only. */
    private static final String TABLE = "/transpo.builds";
    private static final String NONE = "-";

    private static @Nullable Build current;

    private Builds() {
    }

    public static synchronized Build current() {
        if (current == null) current = create();
        return current;
    }

    private static Build create() {
        String base = Builds.class.getPackageName();
        String name = base.substring(0, base.lastIndexOf('.')) + ".platform.LoaderBuild";
        List<Entry> entries = entries();
        if (!entries.isEmpty()) {
            Entry entry = find(entries);
            if (entry == null) throw new IllegalStateException(unsupported(entries));
            name = entry.start;
        }
        try {
            return (Build) Class.forName(name).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Transpo could not start its build for " + Running.LOADER + " " + Running.MINECRAFT, e);
        }
    }

    private static String unsupported(List<Entry> entries) {
        List<String> versions = entries.stream().filter(entry -> entry.loader.equals(Running.LOADER)).map(Entry::minecraft).toList();
        return "This version of Transpo does not support Minecraft " + Running.MINECRAFT + " on " + Running.LOADER + ". It supports " + String.join(", ", versions) + ".";
    }

    static @Nullable Entry find(List<Entry> entries) {
        for (Entry entry : entries) if (entry.loader.equals(Running.LOADER) && entry.minecraft.equals(Running.MINECRAFT)) return entry;
        return null;
    }

    static List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        try (InputStream in = Builds.class.getResourceAsStream(TABLE)) {
            if (in == null) return entries;
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String[] parts = line.split(" ");
                entries.add(new Entry(parts[0], parts[1], parts[2], names(parts[3]), names(parts[4])));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Transpo cannot read its own jar", e);
        }
        return entries;
    }

    private static List<String> names(String part) {
        return part.equals(NONE) ? List.of() : Arrays.asList(part.split(","));
    }

    record Entry(String loader, String minecraft, String start, List<String> mixins, List<String> clientMixins) {
    }
}
