package de.smp.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Staff implements CommandExecutor, Listener {
    private static final Map<String, String> PERM = Map.of(
            "freeze", "smp.freeze", "mute", "smp.mute", "unmute", "smp.mute", "vanish", "smp.vanish",
            "invsee", "smp.invsee", "staffchat", "smp.staffchat", "clearchat", "smp.clearchat");

    private final SmpCore p;
    private final File file;
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();
    private final Set<UUID> scOn = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> mutes = new ConcurrentHashMap<>();

    public Staff(SmpCore p) {
        this.p = p;
        this.file = new File(p.getDataFolder(), "mutes.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try {
                mutes.put(UUID.fromString(k), y.getLong(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private synchronized void saveMutes() {
        YamlConfiguration o = new YamlConfiguration();
        mutes.forEach((k, v) -> o.set(k.toString(), v));
        try {
            o.save(file);
        } catch (IOException e) {
            p.getLogger().warning("mutes.yml: " + e.getMessage());
        }
    }

    private Player target(CommandSender s, String[] a, int i) {
        if (a.length <= i) {
            p.msg(s, "<red>Bitte einen Spieler angeben.");
            return null;
        }
        Player t = Bukkit.getPlayerExact(a[i]);
        if (t == null) p.msg(s, "<red>Spieler nicht online.");
        return t;
    }

    private void staffMsg(String from, String msg) {
        Component line = SmpCore.c("<aqua><bold>[Staff]</bold> <white>" + from + "<gray>: ").append(Component.text(msg));
        for (Player o : Bukkit.getOnlinePlayers()) if (o.hasPermission("smp.staff")) o.sendMessage(line);
        Bukkit.getConsoleSender().sendMessage(line);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase();
        String need = PERM.get(n);
        if (need != null && !s.hasPermission(need)) {
            p.msg(s, "<red>Dafuer hast du keine Rechte.");
            return true;
        }
        Player pl = s instanceof Player x ? x : null;
        if (pl == null && Set.of("vanish", "invsee", "staffchat").contains(n)) {
            p.msg(s, "Dieser Befehl geht nur im Spiel.");
            return true;
        }

        switch (n) {
            case "freeze" -> {
                Player t = target(s, a, 0);
                if (t == null) return true;
                if (t.hasPermission("smp.staff") && !s.hasPermission("smp.admin")) {
                    p.msg(s, "<red>Teammitglieder kannst du nicht einfrieren.");
                    return true;
                }
                if (frozen.remove(t.getUniqueId())) {
                    p.msg(t, "<green>Du bist wieder frei.");
                    p.msg(s, "<green>" + t.getName() + " ist nicht mehr eingefroren.");
                } else {
                    frozen.add(t.getUniqueId());
                    p.msg(t, "<red><bold>Du wurdest eingefroren!</bold> <gray>Bleib online und schreibe im Chat.");
                    p.msg(s, "<green>" + t.getName() + " eingefroren.");
                }
            }
            case "mute" -> {
                if (a.length == 0) {
                    p.msg(s, "<red>/mute <Spieler> [Minuten]");
                    return true;
                }
                OfflinePlayer t = Bukkit.getOfflinePlayerIfCached(a[0]);
                if (t == null) {
                    p.msg(s, "<red>Spieler unbekannt.");
                    return true;
                }
                long until = Long.MAX_VALUE;
                if (a.length > 1) {
                    try {
                        until = System.currentTimeMillis() + Math.max(1, Long.parseLong(a[1])) * 60000L;
                    } catch (NumberFormatException e) {
                        p.msg(s, "<red>Minuten muessen eine Zahl sein.");
                        return true;
                    }
                }
                mutes.put(t.getUniqueId(), until);
                saveMutes();
                p.msg(s, "<green>" + t.getName() + " gemutet" + (until == Long.MAX_VALUE ? " (permanent)." : " fuer " + a[1] + " Min."));
            }
            case "unmute" -> {
                OfflinePlayer t = a.length > 0 ? Bukkit.getOfflinePlayerIfCached(a[0]) : null;
                if (t == null || mutes.remove(t.getUniqueId()) == null) {
                    p.msg(s, "<red>Der Spieler ist nicht gemutet.");
                    return true;
                }
                saveMutes();
                p.msg(s, "<green>" + t.getName() + " entmutet.");
            }
            case "vanish" -> {
                UUID u = pl.getUniqueId();
                if (vanished.remove(u)) {
                    for (Player o : Bukkit.getOnlinePlayers()) o.showPlayer(p, pl);
                    p.msg(pl, "<green>Du bist wieder sichtbar.");
                } else {
                    vanished.add(u);
                    for (Player o : Bukkit.getOnlinePlayers()) if (!o.hasPermission("smp.staff")) o.hidePlayer(p, pl);
                    p.msg(pl, "<aqua>Du bist jetzt unsichtbar (nur Team sieht dich).");
                }
            }
            case "invsee" -> {
                Player t = target(s, a, 0);
                if (t != null) pl.openInventory(t.getInventory());
            }
            case "staffchat" -> {
                if (a.length == 0) {
                    if (!scOn.remove(pl.getUniqueId())) {
                        scOn.add(pl.getUniqueId());
                        p.msg(pl, "<aqua>Staff-Chat an. Alle Nachrichten gehen nur ans Team.");
                    } else p.msg(pl, "<gray>Staff-Chat aus.");
                } else staffMsg(pl.getName(), String.join(" ", a));
            }
            case "clearchat" -> {
                for (Player o : Bukkit.getOnlinePlayers()) {
                    if (o.hasPermission("smp.staff")) continue;
                    for (int i = 0; i < 100; i++) o.sendMessage(Component.empty());
                }
                Bukkit.broadcast(SmpCore.c("<gray>Der Chat wurde von <white>" + s.getName() + "<gray> geleert."));
            }
            default -> {
            }
        }
        return true;
    }

    // ---------- Mute & Staff-Chat ----------
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent e) {
        Player pl = e.getPlayer();
        UUID u = pl.getUniqueId();
        Long until = mutes.get(u);
        long now = System.currentTimeMillis();
        if (until != null) {
            if (until > now) {
                e.setCancelled(true);
                p.msg(pl, "<red>Du bist gemutet." + (until == Long.MAX_VALUE ? "" : " Noch " + ((until - now) / 60000 + 1) + " Min."));
                return;
            }
            mutes.remove(u);
            saveMutes();
        }
        if (scOn.contains(u)) {
            e.setCancelled(true);
            staffMsg(pl.getName(), PlainTextComponentSerializer.plainText().serialize(e.message()));
        }
    }

    // ---------- Freeze ----------
    private boolean isFrozen(Player pl) {
        return frozen.contains(pl.getUniqueId());
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!isFrozen(e.getPlayer())) return;
        Location f = e.getFrom(), t = e.getTo();
        if (t != null && (f.getX() != t.getX() || f.getY() != t.getY() || f.getZ() != t.getZ())) {
            Location b = f.clone();
            b.setYaw(t.getYaw());
            b.setPitch(t.getPitch());
            e.setTo(b);
        }
    }

    @EventHandler
    public void onFrozenBreak(BlockBreakEvent e) {
        if (isFrozen(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onFrozenPlace(BlockPlaceEvent e) {
        if (isFrozen(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onFrozenInteract(PlayerInteractEvent e) {
        if (isFrozen(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onFrozenDrop(PlayerDropItemEvent e) {
        if (isFrozen(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onFrozenCmd(PlayerCommandPreprocessEvent e) {
        if (isFrozen(e.getPlayer())) {
            e.setCancelled(true);
            p.msg(e.getPlayer(), "<red>Du bist eingefroren.");
        }
    }

    @EventHandler
    public void onFrozenHit(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player d && isFrozen(d)) e.setCancelled(true);
    }

    @EventHandler
    public void onFrozenDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player v && isFrozen(v)) e.setCancelled(true);
    }

    // ---------- Vanish, Join/Quit ----------
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player j = e.getPlayer();
        if (j.hasPermission("smp.staff")) return;
        for (UUID u : vanished) {
            Player v = Bukkit.getPlayer(u);
            if (v != null) j.hidePlayer(p, v);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player pl = e.getPlayer();
        UUID u = pl.getUniqueId();
        scOn.remove(u);
        if (vanished.remove(u)) e.quitMessage(null);
        if (frozen.contains(u)) {
            for (Player o : Bukkit.getOnlinePlayers()) {
                if (o.hasPermission("smp.staff")) {
                    o.sendMessage(SmpCore.c("<red><bold>[AC]</bold> <yellow>" + pl.getName() + "<red> hat sich im Freeze ausgeloggt!"));
                }
            }
        }
    }

    // ---------- /invsee: nur ansehen, ausser smp.invsee.edit ----------
    @EventHandler
    public void onInvClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player w)) return;
        Inventory top = e.getView().getTopInventory();
        if (top.getType() == InventoryType.PLAYER && top.getHolder() != w && !w.hasPermission("smp.invsee.edit")) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onInvDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player w)) return;
        Inventory top = e.getView().getTopInventory();
        if (top.getType() == InventoryType.PLAYER && top.getHolder() != w && !w.hasPermission("smp.invsee.edit")) {
            e.setCancelled(true);
        }
    }
}
