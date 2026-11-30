package com.sorrowmist.useless.stretcher.regression;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

import java.util.List;
import java.util.Set;

/** Runs on the server thread with the actual local player's right-click dispatch. */
public final class StaffArchaeologyChecks {
    private static final long SEED = 186_217L;
    private static final String CLAY_REWARD = "allthemodium:allthemodium_upgrade_smithing_template";
    private static final String SOUL_SAND_REWARD = "allthemodium:vibranium_upgrade_smithing_template";

    private StaffArchaeologyChecks() { }

    public static void run(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        check(ModList.get().isLoaded("useless_mod"), "Some Useless Things is loaded");
        BlockPos target = player.blockPosition().offset(2, 1, 0);
        BlockState previous = level.getBlockState(target);
        BlockState priorSupport = level.getBlockState(target.below());
        CompoundTag saved = saveBlockEntity(level, target);
        CompoundTag savedSupport = saveBlockEntity(level, target.below());
        ItemStack formerHand = player.getMainHandItem();
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(
                    ResourceLocation.parse("useless_stretcher:wondrous_staff"))));
            level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
            verify(player, level, target, "minecraft:suspicious_sand", "minecraft:archaeology/desert_pyramid", null);
            verify(player, level, target, "minecraft:suspicious_gravel", "minecraft:archaeology/trail_ruins_rare", null);
            verifyLegacyReward(player, level, target);
            verify(player, level, target, "allthemodium:suspicious_clay", "allthemodium:arch", CLAY_REWARD);
            verify(player, level, target, "allthemodium:suspicious_soul_sand", "allthemodium:arch2", SOUL_SAND_REWARD);
            if (ModList.get().isLoaded("lootr")) {
                verify(player, level, target, "lootr:suspicious_sand", "minecraft:archaeology/desert_pyramid", null);
                verify(player, level, target, "lootr:suspicious_gravel", "minecraft:archaeology/trail_ruins_rare", null);
                verify(player, level, target, "allthemodium:lootr_suspicious_clay", "allthemodium:arch", CLAY_REWARD);
                verify(player, level, target, "allthemodium:lootr_suspicious_soul_sand", "allthemodium:arch2", SOUL_SAND_REWARD);
            }
            LogUtils.getLogger().info("STRETCHER STAFF ARCHAEOLOGY PASSED");
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, formerHand);
            restore(level, target, previous, saved);
            restore(level, target.below(), priorSupport, savedSupport);
        }
    }

    private static void verify(ServerPlayer player, ServerLevel level, BlockPos pos, String blockId,
                               String tableId, String expectedItem) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(blockId));
        check(block != Blocks.AIR, "registered real archaeological block " + blockId);
        CompoundTag initial = new CompoundTag();
        initial.putString("LootTable", tableId);
        initial.putLong("LootTableSeed", SEED);
        BlockEntity entity = install(level, pos, block.defaultBlockState(), initial);
        check(entity != null, "native archaeological block entity " + blockId);

        // Exercise a block whose loot has already been unpacked by a normal brush stroke.
        ItemStack firstRoll = ItemStack.EMPTY;
        if (entity instanceof BrushableBlockEntity nativeBrush) {
            check(!nativeBrush.brush(level.getGameTime(), player, Direction.UP), "a normal stroke remains partial");
            check(!entity.saveWithoutMetadata(level.registryAccess()).getString("LootTable").equals(tableId),
                    "native stroke unpacked " + blockId);
            firstRoll = nativeBrush.getItem().copy();
            check(!firstRoll.isEmpty(), "the real loot table rolls an item for " + blockId);
        }
        for (int click = 1; click <= 6; click++) {
            ItemStack reward = brushOnce(player, level, pos);
            String actual = BuiltInRegistries.ITEM.getKey(reward.getItem()).toString();
            check(expectedItem == null || actual.equals(expectedItem), blockId + " uses the table reward: " + actual);
            check(firstRoll.isEmpty() || ItemStack.matches(firstRoll, reward), blockId + " repeats its seeded loot result");
            check(level.getBlockEntity(pos) == entity && level.getBlockState(pos).is(block),
                    blockId + " still has the same original block entity after click " + click);
            check(level.getBlockState(pos).getValue(BlockStateProperties.DUSTED) == 0,
                    blockId + " visible brushing state reset after click " + click);
            CompoundTag persisted = entity.saveWithoutMetadata(level.registryAccess());
            check(persisted.getString("LootTable").equals(tableId) && persisted.getLong("LootTableSeed") == SEED,
                    blockId + " retains the world-generated table and seed after click " + click);
            if (click == 3) {
                entity = install(level, pos, block.defaultBlockState(), persisted);
                check(entity != null, "persist and reload archaeological entity " + blockId);
            }
        }
        if (entity instanceof BrushableBlockEntity normalBrush) {
            AABB bounds = new AABB(pos.above());
            Set<ItemEntity> priorDrops = Set.copyOf(level.getEntitiesOfClass(ItemEntity.class, bounds));
            long tick = level.getGameTime();
            for (int stroke = 0; stroke < 10; stroke++) normalBrush.brush(tick + stroke * 10L, player, Direction.UP);
            check(!level.getBlockState(pos).is(block), "the normal brush still consumes " + blockId);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, bounds, drop -> !priorDrops.contains(drop))) {
                item.discard();
            }
        }
        LogUtils.getLogger().info("STRETCHER STAFF ARCHAEOLOGY {} passed six right-clicks, loot, reset and NBT round-trip", blockId);
    }

    private static void verifyLegacyReward(ServerPlayer player, ServerLevel level, BlockPos pos) {
        CompoundTag fixed = new CompoundTag();
        ItemStack reward = new ItemStack(Items.BRICK);
        fixed.put("item", reward.save(level.registryAccess()));
        // 1.6.4 retained only the rolled item and could leave a visually completed block behind.
        install(level, pos, Blocks.SUSPICIOUS_SAND.defaultBlockState().setValue(BlockStateProperties.DUSTED, 3), fixed);
        for (int click = 0; click < 3; click++) {
            check(ItemStack.matches(reward, brushOnce(player, level, pos)), "existing fixed reward still repeats");
            check(level.getBlockState(pos).getValue(BlockStateProperties.DUSTED) == 0, "existing dusted state resets");
        }
        LogUtils.getLogger().info("STRETCHER STAFF ARCHAEOLOGY legacy 1.6.4 resolved item passed");
    }

    private static ItemStack brushOnce(ServerPlayer player, ServerLevel level, BlockPos pos) {
        AABB bounds = new AABB(pos.above());
        Set<ItemEntity> previous = Set.copyOf(level.getEntitiesOfClass(ItemEntity.class, bounds));
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
        var action = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        check(action.consumesAction(), "normal player right click completes staff brushing: " + action);
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, bounds, item -> !previous.contains(item));
        check(drops.size() == 1, "exactly one native drop per complete right click, observed " + drops.size());
        ItemStack reward = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        check(!reward.isEmpty(), "native drop is non-empty");
        return reward;
    }

    private static CompoundTag saveBlockEntity(ServerLevel level, BlockPos pos) {
        BlockEntity block = level.getBlockEntity(pos);
        return block == null ? null : block.saveWithoutMetadata(level.registryAccess());
    }

    private static BlockEntity install(ServerLevel level, BlockPos pos, BlockState state, CompoundTag data) {
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, state);
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity != null && data != null) entity.loadWithComponents(data, level.registryAccess());
        return entity;
    }

    private static void restore(ServerLevel level, BlockPos pos, BlockState state, CompoundTag data) {
        install(level, pos, state, data);
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError("Staff archaeology: " + detail);
    }
}
