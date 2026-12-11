package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** /guide: Server-Anleitung als Menue, Rang-Uebersicht und LuckPerms-Einrichtung (Owner-Rang vergeben). */
public class Guide implements CommandExecutor, TabCompleter, Listener {
    private record Info(Material icon, String title, List<String> lines) {}

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_.]+");

    private final SmpCore p;

    public Guide(SmpCore p) {
        this.p = p;
    }

    // ---------- Befehl ----------
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length > 0) {
            switch (a[0].toLowerCase()) {
                case "ranks", "raenge" -> {
                    if (s instanceof Player pl) openRanks(pl);
                    return true;
                }
                case "setupranks" -> {
                    setup(s);
                    return true;
                }
                case "rank" -> {
                    giveRank(s, a);
                    return true;
                }
                default -> {
                }
            }
        }
        if (s instanceof Player pl) openMain(pl);
        else p.msg(s, "Befehle: /guide setupranks | /guide rank <Spieler> <Rang>");
        return true;
    }

    // ---------- Menues ----------
    private void put(Menu m, Inventory inv, int slot, Material icon, String title, String key, String... lore) {
        inv.setItem(slot, Shops.named(icon, title, lore));
        m.slots.put(slot, key);
    }

    private void openMain(Player pl) {
        Menu m = new Menu("guide");
        Inventory inv = Bukkit.createInventory(m, 27, SmpCore.c("<gold><bold>Server-Guide"));
        m.inv = inv;
        put(m, inv, 10, Material.BOOK, "<yellow>Befehle", "cmds", "<gray>Alle wichtigen Befehle");
        put(m, inv, 11, Material.NETHER_STAR, "<light_purple>Raenge", "ranks", "<gray>Alle Raenge und ihre Vorteile");
        put(m, inv, 12, Material.EMERALD, "<green>Geld, Shop & Verkaufen", "money", "<gray>Shop, /sell, Multi, Shards");
        put(m, inv, 13, Material.GOLD_INGOT, "<gold>Auktionshaus", "ah", "<gray>Handeln mit anderen Spielern");
        put(m, inv, 14, Material.SHIELD, "<aqua>Teams", "teams", "<gray>Team gruenden, Chat, Base");
        put(m, inv, 15, Material.DIAMOND_SWORD, "<red>PvP & Kampf", "pvp", "<gray>Combat-Tag, Killstreaks, Kopfgeld");
        put(m, inv, 16, Material.COMPASS, "<white>Tipps", "tips", "<gray>Damit startest du schnell");
        pl.openInventory(inv);
    }

    private List<Info> page(Player pl, String key) {
        double tax = p.getConfig().getDouble("ah.tax-percent", 5);
        List<Info> l = new ArrayList<>();
        switch (key) {
            case "cmds" -> {
                l.add(new Info(Material.COMPASS, "<yellow>Allgemein", List.of(
                        "<white>/spawn <gray>- zum Spawn", "<white>/rtp <gray>- Zufallsteleport",
                        "<white>/home /sethome /delhome <gray>- Homes", "<white>/afk <gray>- AFK-Welt (Shards)",
                        "<white>/stats [Spieler] <gray>- Statistiken", "<white>/baltop <gray>- Reichste Spieler")));
                l.add(new Info(Material.EMERALD, "<green>Geld & Handel", List.of(
                        "<white>/balance /pay <gray>- Geld", "<white>/shop <gray>- Shop (Kaufen)",
                        "<white>/sell [hand|all] <gray>- Verkaufen", "<white>/sellmulti <gray>- dein Verkaufs-Multi",
                        "<white>/shardshop /shards <gray>- Shards", "<white>/ah <gray>- Auktionshaus")));
                l.add(new Info(Material.ENDER_PEARL, "<aqua>Teleport", List.of(
                        "<white>/tpa <Spieler> <gray>- zu jemandem", "<white>/tpahere <Spieler> <gray>- jemanden holen",
                        "<white>/tpaccept /tpdeny <gray>- Anfragen", "<white>/tpaauto <gray>- automatisch annehmen")));
                l.add(new Info(Material.DIAMOND_SWORD, "<red>PvP", List.of(
                        "<white>/bounty <Spieler> <Betrag> <gray>- Kopfgeld", "<white>/bounties <gray>- Bounty-Board")));
                l.add(new Info(Material.SHIELD, "<aqua>Teams", List.of(
                        "<white>/team <gray>- Hilfe zu allen Team-Befehlen", "<white>/tc <Text> <gray>- Team-Chat")));
                if (pl.hasPermission("smp.staff")) {
                    l.add(new Info(Material.REDSTONE_TORCH, "<gold>Staff", List.of(
                            "<white>/sus /sustp <gray>- Anticheat", "<white>/freeze /mute /unmute", "<white>/vanish /invsee",
                            "<white>/staffchat (/sc) /clearchat (/cc)")));
                }
            }
            case "money" -> {
                l.add(new Info(Material.CHEST, "<gold>Shop", List.of(
                        "<gray>/shop zeigt Kategorien.", "<gray>Linksklick: 1 kaufen", "<gray>Shift + Linksklick: ein Stack")));
                l.add(new Info(Material.HOPPER, "<green>Verkaufen", List.of(
                        "<gray>/sell oeffnet ein Menue:", "<gray>Items hineinlegen, dann schliessen",
                        "<gray>oder auf den Smaragd klicken.", "<gray>/sell hand und /sell all gehen auch.")));
                l.add(new Info(Material.EXPERIENCE_BOTTLE, "<yellow>Sell-Multi", List.of(
                        "<gray>Jedes verkaufte Item erhoeht", "<gray>deinen Multiplikator.", "<white>/sellmulti <gray>zeigt ihn.")));
                l.add(new Info(Material.AMETHYST_SHARD, "<aqua>Shards", List.of(
                        "<gray>Shards bekommst du im AFK-Bereich", "<gray>(/afk) und durch Kills.",
                        "<gray>Im /shardshop gibt es", "<gray>taeglich wechselnde Angebote.")));
            }
            case "ah" -> {
                l.add(new Info(Material.NAME_TAG, "<gold>Verkaufen", List.of(
                        "<gray>Item in die Hand nehmen:", "<white>/ah sell <Preis>")));
                l.add(new Info(Material.COMPASS, "<yellow>Suchen", List.of(
                        "<white>/ah search <Begriff>", "<gray>Kategorien und Sortierung im Menue.")));
                l.add(new Info(Material.GOLD_NUGGET, "<green>Steuer", List.of(
                        "<gray>Beim Verkauf zahlst du " + tax + "% Steuer.",
                        "<gray>Angebote laufen nach " + p.getConfig().getInt("ah.duration-hours", 48) + " Stunden ab.")));
                l.add(new Info(Material.BARREL, "<aqua>Rueckgaben", List.of(
                        "<gray>Abgelaufene Items holst du mit", "<white>/ah returns <gray>ab.")));
            }
            case "teams" -> {
                l.add(new Info(Material.WHITE_BANNER, "<aqua>Gruenden", List.of(
                        "<white>/team create <Name>", "<gray>Kosten: $" + SmpCore.fmt(p.getConfig().getDouble("team.create-cost", 2500)))));
                l.add(new Info(Material.PLAYER_HEAD, "<yellow>Einladen", List.of(
                        "<white>/team invite <Spieler>", "<gray>Er nimmt mit einem Klick im Chat an.")));
                l.add(new Info(Material.PAPER, "<green>Team-Chat", List.of(
                        "<white>/tc <Text> <gray>- eine Nachricht", "<white>/team chat <gray>- Dauer-Modus")));
                l.add(new Info(Material.IRON_SWORD, "<red>Friendly Fire", List.of(
                        "<gray>Standard: aus.", "<white>/team ff <gray>schaltet um (Leader).")));
                l.add(new Info(Material.RED_BED, "<gold>Team-Base", List.of(
                        "<white>/team sethome <gray>(Leader)", "<white>/team home")));
                l.add(new Info(Material.GOLDEN_HELMET, "<light_purple>Rangliste", List.of("<white>/team top <gray>- Teams nach Kills")));
            }
            case "pvp" -> {
                l.add(new Info(Material.IRON_CHESTPLATE, "<red>Combat-Tag", List.of(
                        "<gray>Nach einem Treffer " + p.getConfig().getInt("combat-seconds", 15) + " Sekunden im Kampf.",
                        "<gray>Ausloggen = Tod, viele Befehle gesperrt.")));
                l.add(new Info(Material.ENDER_PEARL, "<aqua>Ender-Perlen", List.of(
                        "<gray>Im Kampf " + p.getConfig().getInt("pearl-cooldown-seconds", 3) + " Sekunden Cooldown.")));
                l.add(new Info(Material.BLAZE_POWDER, "<gold>Killstreaks", List.of(
                        "<gray>Bei 3, 5, 10, 15 und 25 Kills in Folge", "<gray>gibt es Bonus-Shards.")));
                l.add(new Info(Material.SKELETON_SKULL, "<dark_red>Kopfgeld", List.of(
                        "<white>/bounty <Spieler> <Betrag>", "<white>/bounties <gray>- das Board")));
                l.add(new Info(Material.BEACON, "<green>Spawn-Schutz", List.of(
                        "<gray>Am Spawn: kein PvP, kein Bauen,", "<gray>kein Hunger.")));
                l.add(new Info(Material.MACE, "<yellow>Balancing", List.of(
                        "<gray>Mace: Schadensgrenze und", "<gray>Cooldown nach Smash.", "<gray>Wind Charge: eigener Cooldown.")));
            }
            default -> {
                l.add(new Info(Material.AMETHYST_SHARD, "<aqua>AFK-Shards", List.of("<gray>Mit /afk Shards sammeln, auch wenn du weg bist.")));
                l.add(new Info(Material.ENDER_PEARL, "<light_purple>/tpaauto", List.of("<gray>Mit Freunden: Anfragen automatisch annehmen.")));
                l.add(new Info(Material.EXPERIENCE_BOTTLE, "<yellow>Mehr verdienen", List.of("<gray>Je mehr du verkaufst, desto hoeher dein Multi.")));
                l.add(new Info(Material.RED_BED, "<red>Homes", List.of("<gray>Mit /sethome setzt du Orte zum Zurueckkehren.")));
                l.add(new Info(Material.NETHER_STAR, "<gold>Raenge", List.of("<gray>Hoehere Raenge: mehr Homes, mehr Shards,", "<gray>besserer Verkaufs-Multi.")));
            }
        }
        return l;
    }

    private void openPage(Player pl, String key) {
        String title = switch (key) {
            case "cmds" -> "<yellow>Befehle";
            case "money" -> "<green>Geld, Shop & Verkaufen";
            case "ah" -> "<gold>Auktionshaus";
            case "teams" -> "<aqua>Teams";
            case "pvp" -> "<red>PvP & Kampf";
            default -> "<white>Tipps";
        };
        Menu m = new Menu("guidepage");
        Inventory inv = Bukkit.createInventory(m, 36, SmpCore.c("<gold>Guide <dark_gray>» " + title));
        m.inv = inv;
        int i = 0;
        for (Info info : page(pl, key)) {
            int slot = 10 + i + (i / 7) * 2;
            if (slot >= 27) break;
            inv.setItem(slot, Shops.named(info.icon(), info.title(), info.lines().toArray(new String[0])));
            i++;
        }
        put(m, inv, 31, Material.BARRIER, "<red>Zurueck", "back");
        pl.openInventory(inv);
    }

    private void openRanks(Player pl) {
        Menu m = new Menu("guideranks");
        Inventory inv = Bukkit.createInventory(m, 36, SmpCore.c("<gold>Guide <dark_gray>» <light_purple>Raenge"));
        m.inv = inv;
        Ranks.Rank cur = p.ranks.of(pl);
        int i = 0;
        for (Ranks.Rank r : p.ranks.all()) {
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Chat: " + r.prefix() + " " + r.color() + "Name<dark_gray> » <white>Hallo!");
            lore.add(" ");
            for (String perk : r.perks()) lore.add("<gray>- <white>" + perk);
            if (cur != null && cur.key().equals(r.key())) {
                lore.add(" ");
                lore.add("<green><bold>Dein Rang");
            }
            ItemStack it = Shops.named(r.icon(), r.prefix(), lore.toArray(new String[0]));
            if (cur != null && cur.key().equals(r.key())) {
                ItemMeta meta = it.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                it.setItemMeta(meta);
            }
            inv.setItem(10 + i + (i / 7) * 2, it);
            i++;
        }
        List<String> def = List.of("<gray>Chat: <gray>Name<dark_gray> » <white>Hallo!", " ", "<gray>- <white>Standard-Homes und Basisfunktionen",
                cur == null ? "<green><bold>Dein Rang" : " ");
        inv.setItem(10 + i + (i / 7) * 2, Shops.named(Material.GRAY_DYE, "<gray>Spieler", def.toArray(new String[0])));

        if (pl.hasPermission("smp.guide.rank")) {
            put(m, inv, 30, Material.WRITABLE_BOOK, "<gold><bold>Raenge einrichten / Owner vergeben", "setup",
                    "<gray>1) <white>/guide setupranks", "<gray>   legt alle Raenge in LuckPerms an",
                    "<gray>2) <white>/guide rank NAME owner", "<gray>   gibt jemandem den Owner-Rang",
                    "<yellow>Klicken fuer klickbare Befehle im Chat");
        } else {
            inv.setItem(30, Shops.named(Material.BARRIER, "<gray>Raenge vergeben", "<gray>Nur fuer Owner und Admins mit Rechten."));
        }
        put(m, inv, 31, Material.BARRIER, "<red>Zurueck", "back");
        pl.openInventory(inv);
    }

    private void sendSetupHelp(Player pl) {
        pl.sendMessage(SmpCore.c("<gold><bold>Raenge einrichten"));
        pl.sendMessage(SmpCore.c("<gray>1) Alle Raenge in LuckPerms anlegen: <click:suggest_command:'/guide setupranks'><green>[/guide setupranks]</green></click>"));
        pl.sendMessage(SmpCore.c("<gray>2) Owner-Rang vergeben: <click:suggest_command:'/guide rank DEINNAME owner'><green>[/guide rank NAME owner]</green></click>"));
        pl.sendMessage(SmpCore.c("<gray>3) Anderer Rang: <click:suggest_command:'/guide rank NAME vip'><green>[/guide rank NAME vip]</green></click>"));
        pl.sendMessage(SmpCore.c("<dark_gray>Raenge: owner, admin, mod, helper, media, vipplus, vip, default. Braucht LuckPerms."));
        pl.closeInventory();
    }

    // ---------- LuckPerms ----------
    private boolean luckPerms() {
        return Bukkit.getPluginManager().getPlugin("LuckPerms") != null;
    }

    private void runStaggered(List<String> cmds) {
        for (int i = 0; i < cmds.size(); i++) {
            String cmd = cmds.get(i);
            Bukkit.getScheduler().runTaskLater(p, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd), 5L * (i + 1));
        }
    }

    private void setup(CommandSender s) {
        if (!s.hasPermission("smp.guide.rank")) {
            p.msg(s, "<red>Dafuer hast du keine Rechte.");
            return;
        }
        if (!luckPerms()) {
            p.msg(s, "<red>LuckPerms ist nicht installiert.");
            return;
        }
        List<String> cmds = new ArrayList<>();
        for (Ranks.Rank r : p.ranks.all()) {
            if (!SAFE.matcher(r.key()).matches() || !SAFE.matcher(r.perm()).matches()) {
                p.msg(s, "<red>Ungueltiger Rang in der config.yml: " + r.key());
                return;
            }
        }
        for (Ranks.Rank r : p.ranks.all()) cmds.add("lp creategroup " + r.key());
        for (Ranks.Rank r : p.ranks.all()) cmds.add("lp group " + r.key() + " permission set " + r.perm() + " true");
        for (Ranks.Rank r : p.ranks.all()) {
            if (!r.parent().isBlank() && SAFE.matcher(r.parent()).matches()) cmds.add("lp group " + r.key() + " parent add " + r.parent());
        }
        runStaggered(cmds);
        p.msg(s, "<green>Raenge werden in LuckPerms angelegt (" + cmds.size() + " Befehle). Danach: <yellow>/guide rank NAME owner");
    }

    private void giveRank(CommandSender s, String[] a) {
        if (!s.hasPermission("smp.guide.rank")) {
            p.msg(s, "<red>Dafuer hast du keine Rechte.");
            return;
        }
        if (a.length < 3) {
            p.msg(s, "<red>/guide rank <Spieler> <Rang>");
            return;
        }
        String name = a[1];
        String rank = a[2].toLowerCase(Locale.ROOT);
        if (!NAME.matcher(name).matches()) {
            p.msg(s, "<red>Ungueltiger Spielername.");
            return;
        }
        boolean known = rank.equals("default") || p.ranks.all().stream().anyMatch(r -> r.key().equals(rank));
        if (!known) {
            p.msg(s, "<red>Unbekannter Rang. Moeglich: owner, admin, mod, helper, media, vipplus, vip, default");
            return;
        }
        if (!luckPerms()) {
            p.msg(s, "<red>LuckPerms ist nicht installiert.");
            return;
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "lp user " + name + " parent set " + rank);
        p.msg(s, "<green>Rang <yellow>" + rank + "<green> an <yellow>" + name + "<green> vergeben. <gray>(ersetzt seine bisherige Gruppe; vorher /guide setupranks ausfuehren)");
        Bukkit.getScheduler().runTaskLater(p, () -> {
            Player t = Bukkit.getPlayerExact(name);
            if (t != null) p.ranks.updateTab(t);
        }, 40L);
    }

    // ---------- Klicks ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m) || !m.type.startsWith("guide")) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player pl)) return;
        Object ref = m.slots.get(e.getSlot());
        if (!(ref instanceof String key)) return;
        if (m.type.equals("guide")) {
            if (key.equals("ranks")) openRanks(pl);
            else openPage(pl, key);
        } else if (key.equals("back")) {
            openMain(pl);
        } else if (key.equals("setup") && pl.hasPermission("smp.guide.rank")) {
            sendSetupHelp(pl);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu m && m.type.startsWith("guide")) e.setCancelled(true);
    }

    // ---------- Tab ----------
    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out = List.of("ranks", "setupranks", "rank");
        } else if (a.length == 2 && a[0].equalsIgnoreCase("rank")) {
            for (Player pl : Bukkit.getOnlinePlayers()) out.add(pl.getName());
        } else if (a.length == 3 && a[0].equalsIgnoreCase("rank")) {
            for (Ranks.Rank r : p.ranks.all()) out.add(r.key());
            out.add("default");
        }
        String last = a.length > 0 ? a[a.length - 1].toLowerCase() : "";
        return out.stream().filter(x -> x.toLowerCase().startsWith(last)).toList();
    }
}
