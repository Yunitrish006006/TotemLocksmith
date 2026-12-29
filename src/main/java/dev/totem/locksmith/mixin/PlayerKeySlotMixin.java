package dev.totem.locksmith.mixin;

import dev.totem.locksmith.menu.KeySlot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class PlayerKeySlotMixin {
    @Unique private static final String LOCKSMITH_SLOT = "totem_locksmith_key";

    // Wait until InventoryMenu construction (including Remnant gear and sidebar) has completed.
    @Inject(method = "<init>", at = @At("TAIL"))
    private void locksmith$attach(CallbackInfo ci) {
        var menu = ((Player)(Object)this).inventoryMenu;
        ((KeySlotInvoker)menu).locksmith$addSlot(new KeySlot());
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void locksmith$save(ValueOutput output, CallbackInfo ci) {
        var slot = KeySlot.of((Player)(Object)this);
        if (slot.hasItem()) output.store(LOCKSMITH_SLOT, ItemStack.CODEC, slot.getItem());
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void locksmith$load(ValueInput input, CallbackInfo ci) {
        var slot = KeySlot.of((Player)(Object)this);
        // Keep decodable legacy items recoverable. Authorization still validates every use.
        slot.set(input.read(LOCKSMITH_SLOT, ItemStack.CODEC).orElse(ItemStack.EMPTY));
    }

    // Only runs when vanilla actually drops the player's inventory (keepInventory is off).
    @Inject(method = "dropEquipment", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;dropAll()V"))
    private void locksmith$drop(ServerLevel level, CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player) {
            var stack = KeySlot.of(player).remove(Integer.MAX_VALUE);
            if (!stack.isEmpty() && !EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP))
                player.drop(stack, true, Prediction.SERVER_ONLY);
        }
    }
}
