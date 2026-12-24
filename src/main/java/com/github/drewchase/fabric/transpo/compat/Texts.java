package com.github.drewchase.fabric.transpo.compat;
//? if <1.19 {

/*import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;

/^* Creates texts, which every kind of text had an own class for before 1.19. *^/
public final class Texts {
    private Texts() {
    }

    public static MutableComponent translatable(String key, Object... values) {
        return new TranslatableComponent(key, values);
    }

    public static MutableComponent literal(String text) {
        return new TextComponent(text);
    }

    public static MutableComponent empty() {
        return new TextComponent("");
    }
}
*///?}
