package com.sorrowmist.useless.stretcher.content.item;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

/** Uses Lootr's brush filler and inventory only when its optional brushable block is in use. */
public final class LootrStaffBrushLoot {
    @Nullable private static final Api API = findApi();

    private LootrStaffBrushLoot() { }

    public static boolean brush(BlockEntity block, ServerPlayer player, boolean hasLootTable,
                                BooleanSupplier action) {
        if (API == null) return action.getAsBoolean();
        Container refilled = null;
        try {
            Object result = API.inventory.invoke(null, block, player);
            if (!(result instanceof Container inventory) || inventory.getContainerSize() != 1) return false;
            if (inventory.getItem(0).isEmpty()) {
                if (!hasLootTable || !(boolean) API.hasOpened.invoke(block, player)) return false;
                SimpleContainer roll = new SimpleContainer(1);
                API.fill.invoke(API.getFiller.invoke(block), block, player, roll);
                ItemStack reward = roll.getItem(0);
                if (reward.isEmpty()) return false;
                refilled = inventory;
                inventory.setItem(0, reward);
            }
            return action.getAsBoolean();
        } catch (ReflectiveOperationException error) {
            LogUtils.getLogger().warn("Unable to brush Lootr archaeology block at {}", block.getBlockPos(), error);
            return false;
        } finally {
            // Only the staff can use the temporary refill. The normal opening path consumes it.
            if (refilled != null && !refilled.getItem(0).isEmpty()) {
                refilled.setItem(0, ItemStack.EMPTY);
                refilled.setChanged();
            }
        }
    }

    @Nullable
    private static Api findApi() {
        try {
            String prefix = "noobanidus.mods.lootr.common.api.";
            Class<?> provider = Class.forName(prefix + "data.ILootrInfoProvider");
            Class<?> api = Class.forName(prefix + "LootrAPI");
            Class<?> filler = Class.forName(prefix + "data.LootFiller");
            return new Api(api.getMethod("getInventory", provider, ServerPlayer.class),
                    provider.getMethod("hasServerOpened", Player.class),
                    provider.getMethod("getDefaultFiller"),
                    filler.getMethod("unpackLootTable", provider, Player.class, Container.class));
        } catch (ReflectiveOperationException | LinkageError error) {
            LogUtils.getLogger().warn("Lootr brush refill API is unavailable", error);
            return null;
        }
    }

    private record Api(Method inventory, Method hasOpened, Method getFiller, Method fill) { }
}
