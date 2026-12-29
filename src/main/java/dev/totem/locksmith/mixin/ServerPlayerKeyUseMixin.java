package dev.totem.locksmith.mixin;

import dev.totem.locksmith.service.KeyUseService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.OptionalInt;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerKeyUseMixin implements KeyUseService.Holder {
    @Unique private KeyUseService.LastUse locksmith$lastUse;

    @Override public KeyUseService.LastUse locksmith$lastUse() { return locksmith$lastUse; }

    @Inject(method = "openMenu", at = @At("RETURN"))
    private void locksmith$opened(MenuProvider provider, CallbackInfoReturnable<OptionalInt> result) {
        if (result.getReturnValue().isEmpty()) return;
        var player = (ServerPlayer)(Object)this;
        if (player.containerMenu.containerId == result.getReturnValue().getAsInt())
            locksmith$lastUse = KeyUseService.opened(player);
    }

    @Inject(method = "doCloseContainer", at = @At("HEAD"))
    private void locksmith$closed(CallbackInfo ci) {
        locksmith$lastUse = null;
    }
}
