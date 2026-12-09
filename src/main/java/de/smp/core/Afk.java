package de.smp.core;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.generator.ChunkGenerator;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class Afk implements Listener {
    private final SmpCore p;
    private final String wn;
    private final Map<UUID, Long> pending = new HashMap<>();
    private final Map<UUID, Long> next = new HashMap<>();
    private final Map<UUID, Integer> secs = new HashMap<>();

    public Afk(SmpCore p) {
        this.p = p;
        this.wn = p.getConfig().getString("afk.world", "afk");
    }

    /** Void-Welt ohne Terrain. */
    public static class VoidGen extends ChunkGenerator {
        @Override
        public Location getFixedSpawnLocation(World w, Random r) {
            return new Location(w, 0.5, 101, 0.5);
        }
    }

    public void init() {
        World w = Bukkit.getWorld(wn);
        if (w == null) w = new WorldCreator(wn).generator(new VoidGen()).createWorld();
        if (w == null) {
            p.getLogger().warning("AFK-Welt konnte nicht erstellt werden.");
            return;
        }
        w.setSpawnLocation(0, 101, 0);
        w.setDifficulty(Difficulty.PEACEFUL);
        w.setPVP(false);
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                Block b = w.getBlockAt(x, 100, z);
                if (b.getType() != Material.QUARTZ_BLOCK) b.setType(Material.QUARTZ_BLOCK, false);
            }
        }
        Bukkit.getScheduler().runTaskTimer(p, this::tick, 20L, 20L);
    }

    public boolean inAfk(Player pl) {
        return pl.getWorld().getName().equals(wn);
    }

    public void toggle(Player pl) {
        if (inAfk(pl)) {
            leave(pl);
            return;
        }
        World w = Bukkit.getWorld(wn);
        if (w == null) {
            p.msg(pl, "<red>Die AFK-Welt ist nicht geladen.");
            return;
        }
        UUID u = pl.getUniqueId();
        pl.teleport(new Location(w, 0.5, 101, 0.5));
        next.put(u, System.currentTimeMillis() + p.getConfig().getInt("afk.captcha-minutes", 5) * 60000L);
        pending.remove(u);
        secs.put(u, 0);
        p.msg(pl, "<aqua>Du sammelst jetzt AFK-Shards. <gray>/afk zum Verlassen.");
    }

    private void leave(Player pl) {
        Location sp = p.data.spawn();
        pl.teleport(sp != null ? sp : Bukkit.getWorlds().get(0).getSpawnLocation());
        pending.remove(pl.getUniqueId());
    }

    public void confirm(Player pl) {
        UUID u = pl.getUniqueId();
        if (pending.remove(u) != null) {
            next.put(u, System.currentTimeMillis() + p.getConfig().getInt("afk.captcha-minutes", 5) * 60000L);
            p.msg(pl, "<green>Bestaetigt, weiter geht's!");
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        int interval = p.getConfig().getInt("afk.shards-interval", 30);
        int amount = p.getConfig().getInt("afk.shards-amount", 1);
        long captchaMs = p.getConfig().getInt("afk.captcha-minutes", 5) * 60000L;
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (!inAfk(pl)) continue;
            UUID u = pl.getUniqueId();
            Long pd = pending.get(u);
            if (pd != null) {
                if (now > pd) {
                    leave(pl);
                    p.msg(pl, "<red>Du hast die AFK-Pruefung nicht bestaetigt.");
                }
                continue;
            }
            long nx = next.computeIfAbsent(u, k -> now + captchaMs);
            if (now >= nx) {
                pending.put(u, now + 30000L);
                pl.sendMessage(SmpCore.c("<click:run_command:'/afk confirm'><yellow><bold>[HIER KLICKEN]</bold></yellow></click> <gray>um zu bestaetigen, dass du noch da bist (30 Sekunden)."));
                pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
                continue;
            }
            int s = secs.merge(u, 1, Integer::sum);
            if (s >= interval) {
                secs.put(u, 0);
                long gain = Math.max(1, Math.round(amount * Perks.shardMult(pl)));
                p.data.add(u, "shards", gain);
                pl.sendActionBar(SmpCore.c("<aqua>+" + gain + " Shards"));
            }
        }
    }

    private boolean protectedFor(Player pl) {
        return inAfk(pl) && !pl.hasPermission("smp.admin");
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (protectedFor(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (protectedFor(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player pl && inAfk(pl)) e.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player pl && inAfk(pl)) e.setCancelled(true);
    }
}
