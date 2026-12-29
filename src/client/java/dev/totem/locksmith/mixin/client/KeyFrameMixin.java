package dev.totem.locksmith.mixin.client;

import dev.totem.locksmith.menu.KeySlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({InventoryScreen.class, CreativeModeInventoryScreen.class})
abstract class KeyFrameMixin extends AbstractContainerScreen<AbstractContainerMenu> {
    private KeyFrameMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void locksmith$frame(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        boolean creative = (Object)this instanceof CreativeModeInventoryScreen;
        if (!creative && !(menu.slots.getLast() instanceof KeySlot)) return;
        if (creative && !((CreativeModeInventoryScreen)(Object)this).isInventoryOpen()) return;
        graphics.blitSprite(GuiPipeline.TEXTURED, Identifier.withDefaultNamespace("container/slot"),
                leftPos + (creative ? KeySlot.CREATIVE_X : KeySlot.X) - 1,
                topPos + (creative ? KeySlot.CREATIVE_Y : KeySlot.Y) - 1, 18, 18);
    }
}
