package dev.totem.locksmith.mixin;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractContainerMenu.class)
public interface KeySlotInvoker {
    @Invoker("addSlot")
    Slot locksmith$addSlot(Slot slot);
}
