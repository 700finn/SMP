package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class Tpa implements CommandExecutor, TabCompleter {
    private record Req(UUID from, boolean here, long expires) {}

    private final SmpCore p;
    /** Ziel -> (Absender -> Anfrage) */
    private final Map<UUID, Map<UUID, Req>> incoming = new HashMap<>();

    public Tpa(SmpCore p) {
        this.p = p;
    }

    private boolean auto(UUID u) {
        return p.data.get(u, "tpaauto") > 0;
    }

    private int timeout() {
        return p.getConfig().getInt("tpa.timeout", 60);
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player pl)) {
            p.msg(s, "Dieser Befehl geht nur im Spiel.");
            return true;
        }
        switch (c.getName().toLowerCase()) {
            case "tpa" -> request(pl, a, false);
            case "tpahere" -> request(pl, a, true);
            case "tpaccept" -> accept(pl, a);
            case "tpdeny" -> deny(pl, a);
            case "tpaauto" -> {
                boolean on = !auto(pl.getUniqueId());
                p.data.set(pl.getUniqueId(), "tpaauto", on ? 1 : 0);
                p.msg(pl, on ? "<green>Auto-Annehmen ist an: Anfragen werden sofort angenommen."
                        : "<gray>Auto-Annehmen ist aus.");
            }
            default -> {
            }
        }
        return true;
    }

    private void request(Player pl, String[] a, boolean here) {
        if (a.length == 0) {
            p.msg(pl, "<red>/" + (here ? "tpahere" : "tpa") + " <Spieler>");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null) {
            p.msg(pl, "<red>Spieler nicht online.");
            return;
        }
        if (t == pl) {
            p.msg(pl, "<red>Du kannst dich nicht zu dir selbst teleportieren.");
            return;
        }
        if (p.combat.tagged(pl)) {
            p.msg(pl, "<red>Im Kampf geht das nicht.");
            return;
        }
        Req r = new Req(pl.getUniqueId(), here, System.currentTimeMillis() + timeout() * 1000L);
        if (auto(t.getUniqueId())) {
            run(r, t);
            return;
        }
        incoming.computeIfAbsent(t.getUniqueId(), k -> new LinkedHashMap<>()).put(pl.getUniqueId(), r);
        p.msg(pl, "<green>Anfrage an <yellow>" + t.getName() + "<green> gesendet (" + timeout() + " Sekunden).");
        String what = here ? "moechte, dass du dich zu ihm/ihr teleportierst" : "moechte sich zu dir teleportieren";
        p.msg(t, "<yellow>" + pl.getName() + " <gray>" + what + ". "
                + "<click:run_command:'/tpaccept " + pl.getName() + "'><green><bold>[ANNEHMEN]</bold></green></click> "
                + "<click:run_command:'/tpdeny " + pl.getName() + "'><red><bold>[ABLEHNEN]</bold></red></click>");
    }

    private Map.Entry<UUID, Req> find(Player pl, String[] a) {
        Map<UUID, Req> m = incoming.get(pl.getUniqueId());
        if (m == null) return null;
        long now = System.currentTimeMillis();
        m.values().removeIf(r -> r.expires() < now);
        if (a.length > 0) {
            Player f = Bukkit.getPlayerExact(a[0]);
            if (f == null) return null;
            Req r = m.get(f.getUniqueId());
            return r == null ? null : Map.entry(f.getUniqueId(), r);
        }
        Map.Entry<UUID, Req> last = null;
        for (var e : m.entrySet()) last = e;
        return last;
    }

    private void accept(Player pl, String[] a) {
        var e = find(pl, a);
        if (e == null) {
            p.msg(pl, "<red>Keine offene Anfrage.");
            return;
        }
        incoming.get(pl.getUniqueId()).remove(e.getKey());
        run(e.getValue(), pl);
    }

    private void deny(Player pl, String[] a) {
        var e = find(pl, a);
        if (e == null) {
            p.msg(pl, "<red>Keine offene Anfrage.");
            return;
        }
        incoming.get(pl.getUniqueId()).remove(e.getKey());
        p.msg(pl, "<gray>Anfrage abgelehnt.");
        Player f = Bukkit.getPlayer(e.getKey());
        if (f != null) p.msg(f, "<red>" + pl.getName() + " hat deine Anfrage abgelehnt.");
    }

    /** Fuehrt die Teleportation aus. target ist der Spieler, der die Anfrage erhalten hat. */
    private void run(Req r, Player target) {
        Player from = Bukkit.getPlayer(r.from());
        if (from == null) {
            p.msg(target, "<red>Der Spieler ist nicht mehr online.");
            return;
        }
        Player mover = r.here() ? target : from;
        Player dest = r.here() ? from : target;
        if (p.combat.tagged(mover)) {
            p.msg(mover, "<red>Im Kampf kannst du dich nicht teleportieren.");
            p.msg(dest, "<red>" + mover.getName() + " ist im Kampf.");
            return;
        }
        mover.teleport(dest.getLocation());
        p.msg(mover, "<green>Zu <yellow>" + dest.getName() + "<green> teleportiert.");
        p.msg(dest, "<yellow>" + mover.getName() + "<green> wurde zu dir teleportiert.");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length != 1) return List.of();
        String last = a[0].toLowerCase();
        List<String> out = new ArrayList<>();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (pl.getName().toLowerCase().startsWith(last)) out.add(pl.getName());
        }
        return out;
    }
}
