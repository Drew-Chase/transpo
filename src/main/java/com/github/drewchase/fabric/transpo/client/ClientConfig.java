package com.github.drewchase.fabric.transpo.client;

import com.github.drewchase.fabric.transpo.client.screen.ConfigScreen;
import com.github.drewchase.fabric.transpo.config.ConfigFile;
import com.github.drewchase.fabric.transpo.config.Setting;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.AskSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.ChangeSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.OpenSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.ServerSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.Value;
import com.github.drewchase.fabric.transpo.network.Packets;
import com.github.drewchase.fabric.transpo.platform.ClientEvents;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The settings as this player has them: those of the server while on one, and the own ones otherwise. */
@ClientOnly
public final class ClientConfig {
    /** Whether the server lets this player change its settings. */
    private static boolean editable;

    private ClientConfig() {
    }

    public static void register() {
        Packets.onClient(ServerSettings.class, ClientConfig::received);
        Packets.onClient(OpenSettings.class, packet -> ConfigScreen.openFrom(null));
        ClientEvents.tick(client -> {
            if (client.getConnection() != null) return;
            Settings.leaveServer();
            editable = false;
        });
    }

    private static void received(ServerSettings packet) {
        editable = packet.editable();
        // A world on this computer uses the same settings already.
        if (!Minecraft.getInstance().hasSingleplayerServer()) {
            Map<Setting, Long> values = new LinkedHashMap<>();
            for (Value value : packet.values()) {
                Setting setting = Settings.find(value.key());
                if (setting != null) values.put(setting, value.value());
            }
            Settings.useServer(values);
        }
        if (Minecraft.getInstance().screen instanceof ConfigScreen screen) screen.refresh();
    }

    /** Whether a server decides. One without Transpo does not, and must not be asked: NeoForge refuses to send it anything. */
    private static boolean playing() {
        Minecraft client = Minecraft.getInstance();
        return client.getConnection() != null && (client.hasSingleplayerServer() || Packets.serverListens());
    }

    /** Asks whether this player may still change the settings. The answer reaches the open screen. */
    public static void ask() {
        if (playing()) Packets.sendToServer(new AskSettings());
    }

    public static boolean editable(Setting setting) {
        return setting.isLocal() || !playing() || editable;
    }

    /** Whether a server decides about all settings but the local ones. */
    public static boolean remote() {
        return Settings.remote();
    }

    public static void change(Map<Setting, Long> changes) {
        Map<Setting, Long> own = new LinkedHashMap<>();
        List<Value> others = new ArrayList<>();
        changes.forEach((setting, value) -> {
            if (setting.isLocal() || !playing()) own.put(setting, value);
            else others.add(new Value(setting.key(), value));
        });
        if (!own.isEmpty()) {
            Settings.change(own);
            ConfigFile.save(own.keySet());
        }
        if (!others.isEmpty()) Packets.sendToServer(new ChangeSettings(others));
    }
}
