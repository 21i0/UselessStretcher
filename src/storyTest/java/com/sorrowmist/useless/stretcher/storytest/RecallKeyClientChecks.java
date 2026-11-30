package com.sorrowmist.useless.stretcher.storytest;

import com.mojang.logging.LogUtils;
import com.sorrowmist.useless.stretcher.compat.CombatDollRecallCompat;
import com.sorrowmist.useless.stretcher.content.entity.TwoIDollService;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.UUID;

/** Exercises the registered control through KeyboardHandler and the actual server payload listener. */
public final class RecallKeyClientChecks {
    private static final String LEGACY_KEY = "key.useless_stretcher.two_i_remote_reclaim";
    private static final String COMBAT_KEY = "key.two_i_combat_doll.two_i_remote_reclaim";
    private static final String LEGACY_DOLL = "useless_stretcher:two_i_doll";
    private static final String COMBAT_DOLL = "two_i_combat_doll:combat_doll";
    private static final String COMBAT_DOLL_ITEM = "two_i_combat_doll:two_i_doll";
    private static final ResourceLocation LEGACY_STARFIELD = ResourceLocation.parse("useless_stretcher:two_i_starfield");
    private static final ResourceLocation COMBAT_STARFIELD = ResourceLocation.parse("two_i_combat_doll:two_i_starfield");
    private static final String LABEL = "Recall key verification doll ";
    private static volatile Fixture fixture;
    private static volatile Throwable serverFailure;
    private static volatile boolean verified;
    private static boolean combatInstalled;
    private static int stage;
    private static int ticks;
    private static int keyCode;
    private static Vec3 returnPoint;

    private RecallKeyClientChecks() { }

    /** Called from the integrated client fixture after world join. True when all recall checks pass. */
    public static boolean tick(Minecraft client) {
        if (serverFailure != null) throw new AssertionError("Recall server verification failed", serverFailure);
        if (client.player == null || client.level == null || client.getSingleplayerServer() == null
                || client.screen != null || client.isPaused()) return false;
        check(++ticks < 650, "recall timeout at stage " + stage);
        if (stage == 0) {
            combatInstalled = ModList.get().isLoaded(CombatDollRecallCompat.MOD_ID);
            var keys = Arrays.stream(client.options.keyMappings)
                    .filter(key -> key.getName().equals(LEGACY_KEY) || key.getName().equals(COMBAT_KEY)).toList();
            check(keys.size() == 1, "exactly one visible recall binding, found " + keys.size());
            var key = keys.getFirst();
            check(key.getName().equals(CombatDollRecallCompat.usesCombatDollKey() ? COMBAT_KEY : LEGACY_KEY),
                    "recall binding belongs to the active provider");
            keyCode = Integer.getInteger("stretcher165.recallKey", GLFW.GLFW_KEY_B);
            check(key.matches(keyCode, 0), "active mapping keeps its expected bind");
            LogUtils.getLogger().info("RECALL CHECK visible mapping {} code {}", key.getName(), keyCode);
            prepare(client, LEGACY_DOLL);
            stage = 1;
        } else if (stage == 1 || stage == 3) {
            var active = fixture;
            if (active == null || client.level.getEntity(active.entityId()) == null
                    || client.player.position().distanceToSqr(active.playerPos()) > 0.1D
                    || Math.abs(client.player.getXRot() - active.pitch()) > 0.5F) return false;
            press(client);
            stage++;
        } else if (stage == 2 || stage == 4) {
            if (client.level.getEntity(fixture.entityId()) != null) return false;
            if (!verified) {
                verifyServerReclaim(client, fixture);
                stage += 10;
            }
        } else if (stage == 12 && verified && combatInstalled) {
            prepare(client, COMBAT_DOLL);
            stage = 3;
        } else if ((stage == 12 || stage == 14) && verified) {
            returnPoint = client.player.position();
            enterStarfield(client, false);
            stage = 21;
        } else if (stage == 21 || stage == 23) {
            ResourceLocation dimension = stage == 21 ? LEGACY_STARFIELD : COMBAT_STARFIELD;
            if (!verified || !client.level.dimension().location().equals(dimension)) return false;
            press(client);
            stage++;
        } else if (stage == 22 || stage == 24) {
            if (!client.level.dimension().equals(Level.OVERWORLD)
                    || client.player.position().distanceToSqr(returnPoint) > 4.0D) return false;
            LogUtils.getLogger().info("RECALL CHECK key returned from {}", stage == 22 ? LEGACY_STARFIELD : COMBAT_STARFIELD);
            if (stage == 22 && combatInstalled) {
                enterStarfield(client, true);
                stage = 23;
                return false;
            }
            LogUtils.getLogger().info("RECALL KEY CHECKS PASSED combatInstalled={}", combatInstalled);
            return true;
        }
        return false;
    }

    private static void press(Minecraft client) {
        long window = client.getWindow().getWindow();
        client.keyboardHandler.keyPress(window, keyCode, 0, GLFW.GLFW_PRESS, 0);
        client.keyboardHandler.keyPress(window, keyCode, 0, GLFW.GLFW_RELEASE, 0);
    }

    private static void enterStarfield(Minecraft client, boolean combat) {
        verified = false;
        var server = client.getSingleplayerServer();
        UUID playerId = client.player.getUUID();
        server.execute(() -> {
            try {
                ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                boolean entered = combat
                        ? (boolean) Class.forName("com.twoi.combatdoll.companion.content.entity.TwoIDollService")
                                .getMethod("sendPlayerToStarfield", ServerPlayer.class).invoke(null, player)
                        : TwoIDollService.sendPlayerToStarfield(player);
                check(entered, "enter the real " + (combat ? "combat" : "legacy") + " starfield");
                verified = true;
            } catch (Throwable error) {
                serverFailure = error;
            }
        });
    }

    private static void prepare(Minecraft client, String entityKey) {
        fixture = null;
        verified = false;
        var server = client.getSingleplayerServer();
        UUID playerId = client.player.getUUID();
        server.execute(() -> {
            try {
                ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                check(player != null && player.level().dimension().equals(Level.OVERWORLD), "recall fixture needs overworld");
                var level = player.serverLevel();
                BlockPos center = player.blockPosition().atY(110);
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 4; dz++) {
                    level.setBlockAndUpdate(center.offset(dx, -1, dz), Blocks.STONE.defaultBlockState());
                    for (int dy = 0; dy <= 2; dy++) {
                        level.setBlockAndUpdate(center.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
                Vec3 playerPos = Vec3.atBottomCenterOf(center);
                var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(entityKey));
                var doll = (Mob) type.create(level);
                check(doll != null, "spawn real " + entityKey + " entity");
                doll.getClass().getMethod("setOwnerId", UUID.class).invoke(doll, playerId);
                doll.setNoAi(true);
                String label = LABEL + entityKey;
                var itemId = ResourceLocation.parse(entityKey.equals(COMBAT_DOLL) ? COMBAT_DOLL_ITEM : LEGACY_DOLL);
                check(BuiltInRegistries.ITEM.containsKey(itemId), "registered fixture item " + itemId);
                var carrier = new ItemStack(BuiltInRegistries.ITEM.get(itemId));
                carrier.set(DataComponents.CUSTOM_NAME, Component.literal(label));
                doll.getClass().getMethod("restoreFromItem", ItemStack.class).invoke(doll, carrier);
                Vec3 dollPos = playerPos.add(0, 0, 3);
                doll.moveTo(dollPos, 0, 0);
                check(level.addFreshEntity(doll), "register real " + entityKey + " entity");
                double targetY = doll.getBoundingBox().getCenter().y();
                float pitch = (float) Math.toDegrees(Math.atan2(playerPos.y() + player.getEyeHeight() - targetY, 3));
                player.connection.teleport(playerPos.x(), playerPos.y(), playerPos.z(), 0, pitch);
                fixture = new Fixture(doll.getId(), doll, playerPos, pitch, label);
            } catch (Throwable error) {
                serverFailure = error;
            }
        });
    }

    private static void verifyServerReclaim(Minecraft client, Fixture active) {
        var server = client.getSingleplayerServer();
        UUID playerId = client.player.getUUID();
        server.execute(() -> {
            try {
                ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                check(active.entity().isRemoved(), "server removed the aimed owned doll");
                int count = 0;
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    var stack = player.getInventory().getItem(slot);
                    if (stack.getHoverName().getString().equals(active.label())) count += stack.getCount();
                }
                check(count == 1, "server returned exactly one matching doll stack");
                LogUtils.getLogger().info("RECALL CHECK key returned {}", active.label());
                verified = true;
            } catch (Throwable error) {
                serverFailure = error;
            }
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private record Fixture(int entityId, Entity entity, Vec3 playerPos, float pitch, String label) { }
}
