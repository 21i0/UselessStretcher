package com.sorrowmist.useless.stretcher.storytest;

import com.mojang.logging.LogUtils;
import com.sorrowmist.useless.stretcher.client.StaffScreen;
import com.sorrowmist.useless.stretcher.client.WondrousStaffConfigScreen;
import com.sorrowmist.useless.stretcher.content.entity.StaffPhaseManager;
import com.sorrowmist.useless.stretcher.init.ModItems;
import com.sorrowmist.useless.stretcher.init.StretcherComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;

import java.util.Objects;
import java.util.function.Consumer;

/** Private integrated-client check. Call after the disposable world has joined. */
public final class StaffPhasePlayerEntryChecks {
    private static final double X = 5.5;
    private static final double Y = 121;
    private static final int TUNNEL = 23;
    private static final int WALL = 37;
    private static final int WALL_END = 55;
    private static int stage;
    private static int ticks;
    private static int age;
    private static int airSamples;
    private static int tunnelSamples;
    private static int wallSamples;
    private static int ladderSamples;
    private static double airDistance;
    private static double tunnelDistance;
    private static double wallDistance;
    private static double previousZ;
    private static float maxLegSwing;
    private static volatile int serverStep;
    private static volatile Throwable serverError;
    private static ItemStack originalHand;

    private StaffPhasePlayerEntryChecks() {}

    public static boolean tick(Minecraft client) {
        if (client.player == null || client.getSingleplayerServer() == null || client.getOverlay() != null) return false;
        try {
            check(++ticks < 400, "phase client check timed out at stage " + stage + ", serverStep=" + serverStep);
            if (serverError != null) throw new AssertionError("phase server assertion failed", serverError);
            LocalPlayer player = client.player;
            if (ticks % 80 == 0) {
                LogUtils.getLogger().info("STAFF PHASE PLAYER ENTRY waiting at stage={}, serverStep={}, pos={}, pose={}, grounded={}",
                        stage, serverStep, player.position(), player.getPose(), player.onGround());
            }
            switch (stage) {
                case 0 -> {
                    check(ModList.get().isLoaded("useless_mod"), "Useless Mod must be loaded");
                    client.setScreen(null);
                    onServer(client, 1, StaffPhasePlayerEntryChecks::prepareCourse);
                    stage = 1;
                }
                case 1 -> {
                    if (serverStep != 1 || !player.getMainHandItem().is(ModItems.WONDROUS_STAFF.get())
                            || Math.abs(player.getY() - Y) > 0.01 || !player.onGround()
                            || !client.level.getBlockState(new BlockPos(5, 122, WALL)).is(Blocks.STONE)) break;
                    check(!player.getAbilities().flying && !phaseEnabled(player.getMainHandItem()), "normal survival before X");
                    toggleFromStaffScreen(client);
                    stage = 2;
                }
                case 2 -> {
                    if (!phaseEnabled(player.getMainHandItem()) || !player.getAbilities().flying
                            || !StaffPhaseManager.noPhysics(player)) break;
                    previousZ = player.getZ();
                    client.options.keyUp.setDown(true);
                    client.options.keySprint.setDown(true);
                    stage = 3;
                }
                case 3 -> {
                    sampleFlight(client, player);
                    if (player.getZ() < WALL + 5) break;
                    releaseMovement(client);
                    check(airSamples >= 4 && tunnelSamples >= 6 && wallSamples >= 3 && ladderSamples >= 3,
                            "must sample all sections: " + airSamples + "/" + tunnelSamples + "/" + wallSamples + "/" + ladderSamples);
                    double openSpeed = airDistance / airSamples;
                    check(openSpeed > 0.7 && tunnelDistance / tunnelSamples >= openSpeed * 0.95
                            && wallDistance / wallSamples >= openSpeed * 0.95,
                            "narrow and solid sections must keep open-air sprint speed: " + openSpeed + "/"
                                    + tunnelDistance / tunnelSamples + "/" + wallDistance / wallSamples);
                    check(maxLegSwing > 0.3F, "player model's legs must swing in air, max=" + maxLegSwing);
                    age = 0;
                    stage = 4;
                }
                case 4 -> {
                    if (++age == 3) {
                        // Let the ordinary move packets reach the server before inspecting it.
                        onServer(client, 2, serverPlayer -> {
                            check(phaseEnabled(serverPlayer.getMainHandItem()) && StaffPhaseManager.noPhysics(serverPlayer)
                                    && serverPlayer.getAbilities().flying && !serverPlayer.isCreative() && !serverPlayer.isSpectator(),
                                    "settings screen sent phase toggle to the actual survival player");
                            check(serverPlayer.getZ() >= WALL && serverPlayer.getZ() < WALL_END
                                    && serverPlayer.getPose() == Pose.STANDING, "server accepted movement into solid stone standing");
                        });
                    }
                    if (serverStep != 2) break;
                    check(player.getZ() < WALL_END, "must switch off inside the wall");
                    toggleFromStaffScreen(client);
                    stage = 5;
                }
                case 5 -> {
                    if (phaseEnabled(player.getMainHandItem()) || StaffPhaseManager.noPhysics(player)
                            || player.getZ() >= TUNNEL || !player.onGround()) break;
                    check(!player.getAbilities().flying && player.getPose() == Pose.STANDING,
                            "toggling off inside a wall returned to standing-safe ground and restored survival abilities");
                    onServer(client, 3, serverPlayer -> {
                        check(!phaseEnabled(serverPlayer.getMainHandItem()) && !StaffPhaseManager.noPhysics(serverPlayer)
                                && !serverPlayer.getAbilities().flying && serverPlayer.getZ() < TUNNEL,
                                "server restored collision and returned to the last safe standing position");
                        serverPlayer.setDeltaMovement(Vec3.ZERO);
                        serverPlayer.connection.teleport(X, Y + 3, 10.5, 0, 0);
                    });
                    stage = 6;
                }
                case 6 -> {
                    if (serverStep != 3 || Math.abs(player.getZ() - 10.5) > 0.05
                            || Math.abs(player.getY() - Y) > 0.05 || !player.onGround()) break;
                    onServer(client, 4, serverPlayer -> {
                        serverPlayer.setDeltaMovement(Vec3.ZERO);
                        serverPlayer.connection.teleport(X, Y, WALL - 2.5, 0, 0);
                    });
                    stage = 7;
                }
                case 7 -> {
                    if (serverStep != 4 || player.getZ() < WALL - 3
                            || !player.isVisuallyCrawling() || !player.isMovingSlowly()) break;
                    client.options.keyUp.setDown(true);
                    age = 0;
                    stage = 8;
                }
                case 8 -> {
                    if (++age < 40) break;
                    releaseMovement(client);
                    check(player.isVisuallyCrawling() && player.isMovingSlowly()
                            && player.getZ() > WALL - 1 && player.getZ() < WALL && player.horizontalCollision,
                            "ordinary collision, crawling and slow input returned: position=" + player.position());
                    onServer(client, 5, serverPlayer -> {
                        serverPlayer.setItemInHand(InteractionHand.MAIN_HAND, originalHand);
                        serverPlayer.inventoryMenu.broadcastChanges();
                        serverPlayer.connection.teleport(X, Y, 0.5, 0, 0);
                    });
                    stage = 9;
                }
                case 9 -> {
                    if (serverStep != 5 || player.getZ() > 1) break;
                    LogUtils.getLogger().info(
                            "STAFF PHASE PLAYER ENTRY PASSED: X screen and real movement; open={}, tunnel={}, wall={} blocks/tick, {} ladder samples, leg swing={}; safe exit, gravity, crawl, slowdown and wall collision restored",
                            airDistance / airSamples, tunnelDistance / tunnelSamples, wallDistance / wallSamples,
                            ladderSamples, maxLegSwing);
                    stage = 10;
                    return true;
                }
                case 10 -> { return true; }
                default -> throw new IllegalStateException("Unknown phase stage " + stage);
            }
            return false;
        } catch (RuntimeException | Error error) {
            releaseMovement(client);
            throw error;
        }
    }

    private static void prepareCourse(ServerPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        originalHand = player.getMainHandItem().copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.WONDROUS_STAFF.get()));
        check(!StaffPhaseManager.state(player).phase(), "fixture must start without an already active staff");
        var level = player.serverLevel();
        for (int z = -2; z <= WALL_END + 1; z++) {
            for (int x = 3; x <= 7; x++) {
                level.setBlock(new BlockPos(x, 120, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int y = 121; y <= 124; y++) {
                    boolean stone = z >= WALL && z < WALL_END || z >= TUNNEL && z < WALL && y == 122
                            || z >= 29 && z <= 35 && x == 4 && y == 121;
                    level.setBlock(new BlockPos(x, y, z), stone ? Blocks.STONE.defaultBlockState()
                            : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (int z = 29; z <= 35; z++) {
            level.setBlock(new BlockPos(5, 121, z), Blocks.LADDER.defaultBlockState()
                    .setValue(LadderBlock.FACING, Direction.EAST), Block.UPDATE_CLIENTS);
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(X, Y, 0.5, 0, 0);
        player.inventoryMenu.broadcastChanges();
    }

    private static void sampleFlight(Minecraft client, LocalPlayer player) {
        double z = player.getZ();
        double distance = z - previousZ;
        previousZ = z;
        check(Math.abs(player.getY() - Y) < 0.05 && player.getPose() == Pose.STANDING && !player.isMovingSlowly()
                && !player.horizontalCollision, "phase must hover standing, with normal input: " + player.position() + " " + player.getPose());
        if (z >= 9) {
            check(player.input.forwardImpulse >= 0.98F && player.isSprinting(), "phase kept full sprint input at z=" + z);
            var renderer = (PlayerRenderer) client.getEntityRenderDispatcher().getRenderer(player);
            var model = renderer.getModel();
            float limbSwing = player.walkAnimation.position(1);
            float swingAmount = player.walkAnimation.speed(1);
            model.prepareMobModel(player, limbSwing, swingAmount, 1);
            model.setupAnim(player, limbSwing, swingAmount, player.tickCount, 0, 0);
            if (model.leftLeg.xRot * model.rightLeg.xRot < 0) {
                maxLegSwing = Math.max(maxLegSwing, Math.abs(model.leftLeg.xRot));
            }
        }
        if (z >= 11 && z < TUNNEL - 1) {
            airSamples++;
            airDistance += distance;
        } else if (z >= TUNNEL + 1 && z < WALL - 1) {
            tunnelSamples++;
            tunnelDistance += distance;
        } else if (z >= WALL + 1) {
            wallSamples++;
            wallDistance += distance;
        }
        if (client.level.getBlockState(player.blockPosition()).is(Blocks.LADDER)) {
            check(!player.onClimbable(), "ladders cannot clamp phase flight");
            ladderSamples++;
        }
    }

    private static boolean phaseEnabled(ItemStack staff) {
        return staff.getOrDefault(StretcherComponents.WONDROUS_STAFF_PHASE_ENABLED.get(), false);
    }

    private static void toggleFromStaffScreen(Minecraft client) {
        long window = client.getWindow().getWindow();
        client.keyboardHandler.keyPress(window, GLFW.GLFW_KEY_X, 0, GLFW.GLFW_PRESS, 0);
        client.keyboardHandler.keyPress(window, GLFW.GLFW_KEY_X, 0, GLFW.GLFW_RELEASE, 0);
        check(client.screen instanceof StaffScreen, "X opened the production staff screen");
        ((StaffScreen) client.screen).navigate(StaffScreen.Tab.MAIN);
        check(client.screen instanceof WondrousStaffConfigScreen, "main staff tab opened");
        var screen = (WondrousStaffConfigScreen) client.screen;
        AbstractWidget phase = widget(screen, "phaseButton");
        if (phase == null) {
            click(screen, widget(screen, "extrasFoldText"));
            phase = widget(screen, "phaseButton");
        }
        click(screen, phase);
        screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
        check(client.screen == null, "Escape closed the production staff screen");
    }

    private static AbstractWidget widget(WondrousStaffConfigScreen screen, String name) {
        try {
            var field = WondrousStaffConfigScreen.class.getDeclaredField(name);
            field.setAccessible(true);
            return (AbstractWidget) field.get(screen);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Unable to find " + name + " in the production screen", error);
        }
    }

    private static void click(WondrousStaffConfigScreen screen, AbstractWidget widget) {
        check(widget != null && screen.mouseClicked(widget.getX() + widget.getWidth() / 2.0,
                widget.getY() + widget.getHeight() / 2.0, 0), "staff option widget accepted actual mouse click");
    }

    private static void onServer(Minecraft client, int nextStep, Consumer<ServerPlayer> action) {
        var server = Objects.requireNonNull(client.getSingleplayerServer());
        var id = client.player.getUUID();
        server.execute(() -> {
            try {
                action.accept(Objects.requireNonNull(server.getPlayerList().getPlayer(id)));
                serverStep = nextStep;
            } catch (Throwable error) {
                serverError = error;
            }
        });
    }

    private static void releaseMovement(Minecraft client) {
        client.options.keyUp.setDown(false);
        client.options.keySprint.setDown(false);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
