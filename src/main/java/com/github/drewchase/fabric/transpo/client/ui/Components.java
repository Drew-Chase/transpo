package com.github.drewchase.fabric.transpo.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public final class Components {
    private Components() {
    }

    public static ButtonComponent button(Component message, Consumer<ButtonComponent> onPress) {
        return new ButtonComponent(message, onPress);
    }

    public static LabelComponent label(Component text) {
        return new LabelComponent(text);
    }

    public static TextBoxComponent textBox(Sizing horizontal) {
        return new TextBoxComponent(horizontal);
    }

    public static ItemComponent item(ItemStack stack) {
        return new ItemComponent(stack);
    }

    public static TextureComponent texture(ResourceLocation texture, int u, int v, int width, int height, int textureWidth, int textureHeight) {
        return new TextureComponent(texture, u, v, width, height, textureWidth, textureHeight);
    }

    public static BoxComponent box(Sizing horizontal, Sizing vertical, int color) {
        return new BoxComponent(horizontal, vertical, color);
    }
}
