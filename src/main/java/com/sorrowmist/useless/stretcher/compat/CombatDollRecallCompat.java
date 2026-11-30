package com.sorrowmist.useless.stretcher.compat;

import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforgespi.language.IModInfo;

import java.util.Set;

public final class CombatDollRecallCompat {
    public static final String MOD_ID = "two_i_combat_doll";
    private static final String STRETCHER_KEY_MARKER = "com.twoi.combatdoll.compat.StretcherRecallKeyV1";
    private static final Set<String> COMBAT_KEY_VERSIONS = Set.of(
            "1.21.1-1.3.0", "1.21.1-1.3.1", "1.21.1-1.3.2", "1.21.1-1.3.3", "1.21.1-1.3.4",
            "1.21.1-1.3.5-beta.1", "1.21.1-1.3.5", "1.21.1-1.3.6-beta.1", "1.21.1-1.3.6-beta.2",
            "1.21.1-1.3.6-beta.3");

    private CombatDollRecallCompat() { }

    public static boolean usesCombatDollKeyDuringLoading() {
        var loading = FMLLoader.getLoadingModList();
        return loading == null ? usesCombatDollKey() : loading.getMods().stream()
                .filter(mod -> MOD_ID.equals(mod.getModId())).anyMatch(CombatDollRecallCompat::ownsRecallKey);
    }

    public static boolean usesCombatDollKey() {
        var mods = ModList.get();
        return mods != null && mods.getModContainerById(MOD_ID)
                .map(container -> ownsRecallKey(container.getModInfo())).orElse(false);
    }

    private static boolean ownsRecallKey(IModInfo mod) {
        if (!COMBAT_KEY_VERSIONS.contains(mod.getVersion().toString())) return false;
        try {
            // The optional marker promises that the combat mod uses and bridges our key.
            Class.forName(STRETCHER_KEY_MARKER, false, CombatDollRecallCompat.class.getClassLoader());
            return false;
        } catch (ClassNotFoundException absent) {
            return true;
        }
    }
}
