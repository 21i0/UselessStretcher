package com.sorrowmist.useless.stretcher.content.entity;

import com.sorrowmist.useless.core.common.FlyEffectedHolder;
import com.sorrowmist.useless.stretcher.UselessStretcherMod;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

/** The original ability packet only tells the flying player. This state also reaches observers. */
@EventBusSubscriber(modid = UselessStretcherMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class StaffFlightStrideState {
    public static final AttachmentType<Boolean> ACTIVE = AttachmentType.builder(() -> false)
            .sync(ByteBufCodecs.BOOL).build();

    private StaffFlightStrideState() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,
                ResourceLocation.fromNamespaceAndPath(UselessStretcherMod.MODID, "staff_flight_stride"), () -> ACTIVE);
    }

    static void update(ServerPlayer player, boolean phase) {
        boolean active = player.isAlive() && !player.isSpectator() && player.getAbilities().flying
                && (phase || !player.isCreative() && FlyEffectedHolder.contains(player));
        if (active) {
            if (!player.hasData(ACTIVE)) player.setData(ACTIVE, true);
        } else if (player.hasData(ACTIVE)) {
            player.removeData(ACTIVE);
        }
    }
}
