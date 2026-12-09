package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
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

    public Combat(SmpCore p) {
        this.p = p;
    }

    public boolean tagged(Player pl) {
        Long t = tag.get(pl.getUniqueId());
        return t != null && t > System.currentTimeMillis();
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
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        tag.remove(v.getUniqueId());
        p.data.add(v.getUniqueId(), "deaths", 1);
        Player k = v.getKiller();
        if (k == null || k == v) return;
        p.data.add(k.getUniqueId(), "kills", 1);
        long shards = Math.round(p.getConfig().getInt("kill-shards", 5) * Perks.shardMult(k));
        if (shards > 0) {
            p.data.add(k.getUniqueId(), "shards", shards);
            p.msg(k, "<aqua>+" + shards + " Shards <gray>fuer den Kill");
        }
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
        if (List.of("/spawn", "/home", "/rtp", "/afk", "/shop", "/shardshop").contains(c)) {
            e.setCancelled(true);
            p.msg(e.getPlayer(), "<red>Das geht nicht im Kampf.");
        }
    }
}
