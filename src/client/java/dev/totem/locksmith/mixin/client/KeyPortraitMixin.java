package dev.totem.locksmith.mixin.client;
import dev.totem.locksmith.client.KeyInventoryObserver.SurvivalView;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
@Mixin(InventoryScreen.class)
abstract class KeyPortraitMixin {
    @ModifyArg(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/social/EntityPortraitWidget;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIFFLnet/minecraft/world/entity/Entity;)V"), index = 7)
    private Entity locksmith$targetAvatar(Entity original) {
        return (Object)this instanceof SurvivalView projection ? projection.target : original;
    }
}
