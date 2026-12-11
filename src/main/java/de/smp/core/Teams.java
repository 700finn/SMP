package de.smp.core;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Teams implements CommandExecutor, TabCompleter, Listener {
    public static final class Team {
        public String name;
        public UUID leader;
        public final Set<UUID> members = new LinkedHashSet<>();
        public boolean ff;
        public String home;
        public long created;

        public String key() {
            return name.toLowerCase(Locale.ROOT);
        }
    }

    private final SmpCore p;
    private final File file;
    private final Map<String, Team> teams = new LinkedHashMap<>();
    private final Map<UUID, Team> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Long>> invites = new HashMap<>();
    private final Set<UUID> chatOn = ConcurrentHashMap.newKeySet();

    public Teams(SmpCore p) {
        this.p = p;
        this.file = new File(p.getDataFolder(), "teams.yml");
        load();
    }

    // ---------- Speichern / Laden ----------
    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("teams");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            if (c == null) continue;
            try {
                Team t = new Team();
                t.name = c.getString("name", k);
                t.leader = UUID.fromString(c.getString("leader", ""));
                for (String m : c.getStringList("members")) t.members.add(UUID.fromString(m));
                t.members.add(t.leader);
                t.ff = c.getBoolean("ff", false);
                t.home = c.getString("home");
                t.created = c.getLong("created");
                teams.put(t.key(), t);
                for (UUID m : t.members) byPlayer.put(m, t);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Team t : teams.values()) {
            String b = "teams." + t.key();
            y.set(b + ".name", t.name);
            y.set(b + ".leader", t.leader.toString());
            y.set(b + ".members", t.members.stream().map(UUID::toString).toList());
            y.set(b + ".ff", t.ff);
            y.set(b + ".home", t.home);
            y.set(b + ".created", t.created);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            p.getLogger().warning("teams.yml: " + e.getMessage());
        }
    }

    public Team teamOf(UUID u) {
        return byPlayer.get(u);
    }

    // ---------- Hilfen ----------
    private String nameOf(UUID u) {
        return Optional.ofNullable(Bukkit.getOfflinePlayer(u).getName()).orElse("?");
    }

    private void broadcast(Team t, String msg) {
        for (UUID m : t.members) {
            Player pl = Bukkit.getPlayer(m);
            if (pl != null) p.msg(pl, msg);
        }
    }

    private double kills(Team t) {
        double k = 0;
        for (UUID m : t.members) k += p.data.get(m, "kills");
        return k;
    }

    private UUID memberByName(Team t, String name) {
        for (UUID m : t.members) if (nameOf(m).equalsIgnoreCase(name)) return m;
        return null;
    }

    private Team ownLeaderTeam(Player pl) {
        Team t = byPlayer.get(pl.getUniqueId());
        if (t == null) {
            p.msg(pl, "<red>Du bist in keinem Team.");
            return null;
        }
        if (!t.leader.equals(pl.getUniqueId())) {
            p.msg(pl, "<red>Das darf nur der Team-Leader.");
            return null;
        }
        return t;
    }

    private int maxMembers(Player leader) {
        int def = p.getConfig().getInt("team.max-members", 5);
        return leader == null ? def : Perks.max(leader, "smp.perk.team.", def);
    }

    // ---------- Befehle ----------
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player pl)) {
            p.msg(s, "Dieser Befehl geht nur im Spiel.");
            return true;
        }
        if (c.getName().equalsIgnoreCase("tc")) {
            teamChat(pl, a, 0);
            return true;
        }
        if (a.length == 0) {
            help(pl);
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "create" -> create(pl, a);
            case "invite" -> invite(pl, a);
            case "accept", "join" -> accept(pl, a);
            case "deny" -> deny(pl, a);
            case "leave" -> leave(pl);
            case "kick" -> kick(pl, a);
            case "disband" -> disband(pl);
            case "info" -> info(pl, a);
            case "top", "list" -> top(pl);
            case "chat" -> teamChat(pl, a, 1);
            case "ff" -> toggleFf(pl);
            case "sethome" -> setHome(pl);
            case "home" -> home(pl);
            case "transfer" -> transfer(pl, a);
            default -> help(pl);
        }
        return true;
    }

    private void help(Player pl) {
        pl.sendMessage(SmpCore.c("<aqua><bold>Team-Befehle"));
        String[] l = {
                "/team create <Name> <gray>- Team gruenden (Kosten: $" + SmpCore.fmt(p.getConfig().getDouble("team.create-cost", 2500)) + ")",
                "/team invite <Spieler> <gray>- einladen (nur Leader)",
                "/team accept [Team] | deny [Team] <gray>- Einladung annehmen/ablehnen",
                "/team leave <gray>- Team verlassen",
                "/team kick <Spieler> <gray>- Mitglied rauswerfen (Leader)",
                "/team disband <gray>- Team aufloesen (Leader)",
                "/team info [Team] | top <gray>- Infos und Rangliste",
                "/team chat oder /tc <Text> <gray>- Team-Chat",
                "/team ff <gray>- Friendly Fire an/aus (Leader)",
                "/team sethome | home <gray>- gemeinsame Basis",
                "/team transfer <Spieler> <gray>- Leitung abgeben"
        };
        for (String x : l) pl.sendMessage(SmpCore.c("<white>" + x));
    }

    private void create(Player pl, String[] a) {
        UUID u = pl.getUniqueId();
        if (byPlayer.containsKey(u)) {
            p.msg(pl, "<red>Du bist schon in einem Team.");
            return;
        }
        if (a.length < 2 || !a[1].matches("[A-Za-z0-9_]{3,12}")) {
            p.msg(pl, "<red>/team create <Name> <gray>(3-12 Zeichen: Buchstaben, Zahlen, _)");
            return;
        }
        String key = a[1].toLowerCase(Locale.ROOT);
        if (teams.containsKey(key)) {
            p.msg(pl, "<red>Den Namen gibt es schon.");
            return;
        }
        double cost = p.getConfig().getDouble("team.create-cost", 2500);
        if (p.data.get(u, "money") < cost) {
            p.msg(pl, "<red>Ein Team kostet $" + SmpCore.fmt(cost) + ".");
            return;
        }
        p.data.add(u, "money", -cost);
        Team t = new Team();
        t.name = a[1];
        t.leader = u;
        t.members.add(u);
        t.created = System.currentTimeMillis();
        teams.put(t.key(), t);
        byPlayer.put(u, t);
        save();
        p.msg(pl, "<green>Team <aqua>" + t.name + "<green> gegruendet! Lade Spieler mit <yellow>/team invite <Spieler><green> ein.");
    }

    private void invite(Player pl, String[] a) {
        Team t = ownLeaderTeam(pl);
        if (t == null) return;
        Player target = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
        if (target == null) {
            p.msg(pl, "<red>/team invite <Spieler> <gray>(muss online sein)");
            return;
        }
        if (byPlayer.containsKey(target.getUniqueId())) {
            p.msg(pl, "<red>" + target.getName() + " ist schon in einem Team.");
            return;
        }
        if (t.members.size() >= maxMembers(pl)) {
            p.msg(pl, "<red>Dein Team ist voll (" + maxMembers(pl) + " Mitglieder). Hoehere Raenge duerfen mehr.");
            return;
        }
        invites.computeIfAbsent(target.getUniqueId(), k -> new HashMap<>()).put(t.key(), System.currentTimeMillis() + 120000L);
        p.msg(pl, "<green>Einladung an <yellow>" + target.getName() + "<green> gesendet (2 Minuten).");
        p.msg(target, "<yellow>" + pl.getName() + " <gray>laedt dich in das Team <aqua>" + t.name + "<gray> ein. "
                + "<click:run_command:'/team accept " + t.name + "'><green><bold>[ANNEHMEN]</bold></green></click> "
                + "<click:run_command:'/team deny " + t.name + "'><red><bold>[ABLEHNEN]</bold></red></click>");
    }

    private String pickInvite(UUID u, String[] a) {
        Map<String, Long> m = invites.get(u);
        if (m == null) return null;
        long now = System.currentTimeMillis();
        m.values().removeIf(t -> t < now);
        if (a.length > 1) {
            String k = a[1].toLowerCase(Locale.ROOT);
            return m.containsKey(k) ? k : null;
        }
        String last = null;
        for (String k : m.keySet()) last = k;
        return last;
    }

    private void accept(Player pl, String[] a) {
        UUID u = pl.getUniqueId();
        if (byPlayer.containsKey(u)) {
            p.msg(pl, "<red>Du bist schon in einem Team.");
            return;
        }
        String key = pickInvite(u, a);
        Team t = key == null ? null : teams.get(key);
        if (t == null) {
            p.msg(pl, "<red>Keine offene Einladung.");
            return;
        }
        if (t.members.size() >= maxMembers(Bukkit.getPlayer(t.leader))) {
            p.msg(pl, "<red>Das Team ist voll.");
            return;
        }
        invites.remove(u);
        t.members.add(u);
        byPlayer.put(u, t);
        save();
        broadcast(t, "<green>" + pl.getName() + " ist dem Team beigetreten!");
    }

    private void deny(Player pl, String[] a) {
        String key = pickInvite(pl.getUniqueId(), a);
        if (key == null) {
            p.msg(pl, "<red>Keine offene Einladung.");
            return;
        }
        invites.get(pl.getUniqueId()).remove(key);
        p.msg(pl, "<gray>Einladung abgelehnt.");
    }

    private void leave(Player pl) {
        UUID u = pl.getUniqueId();
        Team t = byPlayer.get(u);
        if (t == null) {
            p.msg(pl, "<red>Du bist in keinem Team.");
            return;
        }
        if (t.leader.equals(u)) {
            if (t.members.size() > 1) {
                p.msg(pl, "<red>Du bist Leader. Gib die Leitung ab (/team transfer <Spieler>) oder loese das Team auf (/team disband).");
                return;
            }
            disband(pl);
            return;
        }
        t.members.remove(u);
        byPlayer.remove(u);
        chatOn.remove(u);
        save();
        p.msg(pl, "<gray>Du hast das Team verlassen.");
        broadcast(t, "<gray>" + pl.getName() + " hat das Team verlassen.");
    }

    private void kick(Player pl, String[] a) {
        Team t = ownLeaderTeam(pl);
        if (t == null) return;
        UUID target = a.length > 1 ? memberByName(t, a[1]) : null;
        if (target == null) {
            p.msg(pl, "<red>/team kick <Spieler> <gray>(muss in deinem Team sein)");
            return;
        }
        if (target.equals(pl.getUniqueId())) {
            p.msg(pl, "<red>Dich selbst kannst du nicht rauswerfen.");
            return;
        }
        t.members.remove(target);
        byPlayer.remove(target);
        chatOn.remove(target);
        save();
        broadcast(t, "<gray>" + nameOf(target) + " wurde aus dem Team geworfen.");
        Player kicked = Bukkit.getPlayer(target);
        if (kicked != null) p.msg(kicked, "<red>Du wurdest aus dem Team <aqua>" + t.name + "<red> geworfen.");
    }

    private void disband(Player pl) {
        Team t = ownLeaderTeam(pl);
        if (t == null) return;
        broadcast(t, "<red>Das Team <aqua>" + t.name + "<red> wurde aufgeloest.");
        for (UUID m : t.members) {
            byPlayer.remove(m);
            chatOn.remove(m);
        }
        teams.remove(t.key());
        save();
    }

    private void info(Player pl, String[] a) {
        Team t = a.length > 1 ? teams.get(a[1].toLowerCase(Locale.ROOT)) : byPlayer.get(pl.getUniqueId());
        if (t == null) {
            p.msg(pl, "<red>Team nicht gefunden.");
            return;
        }
        pl.sendMessage(SmpCore.c("<aqua><bold>Team " + t.name));
        pl.sendMessage(SmpCore.c("<gray>Leader: <yellow>" + nameOf(t.leader)));
        StringBuilder sb = new StringBuilder();
        for (UUID m : t.members) {
            boolean on = Bukkit.getPlayer(m) != null;
            sb.append(on ? "<green>" : "<gray>").append(nameOf(m)).append("<dark_gray>, ");
        }
        pl.sendMessage(SmpCore.c("<gray>Mitglieder (" + t.members.size() + "): " + sb));
        pl.sendMessage(SmpCore.c("<gray>Kills: <red>" + (int) kills(t) + " <gray>| Friendly Fire: "
                + (t.ff ? "<red>an" : "<green>aus") + " <gray>| Home: " + (t.home != null ? "<green>gesetzt" : "<gray>keins")));
    }

    private void top(Player pl) {
        List<Team> l = new ArrayList<>(teams.values());
        l.sort((x, y) -> Double.compare(kills(y), kills(x)));
        pl.sendMessage(SmpCore.c("<aqua><bold>Top-Teams (nach Kills)"));
        if (l.isEmpty()) pl.sendMessage(SmpCore.c("<gray>Noch keine Teams."));
        for (int i = 0; i < Math.min(10, l.size()); i++) {
            Team t = l.get(i);
            pl.sendMessage(SmpCore.c("<yellow>" + (i + 1) + ". <white>" + t.name + " <gray>- " + t.members.size()
                    + " Mitglieder, <red>" + (int) kills(t) + " Kills"));
        }
    }

    private void teamChat(Player pl, String[] a, int from) {
        UUID u = pl.getUniqueId();
        Team t = byPlayer.get(u);
        if (t == null) {
            p.msg(pl, "<red>Du bist in keinem Team.");
            return;
        }
        if (a.length > from) {
            sendTeamMsg(t, pl, String.join(" ", java.util.Arrays.copyOfRange(a, from, a.length)));
            return;
        }
        if (chatOn.remove(u)) {
            p.msg(pl, "<gray>Team-Chat aus. Du schreibst wieder oeffentlich.");
        } else {
            chatOn.add(u);
            p.msg(pl, "<aqua>Team-Chat an. Alle Nachrichten gehen nur an dein Team.");
        }
    }

    private void sendTeamMsg(Team t, Player from, String msg) {
        Component line = SmpCore.c("<dark_aqua><bold>[Team]</bold> <white>" + from.getName() + "<gray>: <white>").append(Component.text(msg));
        for (UUID m : t.members) {
            Player pl = Bukkit.getPlayer(m);
            if (pl != null) pl.sendMessage(line);
        }
        Bukkit.getConsoleSender().sendMessage(Component.text("[Team " + t.name + "] " + from.getName() + ": " + msg));
    }

    private void toggleFf(Player pl) {
        Team t = ownLeaderTeam(pl);
        if (t == null) return;
        t.ff = !t.ff;
        save();
        broadcast(t, t.ff ? "<red>Friendly Fire ist jetzt AN." : "<green>Friendly Fire ist jetzt AUS.");
    }

    private void setHome(Player pl) {
        Team t = ownLeaderTeam(pl);
        if (t == null) return;
        t.home = Data.enc(pl.getLocation());
        save();
        broadcast(t, "<green>Das Team-Home wurde gesetzt. Hin mit <yellow>/team home<green>.");
    }

    private void home(Player pl) {
        Team t = byPlayer.get(pl.getUniqueId());
        if (t == null) {
            p.msg(pl, "<red>Du bist in keinem Team.");
            return;
        }
        if (p.combat.tagged(pl)) {
            p.msg(pl, "<red>Im Kampf geht das nicht.");
            return;
        }
        Location l = t.home == null ? null : Data.dec(t.home);
        if (l == null) {
            p.msg(pl, "<red>Dein Team hat noch kein Home (oder die Welt ist nicht geladen).");
            return;
        }
        pl.teleport(l);
        p.msg(pl, "<green>Zum Team-Home teleportiert.");
    }

    private void transfer(Player pl, String[] a) {
        Team t = ownLeaderTeam(pl);
        if (t == null) return;
        UUID target = a.length > 1 ? memberByName(t, a[1]) : null;
        if (target == null || target.equals(pl.getUniqueId())) {
            p.msg(pl, "<red>/team transfer <Spieler> <gray>(anderes Mitglied deines Teams)");
            return;
        }
        t.leader = target;
        save();
        broadcast(t, "<yellow>" + nameOf(target) + "<green> ist jetzt Leader von <aqua>" + t.name + "<green>.");
    }

    // ---------- Events ----------
    /** Team-Chat-Modus: Nachrichten gehen nur ans Team. Gemutete Spieler (schon abgebrochen) werden uebersprungen. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player pl = e.getPlayer();
        if (!chatOn.contains(pl.getUniqueId())) return;
        Team t = byPlayer.get(pl.getUniqueId());
        if (t == null) {
            chatOn.remove(pl.getUniqueId());
            return;
        }
        e.setCancelled(true);
        sendTeamMsg(t, pl, PlainTextComponentSerializer.plainText().serialize(e.message()));
    }

    /** Friendly Fire: Teammitglieder koennen sich nicht verletzen, solange ff aus ist. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        Player a = null;
        if (e.getDamager() instanceof Player x) a = x;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player x) a = x;
        if (a == null || a == v) return;
        Team ta = byPlayer.get(a.getUniqueId());
        if (ta != null && ta == byPlayer.get(v.getUniqueId()) && !ta.ff) {
            e.setCancelled(true);
            a.sendActionBar(SmpCore.c("<red>Friendly Fire ist aus"));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        chatOn.remove(e.getPlayer().getUniqueId());
    }

    // ---------- Tab ----------
    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (c.getName().equalsIgnoreCase("tc")) return out;
        if (a.length == 1) {
            out = List.of("create", "invite", "accept", "deny", "leave", "kick", "disband", "info", "top", "chat",
                    "ff", "sethome", "home", "transfer");
        } else if (a.length == 2) {
            switch (a[0].toLowerCase()) {
                case "invite", "transfer", "kick" -> {
                    for (Player pl : Bukkit.getOnlinePlayers()) out.add(pl.getName());
                }
                case "accept", "deny", "info" -> {
                    for (Team t : teams.values()) out.add(t.name);
                }
                default -> {
                }
            }
        }
        String last = a.length > 0 ? a[a.length - 1].toLowerCase() : "";
        return out.stream().filter(x -> x.toLowerCase().startsWith(last)).toList();
    }
}
