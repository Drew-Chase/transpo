package com.github.drewchase.fabric.transpo.menu;

import net.minecraft.world.phys.Vec3;
import com.github.drewchase.fabric.transpo.block.entity.EntityPortalControllerBlockEntity;
import com.github.drewchase.fabric.transpo.network.PortalPackets.Destinations;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalPeers;
import com.github.drewchase.fabric.transpo.network.PortalPackets.PortalState;
import com.github.drewchase.fabric.transpo.portal.Portal;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import com.github.drewchase.fabric.transpo.transfer.TransferType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The network menu of a portal. Its networks are destinations, and its settings travel in {@link PortalState}. */
public class EntityPortalMenu extends NetworkControllerMenu {
    private static final List<TransferType> TYPES = List.of(TransferType.ENTITY);
    private static final double REACH_SQUARED = 64;

    private final @Nullable Portal portal;
    public @Nullable PortalState sentState;
    public @Nullable Destinations sentDestinations;
    public @Nullable PortalPeers sentPeers;

    public EntityPortalMenu(int syncId) {
        super(TranspoRegistries.ENTITY_PORTAL_MENU, syncId, null, TYPES, 0, false, player -> true);
        portal = null;
    }

    /** {@code clicked} is the part of the frame the player uses, which can be far from the controller. */
    public EntityPortalMenu(int syncId, EntityPortalControllerBlockEntity controller, Portal portal, BlockPos clicked) {
        super(TranspoRegistries.ENTITY_PORTAL_MENU, syncId, controller, TYPES, 0, false, player -> !controller.isRemoved() && portal.shape() != null
                && player.level() == controller.getLevel() && player.distanceToSqr(Vec3.atCenterOf(clicked)) <= REACH_SQUARED && portal.canUse(player));
        this.portal = portal;
    }

    /** Null on the client. */
    public @Nullable Portal portal() {
        return portal;
    }

    @Override
    public boolean controls(TransferType type, Player player) {
        return portal != null && portal.canUse(player) && super.controls(type, player);
    }

    public record Factory(EntityPortalControllerBlockEntity controller, Portal portal, BlockPos clicked) implements MenuProvider {
        @Override
        public @NotNull Component getDisplayName() {
            return Component.translatable("screen.transpo.entity_portal");
        }

        @Override
        public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
            return new EntityPortalMenu(syncId, controller, portal, clicked);
        }
    }
}
