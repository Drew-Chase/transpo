package com.github.drewchase.fabric.transpo.network;

import com.github.drewchase.fabric.transpo.Transpo;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.config.ConfigFile;
import com.github.drewchase.fabric.transpo.config.Setting;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.AskSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.ChangeSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.OpenSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.ServerSettings;
import com.github.drewchase.fabric.transpo.network.ConfigPackets.Value;
import com.github.drewchase.fabric.transpo.platform.Events;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeps the settings of all players the same as those of the server, and lets operators change them. */
public final class ConfigNetworking {
    private ConfigNetworking() {
    }

    public static void register() {
        Packets.toClient(ServerSettings.class);
        Packets.toClient(OpenSettings.class);
        Packets.toServer(AskSettings.class, (packet, player) -> send(player));
        Packets.toServer(ChangeSettings.class, (packet, player) -> change(packet.values(), player));
        Events.playerJoined(ConfigNetworking::send);
    }

    /** In singleplayer, players change their own settings, so they need no permission for commands. */
    public static boolean mayChange(ServerPlayer player) {
        return Vanilla.operator(player) || Vanilla.host(player);
    }

    public static void send(ServerPlayer player) {
        List<Value> values = new ArrayList<>();
        for (Setting setting : Settings.all()) if (!setting.isLocal()) values.add(new Value(setting.key(), setting.get()));
        Packets.send(player, new ServerSettings(values, mayChange(player)));
    }

    private static void change(List<Value> values, ServerPlayer player) {
        if (mayChange(player)) {
            Map<Setting, Long> changes = new LinkedHashMap<>();
            for (Value value : values) {
                Setting setting = Settings.find(value.key());
                if (setting != null && !setting.isLocal() && setting.allows(value.value()) && setting.get() != value.value()) changes.put(setting, value.value());
            }
            if (!changes.isEmpty()) {
                change(player.server, changes, player.getScoreboardName());
                return;
            }
        }
        // Nothing changed, so the player's screen has to show the old values again.
        send(player);
    }

    /** Changes settings of the server, writes them to its file, and tells everyone. False if the file could not be written. */
    public static boolean change(MinecraftServer server, Map<Setting, Long> changes, String who) {
        changes.forEach((setting, value) -> Transpo.LOGGER.info("{} changed the setting {} from {} to {}", who, setting.key(), setting.format(setting.get()), setting.format(value)));
        Settings.change(changes);
        boolean saved = ConfigFile.save(changes.keySet());
        sendAll(server);
        return saved;
    }

    public static void sendAll(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(ConfigNetworking::send);
    }
}
