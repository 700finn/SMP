package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.*;
import org.bukkit.command.CommandSender;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class AntiCheat implements Listener {
    private static class St {
        double pts;
        String last = "";
        int air;
        long vel, tp, alert;
        final ArrayDeque<Long> clicks = new ArrayDeque<>();
    }

    private final SmpCore p;
    private final Map<UUID, St> states = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> viewed = new HashMap<>();

    public AntiCheat(SmpCore p) {
        this.p = p;
        // Punkte sinken alle 60 Sekunden um 1
        Bukkit.getScheduler().runTaskTimer(p, () -> states.entrySet().removeIf(en -> {
            St x = en.getValue();
            x.pts = Math.max(0, x.pts - 1);
            return x.pts <= 0 && Bukkit.getPlayer(en.getKey()) == null;
        }), 1200L, 1200L);
    }

    private St s(Player pl) {
        return states.computeIfAbsent(pl.getUniqueId(), k -> new St());
    }

    private void flag(Player pl, String check, double w, String info) {
        if (pl.hasPermission("smp.sus.bypass")) return;
        St x = s(pl);
        x.pts += w;
        x.last = check + " (" + info + ")";
        double thr = p.getConfig().getDouble("anticheat.threshold", 5);
        long now = System.currentTimeMillis();
        if (x.pts >= thr && now - x.alert > 10000) {
            x.alert = now;
            String m = "<red><bold>[AC]</bold> <click:run_command:'/sus view " + pl.getName() + "'><yellow>" + pl.getName()
                    + "</yellow></click> <gray>" + x.last + " <red>" + (int) x.pts + " Pkt";
            for (Player a : Bukkit.getOnlinePlayers()) if (a.hasPermission("smp.sus")) a.sendMessage(SmpCore.c(m));
        }
    }

    // ---------- Checks ----------
    private boolean nearGround(Location l) {
        for (double dx = -0.3; dx <= 0.3; dx += 0.3) {
            for (double dz = -0.3; dz <= 0.3; dz += 0.3) {
                var b = l.clone().add(dx, -0.3, dz).getBlock();
                if (!b.isPassable() || b.isLiquid()) return true;
            }
        }
        return !l.getBlock().isPassable();
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player pl = e.getPlayer();
        Location f = e.getFrom(), t = e.getTo();
        if (t == null || (f.getX() == t.getX() && f.getY() == t.getY() && f.getZ() == t.getZ())) return;
        GameMode gm = pl.getGameMode();
        if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) return;
        St x = s(pl);
        if (pl.getAllowFlight() || pl.isFlying() || pl.isGliding() || pl.isInsideVehicle() || pl.isRiptiding() || pl.isDead()) {
            x.air = 0;
            return;
        }
        long now = System.currentTimeMillis();
        boolean exempt = now - x.vel < 1500 || now - x.tp < 1500;
        double dx = t.getX() - f.getX(), dy = t.getY() - f.getY(), dz = t.getZ() - f.getZ();

        // Speed
        double h = Math.hypot(dx, dz);
        double max = p.getConfig().getDouble("anticheat.speed-limit", 0.9);
        PotionEffect sp = pl.getPotionEffect(PotionEffectType.SPEED);
        if (sp != null) max += (sp.getAmplifier() + 1) * 0.15;
        if (!exempt && h > max) flag(pl, "Speed", 1, String.format(Locale.ROOT, "%.2f Bloecke/Tick", h));

        // Fly
        boolean ground = nearGround(t) || pl.isInWater() || pl.isInLava() || pl.isClimbing()
                || pl.hasPotionEffect(PotionEffectType.LEVITATION) || pl.hasPotionEffect(PotionEffectType.SLOW_FALLING);
        if (ground) x.air = 0;
        else x.air++;
        if (!exempt && x.air > 12 && Math.abs(dy) < 0.03) {
            flag(pl, "Fly (Hover)", 2, x.air + " Ticks in der Luft");
        } else if (!exempt && x.air > 20 && dy > 0.1 && !pl.hasPotionEffect(PotionEffectType.JUMP_BOOST)) {
            flag(pl, "Fly (Steigen)", 2, String.format(Locale.ROOT, "dy %.2f", dy));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (e.getCause() != DamageCause.ENTITY_ATTACK || !(e.getDamager() instanceof Player a)) return;
        GameMode gm = a.getGameMode();
        if (gm != GameMode.SURVIVAL && gm != GameMode.ADVENTURE) return;
        BoundingBox bb = e.getEntity().getBoundingBox();
        Vector eye = a.getEyeLocation().toVector();
        Vector closest = new Vector(
                Math.max(bb.getMinX(), Math.min(eye.getX(), bb.getMaxX())),
                Math.max(bb.getMinY(), Math.min(eye.getY(), bb.getMaxY())),
                Math.max(bb.getMinZ(), Math.min(eye.getZ(), bb.getMaxZ())));
        double d = eye.distance(closest);
        double lim = p.getConfig().getDouble("anticheat.reach-limit", 3.5) + (a.getPing() > 150 ? 0.3 : 0);
        if (d > lim) flag(a, "Reach", 2, String.format(Locale.ROOT, "%.2f Bloecke", d));
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent e) {
        if (e.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player pl = e.getPlayer();
        St x = s(pl);
        long now = System.currentTimeMillis();
        x.clicks.addLast(now);
        while (!x.clicks.isEmpty() && now - x.clicks.peekFirst() > 1000) x.clicks.pollFirst();
        if (x.clicks.size() > p.getConfig().getInt("anticheat.cps-limit", 22)) {
            flag(pl, "AutoClicker", 1, x.clicks.size() + " CPS");
        }
    }

    // Ausnahmen: Knockback, Explosionen (z.B. Wind Charge), Teleports, Elytra-Landung
    @EventHandler
    public void onVel(PlayerVelocityEvent e) {
        s(e.getPlayer()).vel = System.currentTimeMillis();
    }

    @EventHandler
    public void onTp(PlayerTeleportEvent e) {
        s(e.getPlayer()).tp = System.currentTimeMillis();
    }

    @EventHandler
    public void onGlide(org.bukkit.event.entity.EntityToggleGlideEvent e) {
        if (e.getEntity() instanceof Player pl) s(pl).vel = System.currentTimeMillis();
    }

    @EventHandler
    public void onDmg(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player pl)) return;
        DamageCause c = e.getCause();
        if (c == DamageCause.BLOCK_EXPLOSION || c == DamageCause.ENTITY_EXPLOSION
                || c == DamageCause.ENTITY_ATTACK || c == DamageCause.PROJECTILE) {
            s(pl).vel = System.currentTimeMillis();
        }
    }

    // ---------- /sus, /sustp ----------
    public void list(CommandSender sender) {
        double thr = p.getConfig().getDouble("anticheat.threshold", 5);
        List<Map.Entry<UUID, St>> l = new ArrayList<>();
        for (var en : states.entrySet()) if (en.getValue().pts >= thr) l.add(en);
        l.sort((a, b) -> Double.compare(b.getValue().pts, a.getValue().pts));
        if (l.isEmpty()) {
            p.msg(sender, "<green>Aktuell ist niemand verdaechtig.");
            return;
        }
        sender.sendMessage(SmpCore.c("<red><bold>Verdaechtige Spieler</bold> <gray>(Klick = ansehen, dann /sustp)"));
        for (var en : l) {
            String name = Optional.ofNullable(Bukkit.getOfflinePlayer(en.getKey()).getName()).orElse("?");
            boolean on = Bukkit.getPlayer(en.getKey()) != null;
            sender.sendMessage(SmpCore.c("<click:run_command:'/sus view " + name + "'><hover:show_text:'<gray>Ansehen'>"
                    + (on ? "<green>● " : "<gray>● ") + "<yellow>" + name + "</yellow></hover></click> <red>"
                    + (int) en.getValue().pts + " Pkt <gray>- " + en.getValue().last));
        }
    }

    public void view(Player staff, String name) {
        Player t = Bukkit.getPlayerExact(name);
        if (t == null) {
            p.msg(staff, "<red>Spieler nicht online.");
            return;
        }
        viewed.put(staff.getUniqueId(), t.getUniqueId());
        St x = s(t);
        p.msg(staff, "<yellow>" + t.getName() + "<gray> | <red>" + (int) x.pts + " Pkt<gray> | " + x.last
                + " | Ping " + t.getPing() + "ms | Welt " + t.getWorld().getName());
        p.msg(staff, "<gray>Mit <yellow>/sustp<gray> teleportierst du dich zu ihm.");
    }

    public void clear(CommandSender s, String name) {
        Player t = Bukkit.getPlayerExact(name);
        if (t == null) {
            p.msg(s, "<red>Spieler nicht online.");
            return;
        }
        states.remove(t.getUniqueId());
        p.msg(s, "<green>Punkte von " + t.getName() + " zurueckgesetzt.");
    }

    public void tpLast(Player staff) {
        UUID id = viewed.get(staff.getUniqueId());
        Player t = id == null ? null : Bukkit.getPlayer(id);
        if (t == null) {
            p.msg(staff, "<red>Schau dir zuerst mit /sus jemanden an (oder er ist offline).");
            return;
        }
        staff.teleport(t);
        p.msg(staff, "<green>Teleportiert zu <yellow>" + t.getName());
    }
}
