package dev.totem.locksmith.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.totem.locksmith.client.KeyInventoryObserver.CreativeView;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.CreativeModeTab;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.world.entity.Entity;

/** Native creative controls normally share the local player, the selected tab and a network listener. */
@Mixin(CreativeModeInventoryScreen.class)
abstract class KeyCreativeObserverMixin {
    private static final String TAB = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;selectedTab:Lnet/minecraft/world/item/CreativeModeTab;";

    @ModifyExpressionValue(method = "init", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;player:Lnet/minecraft/client/player/LocalPlayer;"))
    private LocalPlayer locksmith$owner(LocalPlayer original) {
        return (Object)this instanceof CreativeView view ? view.owner : original;
    }

    // A LocalPlayer portrait would inherit the spectator mode and skin of the viewer.
    @ModifyArg(method = "extractBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/social/EntityPortraitWidget;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIFFLnet/minecraft/world/entity/Entity;)V"), index = 7)
    private Entity locksmith$portrait(Entity original) {
        return (Object)this instanceof CreativeView view ? view.target : original;
    }

    @ModifyExpressionValue(method = "showTab", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/player/LocalPlayer;inventoryMenu:Lnet/minecraft/world/inventory/InventoryMenu;"))
    private InventoryMenu locksmith$targetSlots(InventoryMenu original) {
        return (Object)this instanceof CreativeView view ? view.target.inventoryMenu : original;
    }

    @ModifyExpressionValue(method = {"init", "showTab", "extractBackground", "extractLabels", "isInventoryOpen", "canScroll"},
            at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC, target = TAB))
    private CreativeModeTab locksmith$inventoryOnly(CreativeModeTab original) {
        return (Object)this instanceof CreativeView view ? view.tab : original;
    }

    @WrapWithCondition(method = {"init", "showTab"}, at = @At(value = "FIELD", opcode = Opcodes.PUTSTATIC, target = TAB))
    private boolean locksmith$keepLocalTab(CreativeModeTab tab) {
        return !((Object)this instanceof CreativeView);
    }

    @WrapWithCondition(method = "init", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/InventoryMenu;addSlotListener(Lnet/minecraft/world/inventory/ContainerListener;)V"))
    private boolean locksmith$noNetworkListener(InventoryMenu menu, ContainerListener listener) {
        return !((Object)this instanceof CreativeView);
    }
}
