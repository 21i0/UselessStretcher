package com.sorrowmist.useless.stretcher.mixin;

import com.sorrowmist.useless.stretcher.content.item.LootrStaffBrushLoot;
import com.sorrowmist.useless.stretcher.content.item.LootrStaffBrushTarget;
import com.sorrowmist.useless.stretcher.content.item.StaffBrushHelper;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "noobanidus.mods.lootr.common.block.entity.LootrBrushableBlockEntity", remap = false)
public abstract class LootrStaffBrushableMixin implements LootrStaffBrushTarget {
    @Shadow private int brushCount;
    @Shadow @Nullable private ResourceKey<LootTable> lootTable;

    @Shadow public abstract Player getBrushingPlayer();
    @Shadow public abstract boolean IBrushable$brush(long time, Player player, Direction face);
    @Shadow public abstract void IBrushable$checkReset();

    @Override
    public boolean uselessStretcher$brush(ServerLevel level, ServerPlayer player, Direction face) {
        Player current = getBrushingPlayer();
        if (current != null && current != player) return false;
        var block = (BlockEntity) (Object) this;
        boolean complete = LootrStaffBrushLoot.brush(block, player, lootTable != null, () ->
                StaffBrushHelper.advance(level, block, 11, time -> IBrushable$brush(time, player, face)));
        if (!complete) return false;
        brushCount = 0;
        IBrushable$checkReset();
        BlockState state = block.getBlockState();
        BlockState reset = state.setValue(BlockStateProperties.DUSTED, 0);
        if (state != reset) level.setBlock(block.getBlockPos(), reset, Block.UPDATE_ALL);
        else level.sendBlockUpdated(block.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        return true;
    }
}
