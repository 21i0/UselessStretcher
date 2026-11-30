package com.sorrowmist.useless.stretcher.content.item;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Implemented by the optional Lootr brushable block entity mixin. */
public interface LootrStaffBrushTarget {
    boolean uselessStretcher$brush(ServerLevel level, ServerPlayer player, Direction face);
}
