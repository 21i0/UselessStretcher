package com.sorrowmist.useless.stretcher.mixin;

import com.sorrowmist.useless.stretcher.content.entity.StaffPhaseManager;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class StaffPhaseClimbingMixin {
    @Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
    private void preventClimbSlowdown(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && StaffPhaseManager.ignoresMovementCollision(player)) {
            cir.setReturnValue(false);
        }
    }
}
