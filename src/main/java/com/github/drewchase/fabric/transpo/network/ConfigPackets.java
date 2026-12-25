package com.github.drewchase.fabric.transpo.network;

import java.util.List;

/** The packets that carry settings. */
public final class ConfigPackets {
    private ConfigPackets() {
    }

    /** One setting by its key. */
    public record Value(String key, long value) {
    }

    /** What counts on the server, and whether this player may change it. */
    public record ServerSettings(List<Value> values, boolean editable) {
    }

    /** The answer to /transpo config. */
    public record OpenSettings() {
    }

    /** Asks for {@link ServerSettings}, because a player may have become an operator meanwhile. */
    public record AskSettings() {
    }

    public record ChangeSettings(List<Value> values) {
    }
}
