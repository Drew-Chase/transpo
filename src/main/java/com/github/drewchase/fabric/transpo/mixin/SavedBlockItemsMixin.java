package com.github.drewchase.fabric.transpo.mixin;
//? if >=1.20.5 {

/*import com.github.drewchase.fabric.transpo.compat.SavedItems;
import net.minecraft.util.datafix.schemas.V99;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Map;

/^*
 * From 1.20.5 on, an item only keeps what its block holds if that data names the block entity. Minecraft adds the name to
 * older items from a fixed table of its own blocks. Without ours in it, filled tanks and batteries would come out empty.
 *^/
@Mixin(V99.class)
abstract class SavedBlockItemsMixin {
    @ModifyVariable(method = "addNames", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static Map<String, String> transpo$addBlocks(Map<String, String> blockEntities) {
        return SavedItems.withOurBlocks(blockEntities);
    }
}
*///?}
