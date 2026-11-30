package com.sorrowmist.useless.stretcher.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sorrowmist.useless.stretcher.content.item.StaffBrushContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps a staff-brushed archaeological block brushable after each instant reward. */
@Mixin(BrushableBlockEntity.class)
public abstract class BrushableBlockEntityMixin {
    @Shadow private int brushCount;
    @Shadow private long brushCountResetsAtTick;
    @Shadow private long coolDownEndsAtTick;
    @Shadow private ItemStack item;
    @Shadow @Nullable private Direction hitDirection;
    @Shadow @Nullable private ResourceKey<LootTable> lootTable;
    @Shadow private long lootTableSeed;

    @Unique @Nullable private ResourceKey<LootTable> uselessStretcher$originalLoot;
    @Unique private long uselessStretcher$originalSeed;
    @Unique private ItemStack uselessStretcher$fixedReward = ItemStack.EMPTY;

    @Inject(method = "unpackLootTable", at = @At("HEAD"))
    private void uselessStretcher$rememberLoot(Player player, CallbackInfo callback) {
        var block = (BrushableBlockEntity) (Object) this;
        if (lootTable != null && block.getLevel() != null && !block.getLevel().isClientSide()) {
            uselessStretcher$originalLoot = lootTable;
            uselessStretcher$originalSeed = lootTableSeed;
        }
    }

    @Inject(method = "loadAdditional", at = @At("TAIL"))
    private void uselessStretcher$loadOriginalLoot(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo callback) {
        var id = tag.contains("useless_stretcher_original_brush_loot", Tag.TAG_STRING)
                ? ResourceLocation.tryParse(tag.getString("useless_stretcher_original_brush_loot")) : null;
        uselessStretcher$originalLoot = id == null ? null : ResourceKey.create(Registries.LOOT_TABLE, id);
        uselessStretcher$originalSeed = tag.getLong("useless_stretcher_original_brush_seed");
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void uselessStretcher$saveOriginalLoot(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo callback) {
        // A partially brushed block may already contain a rolled item. Preserve its table alongside it.
        if (lootTable == null && uselessStretcher$originalLoot != null) {
            tag.putString("useless_stretcher_original_brush_loot", uselessStretcher$originalLoot.location().toString());
            tag.putLong("useless_stretcher_original_brush_seed", uselessStretcher$originalSeed);
        }
    }

    @Inject(method = "brushingCompleted", at = @At("HEAD"))
    private void uselessStretcher$keepFixedReward(Player player, CallbackInfo callback) {
        if (StaffBrushContext.active((BrushableBlockEntity) (Object) this)) {
            // Explicit item NBT and blocks already brushed in older releases have no table to restore.
            uselessStretcher$fixedReward = uselessStretcher$originalLoot == null ? item.copy() : ItemStack.EMPTY;
        }
    }

    @WrapOperation(method = "brushingCompleted", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean uselessStretcher$repeat(Level level, BlockPos pos, BlockState replacement, int flags,
                                             Operation<Boolean> original) {
        var block = (BrushableBlockEntity) (Object) this;
        if (!StaffBrushContext.active(block) || level.getBlockEntity(pos) != block) {
            return original.call(level, pos, replacement, flags);
        }
        lootTable = uselessStretcher$originalLoot;
        lootTableSeed = uselessStretcher$originalSeed;
        item = uselessStretcher$fixedReward;
        uselessStretcher$fixedReward = ItemStack.EMPTY;
        brushCount = 0;
        brushCountResetsAtTick = 0L;
        coolDownEndsAtTick = 0L;
        hitDirection = null;
        block.setChanged();
        BlockState state = block.getBlockState();
        BlockState reset = state.setValue(BlockStateProperties.DUSTED, 0);
        if (state != reset) return original.call(level, pos, reset, flags);
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        return true;
    }
}
