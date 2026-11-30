package com.sorrowmist.useless.stretcher.content.item;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import java.lang.reflect.Method;
import java.util.Optional;

/** Generic brush bridge: works with vanilla and compatible archaeology block entities. */
public final class StaffBrushHelper {
    private static final ClassValue<Optional<Method>> BRUSH_METHOD = new ClassValue<>() {
        @Override
        protected Optional<Method> computeValue(Class<?> type) {
            for (Class<?> current = type; current != null; current = current.getSuperclass()) {
                try {
                    Method method = current.getDeclaredMethod("brush", long.class, Player.class, Direction.class);
                    return method.getReturnType() == boolean.class && method.trySetAccessible()
                            ? Optional.of(method) : Optional.empty();
                } catch (NoSuchMethodException ignored) {
                    // A compatible third-party block entity may inherit its brush method.
                } catch (SecurityException ignored) {
                    return Optional.empty();
                }
            }
            return Optional.empty();
        }
    };

    private StaffBrushHelper() { }

    public static InteractionResult tryBrush(UseOnContext context) {
        Player player = context.getPlayer();
        Level level = context.getLevel();
        BlockEntity target = level.getBlockEntity(context.getClickedPos());
        if (player == null || target == null) return InteractionResult.PASS;
        boolean nativeBrush = target instanceof BrushableBlockEntity || target instanceof LootrStaffBrushTarget;
        Method otherBrush = nativeBrush ? null : BRUSH_METHOD.get(target.getClass()).orElse(null);
        if (!nativeBrush && otherBrush == null) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (StaffBrushContext.active(target)) return InteractionResult.FAIL;

        Direction face = context.getClickedFace();
        if (target instanceof BrushableBlockEntity brushable) {
            return StaffBrushContext.run(target, () -> advance(server, target, 11,
                    time -> brushable.brush(time, player, face))) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if (target instanceof LootrStaffBrushTarget lootr) {
            return StaffBrushContext.run(target, () -> lootr.uselessStretcher$brush(server, serverPlayer, face))
                    ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        return otherBrush != null && invokeBrush(otherBrush, server, target, player, face)
                ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    public static boolean advance(ServerLevel level, BlockEntity target, int attempts, BrushStep brush) {
        long time = level.getGameTime();
        for (int attempt = 0; attempt < attempts && !target.isRemoved(); attempt++, time += 10L) {
            if (brush.apply(time)) return true;
        }
        return false;
    }

    private static boolean invokeBrush(Method method, ServerLevel level, BlockEntity target, Player player,
                                       Direction face) {
        try {
            long time = level.getGameTime();
            for (int attempt = 0; attempt < 64 && !target.isRemoved(); attempt++, time += 10L) {
                if ((boolean) method.invoke(target, time, player, face)) return true;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Optional implementations can still be used with their own brush.
        }
        return false;
    }

    @FunctionalInterface
    public interface BrushStep {
        boolean apply(long time);
    }
}
