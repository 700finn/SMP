package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WindCharge;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Combat implements Listener {
    private final SmpCore p;
    private final Map<UUID, Long> tag = new HashMap<>();
    private final Map<UUID, Integer> streak = new HashMap<>();

    public Combat(SmpCore p) {
        this.p = p;
    }

    public boolean tagged(Player pl) {
        Long t = tag.get(pl.getUniqueId());
        return t != null && t > System.currentTimeMillis();
    }

    public int streak(UUID u) {
        return streak.getOrDefault(u, 0);
    }

    private void tag(Player pl) {
        boolean was = tagged(pl);
        tag.put(pl.getUniqueId(), System.currentTimeMillis() + p.getConfig().getInt("combat-seconds", 15) * 1000L);
        if (!was) p.msg(pl, "<red>Du bist im Kampf! Nicht ausloggen.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = null;
        if (e.getDamager() instanceof Player x) a = x;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player x) a = x;
        if (a == null || a == v) return;
        tag(v);
        tag(a);
    }

    // ---------- Balancing ----------
    /** Mace: Schadensgrenze und Cooldown nach einem Smash-Angriff. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMace(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player a)) return;
        if (a.getInventory().getItemInMainHand().getType() != Material.MACE) return;
        double cap = p.getConfig().getDouble("balance.mace-max-damage", 30);
        if (cap > 0 && e.getDamage() > cap) e.setDamage(cap);
        int cd = p.getConfig().getInt("balance.mace-smash-cooldown-seconds", 3);
        if (cd > 0 && a.getFallDistance() > 1.5f) {
            Bukkit.getScheduler().runTask(p, () -> a.setCooldown(Material.MACE, cd * 20));
        }
    }

    /** Wind Charge: eigener Cooldown. */
    @EventHandler
    public void onWind(ProjectileLaunchEvent e) {
        if (e.getEntity() instanceof WindCharge w && w.getShooter() instanceof Player pl) {
            int s = p.getConfig().getInt("balance.windcharge-cooldown-seconds", 2);
            if (s > 0) Bukkit.getScheduler().runTask(p, () -> pl.setCooldown(Material.WIND_CHARGE, s * 20));
        }
    }

    /** Im Kampf: Ender-Perlen-Cooldown (Standard 3 Sekunden statt 1). */
    @EventHandler
    public void onPearl(ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof EnderPearl pearl) || !(pearl.getShooter() instanceof Player pl) || !tagged(pl)) return;
        int ticks = p.getConfig().getInt("pearl-cooldown-seconds", 3) * 20;
        // einen Tick spaeter, damit der Standard-Cooldown von Minecraft ueberschrieben wird
        Bukkit.getScheduler().runTask(p, () -> pl.setCooldown(Material.ENDER_PEARL, ticks));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player pl = e.getPlayer();
        if (tagged(pl) && !pl.isDead()) {
            tag.remove(pl.getUniqueId());
            Bukkit.broadcast(SmpCore.c("<red>" + pl.getName() + " hat sich im Kampf ausgeloggt und ist gestorben."));
            pl.setHealth(0.0);
        }
        streak.remove(pl.getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        tag.remove(v.getUniqueId());
        p.data.add(v.getUniqueId(), "deaths", 1);
        int victimStreak = streak.getOrDefault(v.getUniqueId(), 0);
        streak.remove(v.getUniqueId());

        Player k = v.getKiller();
        if (k == null || k == v) return;
        p.data.add(k.getUniqueId(), "kills", 1);

        long shards = Math.round(p.getConfig().getInt("kill-shards", 5) * Perks.shardMult(k));
        if (shards > 0) {
            p.data.add(k.getUniqueId(), "shards", shards);
            p.msg(k, "<aqua>+" + shards + " Shards <gray>fuer den Kill");
        }

        // Killstreak
        int ks = streak.merge(k.getUniqueId(), 1, Integer::sum);
        if (ks > p.data.get(k.getUniqueId(), "beststreak")) p.data.set(k.getUniqueId(), "beststreak", ks);
        ConfigurationSection rs = p.getConfig().getConfigurationSection("killstreak.rewards");
        if (rs != null && rs.contains(String.valueOf(ks))) {
            long bonus = Math.round(rs.getInt(String.valueOf(ks)) * Perks.shardMult(k));
            p.data.add(k.getUniqueId(), "shards", bonus);
            Bukkit.broadcast(SmpCore.c("<gold>" + k.getName() + " hat eine <red><bold>" + ks + "er Killstreak<gold>! <aqua>+" + bonus + " Shards"));
        }
        if (victimStreak >= 5) {
            Bukkit.broadcast(SmpCore.c("<gray>" + k.getName() + " hat die <red>" + victimStreak + "er Killstreak<gray> von "
                    + v.getName() + " beendet."));
        }

        // Kopfgeld
        double b = p.data.get(v.getUniqueId(), "bounty");
        if (b > 0) {
            p.data.add(k.getUniqueId(), "money", b);
            p.data.set(v.getUniqueId(), "bounty", 0);
            Bukkit.broadcast(SmpCore.c("<gold>" + k.getName() + " hat das Kopfgeld auf " + v.getName()
                    + " kassiert: <green>$" + SmpCore.fmt(b)));
        }
    }

    @EventHandler
    public void onCmd(PlayerCommandPreprocessEvent e) {
        if (!tagged(e.getPlayer())) return;
        String c = e.getMessage().toLowerCase().split(" ")[0];
        if (List.of("/spawn", "/home", "/rtp", "/afk", "/shop", "/shardshop", "/tpa", "/tpahere", "/tpaccept", "/ah").contains(c)) {
            e.setCancelled(true);
            p.msg(e.getPlayer(), "<red>Das geht nicht im Kampf.");
        }
    }
}
