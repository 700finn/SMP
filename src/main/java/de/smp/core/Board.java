package de.smp.core;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class Board implements Listener {
    private static final String[] E = {"§0", "§1", "§2", "§3", "§4", "§5", "§6", "§7", "§8", "§9"};
    private final SmpCore p;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    public Board(SmpCore p) {
        this.p = p;
        Bukkit.getScheduler().runTaskTimer(p, this::tick, 20L, 20L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        create(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        boards.remove(e.getPlayer().getUniqueId());
    }

    @SuppressWarnings("deprecation")
    public void create(Player pl) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        String name = p.getConfig().getString("server-name", "SMP");
        Objective o = sb.registerNewObjective("smp", "dummy",
                SmpCore.c("<gradient:#ffb300:#ff5e00><bold>" + name + "</bold></gradient>"));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        o.numberFormat(NumberFormat.blank());
        for (int i = 0; i < E.length; i++) {
            Team t = sb.registerNewTeam("l" + i);
            t.addEntry(E[i]);
            o.getScore(E[i]).setScore(E.length - i);
        }
        boards.put(pl.getUniqueId(), sb);
        pl.setScoreboard(sb);
        update(pl, sb);
    }

    private void tick() {
        for (Player pl : Bukkit.getOnlinePlayers()) {
            UUID u = pl.getUniqueId();
            p.data.add(u, "playtime", 1);
            Scoreboard sb = boards.get(u);
            if (sb == null) {
                create(pl);
                continue;
            }
            update(pl, sb);
        }
    }

    private void update(Player pl, Scoreboard sb) {
        UUID u = pl.getUniqueId();
        long secs = (long) p.data.get(u, "playtime");
        String time = (secs / 3600) + "h " + ((secs % 3600) / 60) + "m";
        int ping = pl.getPing();
        String pc = ping < 80 ? "<green>" : ping < 160 ? "<yellow>" : "<red>";
        String multi = String.format(Locale.ROOT, "%.2f", p.sell.mult(pl));
        String[] lines = {
                "",
                "<gray>Geld: <green>$" + SmpCore.fmt(p.data.get(u, "money")),
                "<gray>Shards: <aqua>" + (long) p.data.get(u, "shards"),
                "<gray>Kills: <red>" + (int) p.data.get(u, "kills"),
                "<gray>Tode: <red>" + (int) p.data.get(u, "deaths"),
                "<gray>Spielzeit: <yellow>" + time,
                "<gray>Sell-Multi: <green>x" + multi,
                "<gray>Ping: " + pc + ping + "ms",
                "",
                "<yellow>" + p.getConfig().getString("server-ip", "")
        };
        for (int i = 0; i < lines.length; i++) {
            Team t = sb.getTeam("l" + i);
            if (t != null) t.prefix(SmpCore.c(lines[i]));
        }
    }
}
