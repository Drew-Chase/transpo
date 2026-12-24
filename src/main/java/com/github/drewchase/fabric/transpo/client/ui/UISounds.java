package com.github.drewchase.fabric.transpo.client.ui;

import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

@ClientOnly
public final class UISounds {
    private UISounds() {
    }

    public static void playButtonSound() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1/*? if >=26.4 {*//*, 0.25F*//*?}*/));
    }
}
