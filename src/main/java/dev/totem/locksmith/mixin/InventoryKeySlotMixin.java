package dev.totem.locksmith.mixin;

import dev.totem.locksmith.menu.KeySlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryMenu.class)
abstract class InventoryKeySlotMixin extends AbstractCraftingMenu {
    private InventoryKeySlotMixin() {
        super(null, 0, 2, 2);
    }

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void locksmith$quickMove(Player player, int index, CallbackInfoReturnable<ItemStack> ci) {
        if (player.inventoryMenu != (Object) this || index < 0 || index >= slots.size()) return;
        var keys = KeySlot.of(player);
        var source = getSlot(index);
        var stack = source.getItem();
        if (source != keys && (index < 9 || index >= 45 || keys.hasItem() || !keys.mayPlace(stack))) return;
        ci.setReturnValue(ItemStack.EMPTY);
        if (player.isSpectator() || !player.isAlive() || stack.isEmpty() || !source.mayPickup(player)) return;
        var original = stack.copy();
        if (source == keys) {
            if (!moveItemStackTo(stack, 9, 45, false)) return;
        } else {
            keys.setByPlayer(stack.split(1));
        }
        if (stack.isEmpty()) source.setByPlayer(ItemStack.EMPTY, original);
        else source.setChanged();
        source.onTake(player, stack);
        ci.setReturnValue(original);
    }
}
