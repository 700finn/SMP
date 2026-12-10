package de.smp.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class Auction implements CommandExecutor, TabCompleter, Listener {
    private enum Cat {
        ALLE("<white>Alle", Material.CHEST),
        WAFFEN("<red>Waffen", Material.DIAMOND_SWORD),
        RUESTUNG("<aqua>Ruestung", Material.DIAMOND_CHESTPLATE),
        WERKZEUGE("<yellow>Werkzeuge", Material.DIAMOND_PICKAXE),
        BLOECKE("<gray>Bloecke", Material.STONE_BRICKS),
        ESSEN("<gold>Essen", Material.COOKED_BEEF),
        RESSOURCEN("<green>Ressourcen", Material.EMERALD),
        SONSTIGES("<light_purple>Sonstiges", Material.ENDER_CHEST);

        final String title;
        final Material icon;

        Cat(String title, Material icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private static final class Listing {
        long id;
        UUID seller;
        String sellerName;
        ItemStack item;
        double price;
        long expires;
    }

    private static final Set<String> RESOURCES = Set.of("DIAMOND", "EMERALD", "COAL", "REDSTONE", "LAPIS_LAZULI",
            "QUARTZ", "AMETHYST_SHARD", "GUNPOWDER", "BONE", "STRING", "LEATHER", "SLIME_BALL", "BLAZE_ROD",
            "ENDER_PEARL", "NETHER_STAR");

    private final SmpCore p;
    private final File file;
    private final Map<Long, Listing> listings = new LinkedHashMap<>();
    private final Map<UUID, List<ItemStack>> returns = new HashMap<>();
    private final Map<UUID, Double> earnings = new HashMap<>();
    private long nextId = 1;

    public Auction(SmpCore p) {
        this.p = p;
        this.file = new File(p.getDataFolder(), "auctions.yml");
        load();
        Bukkit.getScheduler().runTaskTimer(p, this::purge, 1200L, 1200L);
    }

    // ---------- Speichern / Laden ----------
    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        nextId = y.getLong("next-id", 1);
        ConfigurationSection ls = y.getConfigurationSection("listings");
        if (ls != null) {
            for (String k : ls.getKeys(false)) {
                ConfigurationSection c = ls.getConfigurationSection(k);
                if (c == null) continue;
                try {
                    Listing l = new Listing();
                    l.id = Long.parseLong(k);
                    l.seller = UUID.fromString(c.getString("seller", ""));
                    l.sellerName = c.getString("name", "?");
                    l.item = c.getItemStack("item");
                    l.price = c.getDouble("price");
                    l.expires = c.getLong("expires");
                    if (l.item != null) listings.put(l.id, l);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        ConfigurationSection rs = y.getConfigurationSection("returns");
        if (rs != null) {
            for (String k : rs.getKeys(false)) {
                List<ItemStack> l = new ArrayList<>();
                for (Object o : rs.getList(k, List.of())) if (o instanceof ItemStack it) l.add(it);
                try {
                    returns.put(UUID.fromString(k), l);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        ConfigurationSection es = y.getConfigurationSection("earnings");
        if (es != null) {
            for (String k : es.getKeys(false)) {
                try {
                    earnings.put(UUID.fromString(k), es.getDouble(k));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    public void save() {
        YamlConfiguration o = new YamlConfiguration();
        o.set("next-id", nextId);
        for (Listing l : listings.values()) {
            String b = "listings." + l.id;
            o.set(b + ".seller", l.seller.toString());
            o.set(b + ".name", l.sellerName);
            o.set(b + ".item", l.item);
            o.set(b + ".price", l.price);
            o.set(b + ".expires", l.expires);
        }
        for (var e : returns.entrySet()) if (!e.getValue().isEmpty()) o.set("returns." + e.getKey(), e.getValue());
        for (var e : earnings.entrySet()) o.set("earnings." + e.getKey(), e.getValue());
        try {
            o.save(file);
        } catch (IOException e) {
            p.getLogger().warning("auctions.yml: " + e.getMessage());
        }
    }

    /** Abgelaufene Angebote wandern in die Rueckgabe des Verkaeufers. */
    private void purge() {
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Iterator<Listing> it = listings.values().iterator(); it.hasNext(); ) {
            Listing l = it.next();
            if (l.expires >= now) continue;
            it.remove();
            returns.computeIfAbsent(l.seller, k -> new ArrayList<>()).add(l.item);
            changed = true;
            Player s = Bukkit.getPlayer(l.seller);
            if (s != null) p.msg(s, "<gray>Ein Angebot ist abgelaufen. Hole es mit <yellow>/ah returns<gray> ab.");
        }
        if (changed) save();
    }

    // ---------- Kategorien und Suche ----------
    private static Cat categoryOf(Material m) {
        String n = m.name();
        if (n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")
                || n.equals("ELYTRA")) return Cat.RUESTUNG;
        if (n.endsWith("_SWORD") || n.equals("BOW") || n.equals("CROSSBOW") || n.equals("TRIDENT") || n.equals("MACE")
                || n.equals("SHIELD") || n.contains("ARROW") || n.equals("WIND_CHARGE") || n.equals("END_CRYSTAL")
                || n.equals("TNT")) return Cat.WAFFEN;
        if (n.endsWith("_PICKAXE") || n.endsWith("_AXE") || n.endsWith("_SHOVEL") || n.endsWith("_HOE")
                || n.equals("FISHING_ROD") || n.equals("SHEARS") || n.equals("FLINT_AND_STEEL")) return Cat.WERKZEUGE;
        if (m.isEdible()) return Cat.ESSEN;
        if (n.endsWith("_INGOT") || n.endsWith("_NUGGET") || n.startsWith("RAW_") || n.endsWith("_SCRAP")
                || RESOURCES.contains(n)) return Cat.RESSOURCEN;
        if (m.isBlock()) return Cat.BLOECKE;
        return Cat.SONSTIGES;
    }

    private boolean matchCat(Listing l, String cat) {
        return cat.equals("ALLE") || categoryOf(l.item.getType()).name().equals(cat);
    }

    private boolean matches(Listing l, String query) {
        String q = query.toLowerCase(Locale.ROOT);
        if (l.item.getType().name().toLowerCase(Locale.ROOT).contains(q.replace(' ', '_'))) return true;
        ItemMeta m = l.item.getItemMeta();
        if (m != null && m.hasDisplayName() && m.displayName() != null) {
            String dn = PlainTextComponentSerializer.plainText().serialize(m.displayName()).toLowerCase(Locale.ROOT);
            return dn.contains(q);
        }
        return false;
    }

    private static String left(long ms) {
        long m = Math.max(0, ms / 60000);
        return (m / 60) + "h " + (m % 60) + "m";
    }

    // ---------- Befehle ----------
    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (!(s instanceof Player pl)) {
            p.msg(s, "Dieser Befehl geht nur im Spiel.");
            return true;
        }
        if (a.length == 0) {
            openMain(pl);
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "sell" -> sell(pl, a);
            case "search" -> {
                if (a.length < 2) p.msg(pl, "<red>/ah search <Begriff>");
                else openList(pl, "ALLE", String.join(" ", Arrays.copyOfRange(a, 1, a.length)), 0, 0);
            }
            case "mine" -> openList(pl, "MINE", null, 0, 0);
            case "returns" -> collect(pl);
            default -> p.msg(pl, "<red>/ah [sell <Preis> | search <Begriff> | mine | returns]");
        }
        return true;
    }

    private void sell(Player pl, String[] a) {
        double price;
        try {
            price = a.length > 1 ? Double.parseDouble(a[1].replace(',', '.')) : -1;
        } catch (NumberFormatException e) {
            price = -1;
        }
        double min = p.getConfig().getDouble("ah.min-price", 1);
        if (!Double.isFinite(price) || price < min) {
            p.msg(pl, "<red>/ah sell <Preis> (mindestens $" + SmpCore.fmt(min) + ")");
            return;
        }
        ItemStack h = pl.getInventory().getItemInMainHand();
        if (h.getType().isAir()) {
            p.msg(pl, "<red>Halte das Item in der Hand, das du verkaufen willst.");
            return;
        }
        int max = Perks.max(pl, "smp.perk.ah.", p.getConfig().getInt("ah.max-listings", 5));
        long mine = listings.values().stream().filter(l -> l.seller.equals(pl.getUniqueId())).count();
        if (mine >= max) {
            p.msg(pl, "<red>Du hast schon " + max + " Angebote. Hoehere Raenge duerfen mehr.");
            return;
        }
        Listing l = new Listing();
        l.id = nextId++;
        l.seller = pl.getUniqueId();
        l.sellerName = pl.getName();
        l.item = h.clone();
        l.price = price;
        l.expires = System.currentTimeMillis() + p.getConfig().getInt("ah.duration-hours", 48) * 3600000L;
        pl.getInventory().setItemInMainHand(null);
        listings.put(l.id, l);
        save();
        double tax = p.getConfig().getDouble("ah.tax-percent", 5);
        p.msg(pl, "<green>Angebot erstellt: " + l.item.getAmount() + "x " + l.item.getType().name() + " fuer $"
                + SmpCore.fmt(price) + ". <gray>Steuer beim Verkauf: " + tax + "%.");
    }

    private void collect(Player pl) {
        List<ItemStack> l = returns.get(pl.getUniqueId());
        if (l == null || l.isEmpty()) {
            p.msg(pl, "<gray>Du hast nichts abzuholen.");
            return;
        }
        List<ItemStack> rest = new ArrayList<>();
        int got = 0;
        for (ItemStack it : l) {
            Map<Integer, ItemStack> left = pl.getInventory().addItem(it);
            if (left.isEmpty()) got++;
            else rest.addAll(left.values());
        }
        returns.put(pl.getUniqueId(), rest);
        save();
        p.msg(pl, "<green>" + got + " Stapel abgeholt." + (rest.isEmpty() ? "" : " <red>" + rest.size() + " passen noch nicht ins Inventar."));
    }

    // ---------- Menues ----------
    private void openMain(Player pl) {
        purge();
        Menu m = new Menu("ahmain");
        Inventory inv = Bukkit.createInventory(m, 36, SmpCore.c("<gold><bold>Auktionshaus"));
        m.inv = inv;
        int i = 0;
        for (Cat c : Cat.values()) {
            int slot = 10 + i + (i / 7) * 2;
            long n = listings.values().stream().filter(l -> matchCat(l, c.name())).count();
            inv.setItem(slot, Shops.named(c.icon, c.title, "<gray>" + n + " Angebote", "<yellow>Klicken zum Oeffnen"));
            m.slots.put(slot, c);
            i++;
        }
        long mine = listings.values().stream().filter(l -> l.seller.equals(pl.getUniqueId())).count();
        inv.setItem(29, Shops.named(Material.NAME_TAG, "<aqua>Meine Angebote", "<gray>" + mine + " aktiv"));
        m.slots.put(29, "mine");
        inv.setItem(31, Shops.named(Material.COMPASS, "<yellow>Suche", "<gray>/ah search <Begriff>", "<gray>Verkaufen: /ah sell <Preis>"));
        int ret = returns.getOrDefault(pl.getUniqueId(), List.of()).size();
        inv.setItem(33, Shops.named(Material.BARREL, "<green>Rueckgaben", "<gray>" + ret + " abgelaufene Items", "<yellow>Klicken zum Abholen"));
        m.slots.put(33, "returns");
        pl.openInventory(inv);
    }

    private void openList(Player pl, String cat, String query, int sort, int page) {
        purge();
        boolean mine = cat.equals("MINE");
        List<Listing> list = new ArrayList<>();
        for (Listing l : listings.values()) {
            if (mine ? !l.seller.equals(pl.getUniqueId()) : !matchCat(l, cat)) continue;
            if (query != null && !matches(l, query)) continue;
            list.add(l);
        }
        switch (sort) {
            case 1 -> list.sort(Comparator.comparingDouble((Listing l) -> l.price));
            case 2 -> list.sort(Comparator.comparingDouble((Listing l) -> l.price).reversed());
            default -> list.sort(Comparator.comparingLong((Listing l) -> l.id).reversed());
        }
        int per = 45;
        int pages = Math.max(1, (list.size() + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));

        String name = mine ? "Meine Angebote" : query != null ? "Suche: " + query : Cat.valueOf(cat).title;
        Menu m = new Menu("ahlist");
        m.cat = cat;
        m.query = query;
        m.sort = sort;
        m.page = page;
        Inventory inv = Bukkit.createInventory(m, 54, SmpCore.c("<gold>" + name + " <dark_gray>(" + (page + 1) + "/" + pages + ")"));
        m.inv = inv;

        long now = System.currentTimeMillis();
        int start = page * per;
        for (int i = 0; i < per && start + i < list.size(); i++) {
            Listing l = list.get(start + i);
            ItemStack it = l.item.clone();
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            lore.add(SmpCore.lore(" "));
            lore.add(SmpCore.lore("<green>Preis: $" + SmpCore.fmt(l.price)));
            lore.add(SmpCore.lore("<gray>Verkaeufer: <white>" + l.sellerName));
            lore.add(SmpCore.lore("<gray>Laeuft ab in: <white>" + left(l.expires - now)));
            lore.add(SmpCore.lore(l.seller.equals(pl.getUniqueId()) ? "<red>Klick: Angebot abbrechen" : "<yellow>Klick: kaufen"));
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
            m.slots.put(i, l.id);
        }
        ItemStack pane = Shops.named(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) inv.setItem(i, pane);
        inv.setItem(45, Shops.named(Material.BARRIER, "<red>Zurueck"));
        m.slots.put(45, "back");
        if (page > 0) {
            inv.setItem(47, Shops.named(Material.ARROW, "<yellow>Vorherige Seite"));
            m.slots.put(47, "prev");
        }
        String[] sortNames = {"Neueste zuerst", "Guenstigste zuerst", "Teuerste zuerst"};
        inv.setItem(49, Shops.named(Material.HOPPER, "<aqua>Sortierung", "<gray>" + sortNames[sort], "<yellow>Klicken zum Wechseln"));
        m.slots.put(49, "sort");
        if (page < pages - 1) {
            inv.setItem(51, Shops.named(Material.ARROW, "<yellow>Naechste Seite"));
            m.slots.put(51, "next");
        }
        pl.openInventory(inv);
    }

    // ---------- Klicks ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m) || !m.type.startsWith("ah")) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player pl)) return;
        Object ref = m.slots.get(e.getSlot());
        if (ref == null) return;
        if (m.type.equals("ahmain")) {
            if (ref instanceof Cat c) openList(pl, c.name(), null, 0, 0);
            else if ("mine".equals(ref)) openList(pl, "MINE", null, 0, 0);
            else if ("returns".equals(ref)) collect(pl);
            return;
        }
        if (ref instanceof Long id) clickListing(pl, id, m);
        else if ("back".equals(ref)) openMain(pl);
        else if ("prev".equals(ref)) openList(pl, m.cat, m.query, m.sort, m.page - 1);
        else if ("next".equals(ref)) openList(pl, m.cat, m.query, m.sort, m.page + 1);
        else if ("sort".equals(ref)) openList(pl, m.cat, m.query, (m.sort + 1) % 3, 0);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu m && m.type.startsWith("ah")) e.setCancelled(true);
    }

    private void clickListing(Player pl, long id, Menu m) {
        Listing l = listings.get(id);
        if (l == null) {
            p.msg(pl, "<red>Dieses Angebot gibt es nicht mehr.");
            openList(pl, m.cat, m.query, m.sort, m.page);
            return;
        }
        UUID u = pl.getUniqueId();
        if (l.seller.equals(u)) {
            listings.remove(id);
            SmpCore.give(pl, l.item);
            save();
            p.msg(pl, "<gray>Angebot abgebrochen, das Item ist zurueck bei dir.");
            openList(pl, m.cat, m.query, m.sort, m.page);
            return;
        }
        double have = p.data.get(u, "money");
        if (have < l.price) {
            p.msg(pl, "<red>Dir fehlen $" + SmpCore.fmt(l.price - have));
            return;
        }
        double tax = p.getConfig().getDouble("ah.tax-percent", 5);
        double net = l.price * (1 - tax / 100.0);
        p.data.add(u, "money", -l.price);
        p.data.add(l.seller, "money", net);
        SmpCore.give(pl, l.item);
        listings.remove(id);
        p.msg(pl, "<green>Gekauft: " + l.item.getAmount() + "x " + l.item.getType().name() + " fuer $" + SmpCore.fmt(l.price));
        Player s = Bukkit.getPlayer(l.seller);
        if (s != null) {
            p.msg(s, "<green>Dein Angebot wurde verkauft: <yellow>+$" + SmpCore.fmt(net) + " <gray>(Steuer " + tax + "%)");
        } else {
            earnings.merge(l.seller, net, Double::sum);
        }
        save();
        openList(pl, m.cat, m.query, m.sort, m.page);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player pl = e.getPlayer();
        UUID u = pl.getUniqueId();
        Double earned = earnings.remove(u);
        if (earned != null) {
            p.msg(pl, "<green>Waehrend du weg warst, hast du <yellow>$" + SmpCore.fmt(earned) + "<green> im Auktionshaus verdient.");
            save();
        }
        List<ItemStack> r = returns.get(u);
        if (r != null && !r.isEmpty()) p.msg(pl, "<gray>Du hast " + r.size() + " Items zum Abholen: <yellow>/ah returns");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        if (a.length != 1) return List.of();
        String last = a[0].toLowerCase();
        List<String> out = new ArrayList<>();
        for (String x : List.of("sell", "search", "mine", "returns")) if (x.startsWith(last)) out.add(x);
        return out;
    }
}
