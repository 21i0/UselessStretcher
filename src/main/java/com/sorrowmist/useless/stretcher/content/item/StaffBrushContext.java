package com.sorrowmist.useless.stretcher.content.item;

import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.function.BooleanSupplier;

/** Limits repeatable brushing to the block being used by the staff on this thread. */
public final class StaffBrushContext {
    private static final ThreadLocal<BlockEntity> TARGET = new ThreadLocal<>();

    private StaffBrushContext() { }

    public static boolean run(BlockEntity target, BooleanSupplier action) {
        BlockEntity previous = TARGET.get();
        TARGET.set(target);
        try {
            return action.getAsBoolean();
        } finally {
            if (previous == null) TARGET.remove();
            else TARGET.set(previous);
        }
    }

    public static boolean active(BlockEntity target) {
        return TARGET.get() == target;
    }
}
