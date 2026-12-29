package dev.totem.locksmith.gametest.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface KeyTestLayout {
    @Accessor("leftPos") int locksmith$left();
    @Accessor("topPos") int locksmith$top();
}
