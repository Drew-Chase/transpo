package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.bus.EnergyTransferKind;
import com.github.drewchase.fabric.transpo.bus.TransferKind;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkEntry;
import com.github.drewchase.fabric.transpo.network.ControllerPackets.NetworkRate;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.apache.commons.lang3.text.WordUtils;

import java.util.Locale;

@ClientOnly
public final class NetworkText {
    static final String KEY = "screen.transpo.item_network_controller.";

    private NetworkText() {
    }

    public static Component of(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    static Component count(int networks) {
        return networks == 1 ? of("footer.count.one") : of("footer.count", networks);
    }

    public static Component name(TransferType type) {
        return of("type." + type.id());
    }

    public static ItemStack icon(TransferType type) {
        return new ItemStack(switch (type) {
            case ITEM -> Items.HOPPER;
            case FLUID -> Items.WATER_BUCKET;
            case ENERGY -> Items.REDSTONE;
            case ENTITY -> Items.ENDER_PEARL;
        });
    }

    static ItemStack icon(NetworkEntry network) {
        return new ItemStack(BuiltInRegistries.ITEM.byId(network.icon()));
    }

    static String world(NetworkEntry network) {
        if (network.worlds() == 0) return "-";
        if (network.worlds() > 1) return of("worlds", network.worlds()).getString();
        return world(network.dimension());
    }

    static String world(String dimension) {
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        String key = Vanilla.key("dimension", id);
        return Language.getInstance().has(key) ? Language.getInstance().getOrDefault(key) : titleCase(id.getPath());
    }

    /** What the batteries of a network hold, for tooltips. */
    static Component stored(NetworkRate batteries) {
        return Component.translatable("block.transpo.network_battery.tooltip.energy", EnergyTransferKind.energy(batteries.stored()), EnergyTransferKind.energy(batteries.capacity())).withStyle(ChatFormatting.GRAY);
    }

    /** Never 100% before it is full, and never 0% while anything is in it. */
    static String percent(long stored, long capacity) {
        long percent = (long) Math.floor(100.0 * stored / Math.max(1, capacity));
        return percent == 0 && stored > 0 ? "<1%" : percent + "%";
    }

    static String rate(TransferType type, double rate) {
        // Rates count buckets per second, and one of those is 50 mB per tick.
        if (type == TransferType.FLUID) rate *= 50;
        // Trips are far apart, so they count per minute.
        if (type == TransferType.ENTITY) rate *= 60;
        String amount;
        if (rate >= 1_000_000) amount = String.format(Locale.ROOT, "%.1fM", rate / 1_000_000);
        else if (rate >= 10000) amount = String.format(Locale.ROOT, "%.1fk", rate / 1000);
        else if (rate >= 10 || rate == Math.round(rate)) amount = Long.toString(Math.round(rate));
        else amount = String.format(Locale.ROOT, "%.1f", rate);
        return of(type == TransferType.ITEM ? "rate.value" : "rate.value." + type.id(), amount).getString();
    }

    /** A plain amount, such as everything that moved in an hour. */
    static String amount(TransferType type, long amount) {
        if (type == TransferType.ENTITY) return of(amount == 1 ? "amount.trips.one" : "amount.trips", amount).getString();
        if (type != TransferType.ITEM) return TransferKind.of(type).format(amount);
        if (amount >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", amount / 1_000_000.0);
        return amount >= 10_000 ? String.format(Locale.ROOT, "%.1fk", amount / 1000.0) : Long.toString(amount);
    }

    static String lastTransfer(int seconds) {
        return of("footer.last_transfer", elapsed(seconds)).getString();
    }

    static String elapsed(int seconds) {
        return seconds < 60 ? seconds + "s" : seconds < 3600 ? seconds / 60 + "m" : seconds / 3600 + "h";
    }

    @SuppressWarnings("deprecation")
    private static String titleCase(String path) {
        return WordUtils.capitalizeFully(path.substring(path.lastIndexOf('/') + 1).replace('_', ' '));
    }
}
