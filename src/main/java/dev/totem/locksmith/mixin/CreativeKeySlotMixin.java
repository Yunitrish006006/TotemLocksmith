package dev.totem.locksmith.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.totem.locksmith.menu.KeySlot;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class CreativeKeySlotMixin {
    @Shadow public ServerPlayer player;

    @ModifyExpressionValue(method = "handleSetCreativeModeSlot", at = @At(value = "CONSTANT", args = "intValue=45"))
    private int locksmith$keyLimit(int limit, ServerboundSetCreativeModeSlotPacket packet) {
        var slot = KeySlot.of(player);
        return packet.slotNum() == slot.index && (packet.itemStack().isEmpty() || slot.mayPlace(packet.itemStack()))
                ? slot.index : limit;
    }
}
