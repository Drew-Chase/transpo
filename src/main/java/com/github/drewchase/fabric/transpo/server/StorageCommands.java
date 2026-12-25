package com.github.drewchase.fabric.transpo.server;

import com.github.drewchase.fabric.transpo.compat.CommandTools;
import com.github.drewchase.fabric.transpo.network.ControllerNetworking;
import com.github.drewchase.fabric.transpo.persistence.BatteryIndex;
import com.github.drewchase.fabric.transpo.persistence.TransferHistory;
import com.github.drewchase.fabric.transpo.transfer.Network;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/** /transpo battery and /transpo history: what networks store and what they remember. */
final class StorageCommands {
    private StorageCommands() {
    }

    private static boolean hasEnergy(Network network) {
        return network.getType() == TransferType.ENERGY;
    }

    static LiteralArgumentBuilder<CommandSourceStack> battery() {
        return Commands.literal("battery")
                .then(Commands.literal("get").then(NetworkCommands.network(StorageCommands::hasEnergy)
                        .executes(context -> NetworkCommands.with(context, StorageCommands::hasEnergy, StorageCommands::show))))
                .then(Commands.literal("set").then(NetworkCommands.network(StorageCommands::hasEnergy)
                        .then(Commands.argument("energy", CommandTools.amount())
                                .executes(context -> NetworkCommands.with(context, StorageCommands::hasEnergy, (talk, network) -> set(talk, network, context.getArgument("energy", Long.class)))))));
    }

    private static int show(Talk talk, Network network) {
        BatteryIndex.Pool pool = BatteryIndex.get(talk.source().getServer()).pool(network.getId());
        if (pool == null) return talk.fail("battery.none", network.getName());
        talk.say(talk.text("battery.get", NetworkCommands.title(talk, network), pool.getAmount(), pool.getCapacity()));
        return 1;
    }

    private static int set(Talk talk, Network network, long energy) {
        BatteryIndex.Pool pool = BatteryIndex.get(talk.source().getServer()).pool(network.getId());
        if (pool == null) return talk.fail("battery.none", network.getName());
        if (energy > pool.getCapacity()) return talk.fail("battery.too_much", network.getName(), pool.getCapacity());
        pool.set(energy);
        ControllerNetworking.sync(talk.source().getServer());
        return talk.changed(talk.text("battery.set", network.getName(), energy));
    }

    static LiteralArgumentBuilder<CommandSourceStack> history() {
        return Commands.literal("history").then(Commands.literal("clear").then(NetworkCommands.network().executes(context -> NetworkCommands.with(context, (talk, network) -> {
            TransferHistory.get(talk.source().getServer()).remove(network.getId());
            ControllerNetworking.sync(talk.source().getServer());
            return talk.changed(talk.text("history.cleared", network.getName()));
        }))));
    }
}
