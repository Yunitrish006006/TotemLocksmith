package dev.totem.locksmith.mixin.client;

import dev.totem.locksmith.menu.KeySlot;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(targets = "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen$SlotWrapper")
abstract class CreativeKeyWrapperMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private static int locksmith$x(int x, Slot slot, int index, int originalX, int originalY) {
        return slot instanceof KeySlot ? KeySlot.CREATIVE_X : x;
    }

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static int locksmith$y(int y, Slot slot, int index, int originalX, int originalY) {
        return slot instanceof KeySlot ? KeySlot.CREATIVE_Y : y;
    }
}
