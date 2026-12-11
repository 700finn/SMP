package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class Cmds implements CommandExecutor, TabCompleter {
    private static final Map<String, String> PERM = Map.of(
            "setspawn", "smp.setspawn", "crate", "smp.crate", "addtoshardshop", "smp.shardshop.add",
            "eco", "smp.eco", "smpcore", "smp.reload", "sus", "smp.sus", "sustp", "smp.sus");
    private final SmpCore p;
    private final Map<UUID, Long> rtpCd = new HashMap<>();

    public Cmds(SmpCore p) {
        this.p = p;
    }

    private Double num(String s) {
        try {
            double d = Double.parseDouble(s.replace(',', '.'));
            return Double.isFinite(d) && d >= 0 ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase();
        String need = PERM.get(n);
        if (need != null && !s.hasPermission(need)) {
            p.msg(s, "<red>Dafuer hast du keine Rechte.");
            return true;
        }
        if (n.equals("eco")) {
            eco(s, a);
            return true;
        }
        if (n.equals("smpcore")) {
            if (a.length > 0 && a[0].equalsIgnoreCase("dumpprices")) {
                int cnt = p.sell.dump();
                p.msg(s, "<green>sell.yml enthaelt jetzt die Preise aller " + cnt + " verkaufbaren Items.");
                return true;
            }
            p.reloadConfig();
            p.shops.load();
            p.sell.load();
            p.ranks.load();
            p.msg(s, "<green>Config, Shop und Verkaufspreise neu geladen.");
            return true;
        }
        if (!(s instanceof Player pl)) {
            p.msg(s, "Dieser Befehl geht nur im Spiel.");
            return true;
        }
        UUID u = pl.getUniqueId();

        switch (n) {
            case "spawn" -> {
                Location sp = p.data.spawn();
                if (sp == null) p.msg(pl, "<red>Kein Spawn gesetzt (/setspawn) oder die Welt ist nicht geladen (Multiverse).");
                else {
                    pl.teleport(sp);
                    p.msg(pl, "<green>Zum Spawn teleportiert.");
                }
            }
            case "setspawn" -> {
                p.data.setSpawn(pl.getLocation());
                pl.getWorld().setSpawnLocation(pl.getLocation());
                p.data.save();
                p.msg(pl, "<green>Spawn gesetzt (Welt: " + pl.getWorld().getName() + ").");
            }
            case "crate" -> p.crates.command(pl, a);
            case "sus" -> {
                if (a.length == 0) p.ac.list(pl);
                else if (a[0].equalsIgnoreCase("view") && a.length > 1) p.ac.view(pl, a[1]);
                else if (a[0].equalsIgnoreCase("clear") && a.length > 1) p.ac.clear(pl, a[1]);
                else p.msg(pl, "<red>/sus [view|clear] [Spieler]");
            }
            case "sustp" -> p.ac.tpLast(pl);
            case "afk" -> p.afk.toggle(pl);
            case "shop" -> p.shops.openShop(pl);
            case "shardshop" -> p.shops.openShard(pl);
            case "addtoshardshop" -> {
                Double price = a.length > 0 ? num(a[0]) : null;
                ItemStack h = pl.getInventory().getItemInMainHand();
                if (price == null || price <= 0) p.msg(pl, "<red>/addtoshardshop <Preis in Shards>");
                else if (h.getType().isAir()) p.msg(pl, "<red>Halte ein Item in der Hand.");
                else {
                    p.shops.addShard(h, price.longValue());
                    p.msg(pl, "<green>Zum Shard-Shop hinzugefuegt fuer <aqua>" + price.longValue() + " Shards<green>.");
                }
            }
            case "sell" -> {
                if (label.equalsIgnoreCase("sellall") || (a.length > 0 && a[0].equalsIgnoreCase("all"))) p.sell.sellAll(pl);
                else if (a.length > 0 && a[0].equalsIgnoreCase("hand")) p.sell.sellHand(pl);
                else p.sell.open(pl);
            }
            case "sellmulti" -> p.sell.showMulti(pl);
            case "balance" -> {
                OfflinePlayer t = a.length > 0 ? Bukkit.getOfflinePlayerIfCached(a[0]) : pl;
                if (t == null) p.msg(pl, "<red>Spieler unbekannt.");
                else p.msg(pl, "<yellow>" + t.getName() + "<gray>: <green>$" + SmpCore.fmt(p.data.get(t.getUniqueId(), "money")));
            }
            case "shards" -> p.msg(pl, "<gray>Du hast <aqua>" + (long) p.data.get(u, "shards") + " Shards<gray>.");
            case "stats" -> {
                OfflinePlayer t = a.length > 0 ? Bukkit.getOfflinePlayerIfCached(a[0]) : pl;
                if (t == null) {
                    p.msg(pl, "<red>Spieler unbekannt.");
                } else {
                    UUID tu = t.getUniqueId();
                    double k = p.data.get(tu, "kills"), d = p.data.get(tu, "deaths");
                    String kd = String.format(Locale.ROOT, "%.2f", d == 0 ? k : k / d);
                    long secs = (long) p.data.get(tu, "playtime");
                    pl.sendMessage(SmpCore.c("<gold><bold>Stats von " + t.getName()));
                    pl.sendMessage(SmpCore.c("<gray>Kills: <red>" + (int) k + " <gray>| Tode: <red>" + (int) d + " <gray>| K/D: <yellow>" + kd));
                    pl.sendMessage(SmpCore.c("<gray>Killstreak: <yellow>" + p.combat.streak(tu) + " <gray>| Beste: <yellow>" + (int) p.data.get(tu, "beststreak")));
                    pl.sendMessage(SmpCore.c("<gray>Spielzeit: <yellow>" + (secs / 3600) + "h " + ((secs % 3600) / 60) + "m"));
                    pl.sendMessage(SmpCore.c("<gray>Verkaufte Items: <yellow>" + (long) p.data.get(tu, "sold")));
                    pl.sendMessage(SmpCore.c("<gray>Geld: <green>$" + SmpCore.fmt(p.data.get(tu, "money"))
                            + " <gray>| Shards: <aqua>" + (long) p.data.get(tu, "shards")));
                }
            }
            case "bounties" -> p.shops.openBounties(pl);
            case "pay" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[0]) : null;
                Double amt = a.length > 1 ? num(a[1]) : null;
                if (t == null || amt == null || amt <= 0) p.msg(pl, "<red>/pay <Spieler> <Betrag>");
                else if (t == pl) p.msg(pl, "<red>Du kannst dir nicht selbst zahlen.");
                else if (p.data.get(u, "money") < amt) p.msg(pl, "<red>Nicht genug Geld.");
                else {
                    p.data.add(u, "money", -amt);
                    p.data.add(t.getUniqueId(), "money", amt);
                    p.msg(pl, "<green>$" + SmpCore.fmt(amt) + " an " + t.getName() + " gesendet.");
                    p.msg(t, "<green>Du hast $" + SmpCore.fmt(amt) + " von " + pl.getName() + " erhalten.");
                }
            }
            case "baltop" -> {
                List<Map.Entry<UUID, Double>> l = new ArrayList<>(p.data.all("money").entrySet());
                l.sort((x, y) -> Double.compare(y.getValue(), x.getValue()));
                pl.sendMessage(SmpCore.c("<gold><bold>Reichste Spieler"));
                for (int i = 0; i < Math.min(10, l.size()); i++) {
                    String nm = Optional.ofNullable(Bukkit.getOfflinePlayer(l.get(i).getKey()).getName()).orElse("?");
                    pl.sendMessage(SmpCore.c("<yellow>" + (i + 1) + ". <white>" + nm + " <gray>- <green>$" + SmpCore.fmt(l.get(i).getValue())));
                }
            }
            case "rtp" -> rtp(pl);
            case "sethome" -> {
                String name = a.length > 0 ? a[0] : "home";
                int lim = pl.hasPermission("smp.homes.unlimited") ? Integer.MAX_VALUE : Perks.homes(pl, p.getConfig().getInt("homes.limit", 3));
                if (!p.data.homes(u).contains(name.toLowerCase()) && p.data.homes(u).size() >= lim) {
                    p.msg(pl, "<red>Du hast das Limit von " + lim + " Homes erreicht.");
                } else {
                    p.data.setHome(u, name, pl.getLocation());
                    p.msg(pl, "<green>Home <yellow>" + name + "<green> gesetzt.");
                }
            }
            case "home" -> {
                String name = a.length > 0 ? a[0] : "home";
                Location h = p.data.home(u, name);
                if (h == null) p.msg(pl, "<red>Home nicht gefunden. Deine Homes: <white>" + String.join(", ", p.data.homes(u)));
                else {
                    pl.teleport(h);
                    p.msg(pl, "<green>Zu <yellow>" + name + "<green> teleportiert.");
                }
            }
            case "delhome" -> {
                if (a.length == 0 || !p.data.homes(u).contains(a[0].toLowerCase())) p.msg(pl, "<red>/delhome <Name>");
                else {
                    p.data.delHome(u, a[0]);
                    p.msg(pl, "<green>Home geloescht.");
                }
            }
            case "bounty" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[0]) : null;
                Double amt = a.length > 1 ? num(a[1]) : null;
                if (t == null || amt == null || amt < 100) p.msg(pl, "<red>/bounty <Spieler> <Betrag, min. 100>");
                else if (t == pl) p.msg(pl, "<red>Nicht auf dich selbst.");
                else if (p.data.get(u, "money") < amt) p.msg(pl, "<red>Nicht genug Geld.");
                else {
                    p.data.add(u, "money", -amt);
                    p.data.add(t.getUniqueId(), "bounty", amt);
                    Bukkit.broadcast(SmpCore.c("<gold>" + pl.getName() + " hat <green>$" + SmpCore.fmt(amt)
                            + "<gold> Kopfgeld auf " + t.getName() + " ausgesetzt! (Gesamt: $"
                            + SmpCore.fmt(p.data.get(t.getUniqueId(), "bounty")) + ")"));
                }
            }
            default -> {
            }
        }
        return true;
    }

    private void eco(CommandSender s, String[] a) {
        if (!s.hasPermission("smp.eco")) {
            p.msg(s, "<red>Dafuer hast du keine Rechte.");
            return;
        }
        if (a.length < 4) {
            p.msg(s, "<red>/eco <give|take|set> <money|shards> <Spieler> <Betrag>");
            return;
        }
        String key = a[1].equalsIgnoreCase("shards") ? "shards" : a[1].equalsIgnoreCase("money") ? "money" : null;
        OfflinePlayer t = Bukkit.getOfflinePlayerIfCached(a[2]);
        Double amt = num(a[3]);
        if (key == null || t == null || amt == null) {
            p.msg(s, "<red>Ungueltige Eingabe.");
            return;
        }
        switch (a[0].toLowerCase()) {
            case "give" -> p.data.add(t.getUniqueId(), key, amt);
            case "take" -> p.data.add(t.getUniqueId(), key, -amt);
            case "set" -> p.data.set(t.getUniqueId(), key, amt);
            default -> {
                p.msg(s, "<red>give, take oder set.");
                return;
            }
        }
        p.msg(s, "<green>Fertig. " + t.getName() + " hat jetzt " + SmpCore.fmt(p.data.get(t.getUniqueId(), key)) + " " + key + ".");
    }

    private void rtp(Player pl) {
        World w = pl.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) {
            p.msg(pl, "<red>/rtp geht nur in der Oberwelt.");
            return;
        }
        long cd = p.getConfig().getLong("rtp.cooldown", 30) * 1000;
        Long last = rtpCd.get(pl.getUniqueId());
        long now = System.currentTimeMillis();
        if (last != null && now - last < cd && !pl.hasPermission("smp.perk.rtp.nocooldown")) {
            p.msg(pl, "<red>Bitte warte noch " + ((cd - (now - last)) / 1000 + 1) + "s.");
            return;
        }
        rtpCd.put(pl.getUniqueId(), now);
        p.msg(pl, "<gray>Suche einen sicheren Ort...");
        tryRtp(pl, w, 0);
    }

    private void tryRtp(Player pl, World w, int attempt) {
        if (attempt > 12) {
            p.msg(pl, "<red>Kein sicherer Ort gefunden, versuch es nochmal.");
            rtpCd.remove(pl.getUniqueId());
            return;
        }
        int r = p.getConfig().getInt("rtp.radius", 5000);
        int x = ThreadLocalRandom.current().nextInt(-r, r + 1);
        int z = ThreadLocalRandom.current().nextInt(-r, r + 1);
        w.getChunkAtAsync(x >> 4, z >> 4).thenAccept(ch -> Bukkit.getScheduler().runTask(p, () -> {
            if (!pl.isOnline()) return;
            Block b = w.getHighestBlockAt(x, z);
            Material t = b.getType();
            boolean bad = b.isLiquid() || t == Material.MAGMA_BLOCK || t == Material.CACTUS || t == Material.FIRE
                    || t == Material.POWDER_SNOW || t == Material.SWEET_BERRY_BUSH;
            Location dest = b.getLocation().add(0.5, 1, 0.5);
            if (bad || !w.getWorldBorder().isInside(dest)) {
                tryRtp(pl, w, attempt + 1);
                return;
            }
            pl.teleport(dest);
            p.msg(pl, "<green>Teleportiert nach <yellow>" + x + ", " + dest.getBlockY() + ", " + z);
        }));
    }

    // ---------- Tab-Completion ----------
    private List<String> players() {
        List<String> l = new ArrayList<>();
        for (Player pl : Bukkit.getOnlinePlayers()) l.add(pl.getName());
        return l;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        String n = c.getName().toLowerCase();
        List<String> out = new ArrayList<>();
        switch (n) {
            case "crate" -> {
                if (a.length == 1) out = List.of("create", "additem", "place", "remove", "givekey", "list", "delete");
                else if (a.length == 2 && a[0].equalsIgnoreCase("givekey")) out = players();
                else if (a.length == 2 || (a.length == 3 && a[0].equalsIgnoreCase("givekey"))) out = p.crates.names();
            }
            case "sus" -> {
                if (a.length == 1) out = List.of("view", "clear");
                else if (a.length == 2) out = players();
            }
            case "pay", "bounty", "balance", "stats" -> {
                if (a.length == 1) out = players();
            }
            case "eco" -> {
                if (a.length == 1) out = List.of("give", "take", "set");
                else if (a.length == 2) out = List.of("money", "shards");
                else if (a.length == 3) out = players();
            }
            case "sell" -> {
                if (a.length == 1) out = List.of("hand", "all");
            }
            case "smpcore" -> {
                if (a.length == 1) out = List.of("dumpprices");
            }
            case "home", "delhome" -> {
                if (a.length == 1 && s instanceof Player pl) out = new ArrayList<>(p.data.homes(pl.getUniqueId()));
            }
            default -> {
            }
        }
        String last = a.length > 0 ? a[a.length - 1].toLowerCase() : "";
        return out.stream().filter(x -> x.toLowerCase().startsWith(last)).toList();
    }
}
