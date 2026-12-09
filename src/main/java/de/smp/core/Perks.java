package de.smp.core;

import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

/** Liest Rang-Vorteile aus Permissions wie smp.perk.homes.8 oder smp.perk.shards.50 (Bonus in Prozent). */
public final class Perks {
    private Perks() {
    }

    public static int max(Player pl, String prefix, int def) {
        int best = def;
        for (PermissionAttachmentInfo i : pl.getEffectivePermissions()) {
            if (!i.getValue()) continue;
            String perm = i.getPermission();
            if (!perm.startsWith(prefix)) continue;
            try {
                best = Math.max(best, Integer.parseInt(perm.substring(prefix.length())));
            } catch (NumberFormatException ignored) {
            }
        }
        return best;
    }

    public static int homes(Player pl, int def) {
        return max(pl, "smp.perk.homes.", def);
    }

    /** 1.0 = normal, 1.5 = +50% Shards */
    public static double shardMult(Player pl) {
        return 1.0 + max(pl, "smp.perk.shards.", 0) / 100.0;
    }

    /** 1.0 = normal, 1.25 = +25% Verkaufserloes */
    public static double sellMult(Player pl) {
        return 1.0 + max(pl, "smp.perk.sell.", 0) / 100.0;
    }
}
