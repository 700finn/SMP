package de.smp.core;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;

/** Schutz im Umkreis des Spawns: kein Abbauen/Bauen, kein Hunger, kein Angreifen. */
public class SpawnProtect implements Listener {
    private final SmpCore p;

    public SpawnProtect(SmpCore p) {
        this.p = p;
    }

    public boolean inSpawn(Location l) {
        Location s = p.data.spawn();
        if (s == null || l.getWorld() != s.getWorld()) return false;
        double r = p.getConfig().getDouble("spawn.protect-radius", 40);
        double dx = l.getX() - s.getX(), dz = l.getZ() - s.getZ();
        return dx * dx + dz * dz <= r * r;
    }

    private boolean bypass(Player pl) {
        return pl.hasPermission("smp.spawn.bypass");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player pl = e.getPlayer();
        if (!bypass(pl) && inSpawn(e.getBlock().getLocation())) {
            e.setCancelled(true);
            p.msg(pl, "<red>Am Spawn darfst du nichts abbauen.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player pl = e.getPlayer();
        if (!bypass(pl) && inSpawn(e.getBlock().getLocation())) {
            e.setCancelled(true);
            p.msg(pl, "<red>Am Spawn darfst du nichts bauen.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Player pl = e.getPlayer();
        if (!bypass(pl) && inSpawn(e.getBlock().getLocation())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player pl && inSpawn(pl.getLocation()) && e.getFoodLevel() < pl.getFoodLevel()) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        Player a = null;
        if (e.getDamager() instanceof Player x) a = x;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player x) a = x;
        if (a == null || bypass(a)) return;
        boolean victimInSpawn = e.getEntity() instanceof Player && inSpawn(e.getEntity().getLocation());
        if (inSpawn(a.getLocation()) || victimInSpawn) {
            e.setCancelled(true);
            if (e.getDamager() instanceof Player) p.msg(a, "<red>Am Spawn darfst du nicht kaempfen.");
        }
    }
}
