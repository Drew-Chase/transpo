package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.text.WordUtils;

import java.util.Locale;

@Environment(EnvType.CLIENT)
public final class NetworkText {
    static final String KEY = "screen.transpo.item_network_controller.";
    static String unit = "";

    private NetworkText() {
    }

    public static Component of(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    static ItemStack icon(NetworkEntry network) {
        return new ItemStack(BuiltInRegistries.ITEM.byId(network.icon()));
    }

    static String world(NetworkEntry network) {
        if (network.worlds() == 0) return "-";
        if (network.worlds() > 1) return of("worlds", network.worlds()).getString();
        ResourceLocation id = new ResourceLocation(network.dimension());
        String key = id.toLanguageKey("dimension");
        return Language.getInstance().has(key) ? Language.getInstance().getOrDefault(key) : titleCase(id.getPath());
    }

    static String rate(float rate) {
        String amount;
        if (rate >= 1_000_000) amount = String.format(Locale.ROOT, "%.1fM", rate / 1_000_000);
        else if (rate >= 10000) amount = String.format(Locale.ROOT, "%.1fk", rate / 1000);
        else if (rate >= 10 || rate == Math.round(rate)) amount = Integer.toString(Math.round(rate));
        else amount = String.format(Locale.ROOT, "%.1f", rate);
        return of("rate.value" + unit, amount).getString();
    }

    static String lastTransfer(int seconds) {
        String elapsed = seconds < 60 ? seconds + "s" : seconds < 3600 ? seconds / 60 + "m" : seconds / 3600 + "h";
        return of("footer.last_transfer", elapsed).getString();
    }

    @SuppressWarnings("deprecation")
    private static String titleCase(String path) {
        return WordUtils.capitalizeFully(path.substring(path.lastIndexOf('/') + 1).replace('_', ' '));
    }
}
