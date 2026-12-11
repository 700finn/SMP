package de.smp.core;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.ArrayList;
import java.util.List;

/** Zeigt Raenge im Chat und in der Tab-Liste an. Der Rang wird aus den Permissions erkannt (Reihenfolge aus config.yml). */
public class Ranks implements Listener {
    public record Rank(String key, String perm, String prefix, String color, Material icon, String parent, List<String> perks) {}

    private final SmpCore p;
    private final List<Rank> ranks = new ArrayList<>();

    public Ranks(SmpCore p) {
        this.p = p;
        load();
        Bukkit.getScheduler().runTaskTimer(p, () -> {
            if (p.getConfig().getBoolean("rank-display.tab", true)) {
                for (Player pl : Bukkit.getOnlinePlayers()) updateTab(pl);
            }
        }, 100L, 600L);
    }

    public void load() {
        ranks.clear();
        ConfigurationSection s = p.getConfig().getConfigurationSection("ranks");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            if (c == null) continue;
            Material icon = Material.matchMaterial(c.getString("icon", "PAPER"));
            ranks.add(new Rank(k.toLowerCase(), c.getString("permission", "smp.rank." + k),
                    c.getString("prefix", k), c.getString("color", "<white>"),
                    icon == null ? Material.PAPER : icon, c.getString("parent", ""), c.getStringList("perks")));
        }
    }

    public List<Rank> all() {
        return ranks;
    }

    /** Hoechster Rang des Spielers (die Liste ist von oben nach unten sortiert), sonst null. */
    public Rank of(Player pl) {
        for (Rank r : ranks) if (pl.hasPermission(r.perm())) return r;
        return null;
    }

    /** MiniMessage-Text: Prefix + farbiger Name. */
    public String styledName(Player pl) {
        Rank r = of(pl);
        String pre = r == null || r.prefix().isBlank() ? "" : r.prefix() + " ";
        String col = r == null ? "<gray>" : r.color();
        return pre + col + pl.getName();
    }

    public void updateTab(Player pl) {
        pl.playerListName(SmpCore.c(styledName(pl)));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (!p.getConfig().getBoolean("rank-display.tab", true)) return;
        Bukkit.getScheduler().runTaskLater(p, () -> updateTab(e.getPlayer()), 20L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (!p.getConfig().getBoolean("rank-display.chat", true)) return;
        e.renderer(ChatRenderer.viewerUnaware((source, name, message) -> {
            Teams.Team t = p.teams == null ? null : p.teams.teamOf(source.getUniqueId());
            String teamTag = t == null ? "" : "<dark_gray>[<aqua>" + t.name + "</aqua>]</dark_gray> ";
            return SmpCore.c(teamTag + styledName(source) + "<dark_gray> » <white>").append(message);
        }));
    }
}
