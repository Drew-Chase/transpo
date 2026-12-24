package com.github.drewchase.fabric.transpo.bus;

import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.item.FilterMeshItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

public final class BusFilter {
    private final ItemStack mesh;
    private final boolean allow;
    private final Set<Item> items;

    public BusFilter(ItemStack mesh) {
        this.mesh = Vanilla.single(mesh);
        this.allow = FilterMeshItem.allows(mesh);
        this.items = Set.copyOf(FilterMeshItem.items(mesh));
    }

    public ItemStack mesh() {
        return mesh.copy();
    }

    public boolean allow() {
        return allow;
    }

    public Set<Item> items() {
        return items;
    }

    public boolean allows(Item item) {
        return items.isEmpty() || items.contains(item) == allow;
    }
}
