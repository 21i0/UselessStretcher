package com.sorrowmist.useless.stretcher.mixin;

import com.sorrowmist.useless.stretcher.network.Network;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.twoi.combatdoll.companion.network.Network", remap = false)
abstract class CombatDollRecallMixin {
    // Give the original combat handler first choice of its own target. Try an old
    // Stretcher doll only before the handler would report that it found nothing.
    @Inject(method = "handleTwoIDollRemoteReclaim", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerPlayer;displayClientMessage(Lnet/minecraft/network/chat/Component;Z)V"),
            cancellable = true, require = 1)
    private static void stretcher$reclaimLegacyDoll(IPayloadContext context, CallbackInfo callback) {
        if (context.player() instanceof ServerPlayer player && Network.tryTwoIDollRemoteReclaim(player)) {
            callback.cancel();
        }
    }
}
