package com.sorrowmist.useless.stretcher.client;

import com.sorrowmist.useless.stretcher.UselessStretcherMod;
import com.sorrowmist.useless.stretcher.content.entity.StaffFlightStrideState;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.WalkAnimationState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = UselessStretcherMod.MODID, value = Dist.CLIENT)
public final class StaffFlightStrideClient {
    private static final Map<AbstractClientPlayer, Motion> MOTION = new IdentityHashMap<>();

    private StaffFlightStrideClient() {}

    @SubscribeEvent
    public static void sample(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            MOTION.clear();
            return;
        }
        MOTION.keySet().removeIf(player -> player.level() != level || !eligible(player));
        for (var player : level.players()) {
            if (eligible(player)) MOTION.computeIfAbsent(player, Motion::new).sample(player);
        }
    }

    public static WalkAnimationState animation(AbstractClientPlayer player) {
        var motion = MOTION.get(player);
        return motion != null && eligible(player) ? motion.animation : null;
    }

    private static boolean eligible(AbstractClientPlayer player) {
        var pose = player.getPose();
        return !player.isRemoved() && player.isAlive() && !player.onGround() && !player.isSpectator()
                && !player.isPassenger() && !player.isFallFlying() && !player.isVisuallySwimming()
                && (pose == Pose.STANDING || pose == Pose.CROUCHING)
                && Boolean.TRUE.equals(player.getExistingDataOrNull(StaffFlightStrideState.ACTIVE))
                && (!(player instanceof LocalPlayer) || player.getAbilities().flying);
    }

    private static final class Motion {
        private WalkAnimationState animation = new WalkAnimationState();
        private double x;
        private double z;

        Motion(AbstractClientPlayer player) {
            x = player.getX();
            z = player.getZ();
        }

        void sample(AbstractClientPlayer player) {
            double dx = player.getX() - x;
            double dz = player.getZ() - z;
            x = player.getX();
            z = player.getZ();
            double distanceSquared = dx * dx + dz * dz;
            // Teleports and large server corrections should not create a walking burst.
            if (distanceSquared > 64.0) {
                animation = new WalkAnimationState();
                return;
            }
            // Some flight mods deliberately zero vanilla's walking state. Sample actual travel after interpolation.
            float speed = Mth.clamp((float) Math.sqrt(distanceSquared) * 4.0F, 0.0F, 1.0F);
            animation.update(speed, 0.4F);
        }
    }
}
