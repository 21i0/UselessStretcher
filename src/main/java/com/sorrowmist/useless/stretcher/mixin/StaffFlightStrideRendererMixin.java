package com.sorrowmist.useless.stretcher.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.sorrowmist.useless.stretcher.client.StaffFlightStrideClient;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class StaffFlightStrideRendererMixin<T extends LivingEntity, M extends EntityModel<T>> {
    @Shadow protected M model;

    // Keep the flight movement samples and let the normal player model use them as walking input.
    @ModifyExpressionValue(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;walkAnimation:Lnet/minecraft/world/entity/WalkAnimationState;"),
            require = 2)
    private WalkAnimationState stretcher$flightWalkingInput(WalkAnimationState original, T entity) {
        if (entity instanceof AbstractClientPlayer player && model instanceof PlayerModel<?>) {
            var animation = StaffFlightStrideClient.animation(player);
            if (animation != null) return animation;
        }
        return original;
    }
}
