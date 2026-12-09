package de.smp.core;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Shops implements Listener {
    public record Entry(Material mat, double buy) {}

    public record ShardItem(ItemStack item, long price) {}

    public record Category(String id, String name, Material icon, List<Entry> items) {}

    private static final Set<String> LOCKED = Set.of("shopmain", "shopcat", "shard", "crate");

    private final SmpCore p;
    private final Map<String, Category> cats = new LinkedHashMap<>();
    private final List<ShardItem> shard = new ArrayList<>();
    private final File shardFile;
    private final YamlConfiguration shardYml;

    public Shops(SmpCore p) {
        this.p = p;
        this.shardFile = new File(p.getDataFolder(), "shardshop.yml");
        this.shardYml = YamlConfiguration.loadConfiguration(shardFile);
        load();
    }

    public void load() {
        cats.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(p.getDataFolder(), "shop.yml"));
        ConfigurationSection cs = y.getConfigurationSection("categories");
        if (cs != null) {
            for (String id : cs.getKeys(false)) {
                ConfigurationSection c = cs.getConfigurationSection(id);
                if (c == null) continue;
                Material icon = Material.matchMaterial(c.getString("icon", "CHEST"));
                if (icon == null) icon = Material.CHEST;
                List<Entry> items = new ArrayList<>();
                ConfigurationSection is = c.getConfigurationSection("items");
                if (is != null) {
                    for (String k : is.getKeys(false)) {
                        Material m = Material.matchMaterial(k);
                        double price = is.getDouble(k, -1);
                        if (m != null && m.isItem() && price >= 0) items.add(new Entry(m, price));
                    }
                }
                cats.put(id, new Category(id, c.getString("name", id), icon, items));
            }
        }
        shard.clear();
        ConfigurationSection ss = shardYml.getConfigurationSection("items");
        if (ss != null) {
            for (String k : ss.getKeys(false)) {
                ItemStack it = ss.getItemStack(k + ".item");
                if (it != null) shard.add(new ShardItem(it, ss.getLong(k + ".price")));
            }
        }
    }

    public void addShard(ItemStack it, long price) {
        shard.add(new ShardItem(it.clone(), price));
        saveShard();
    }

    public void saveShard() {
        shardYml.set("items", null);
        int i = 0;
        for (ShardItem s : shard) {
            shardYml.set("items." + i + ".item", s.item());
            shardYml.set("items." + i + ".price", s.price());
            i++;
        }
        try {
            shardYml.save(shardFile);
        } catch (IOException e) {
            p.getLogger().warning("shardshop.yml: " + e.getMessage());
        }
    }

    private static ItemStack named(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(SmpCore.lore(name));
        if (lore.length > 0) {
            List<Component> l = new ArrayList<>();
            for (String s : lore) l.add(SmpCore.lore(s));
            meta.lore(l);
        }
        it.setItemMeta(meta);
        return it;
    }

    // ---------- Hauptmenue: Kategorien ----------
    public void openShop(Player pl) {
        Menu m = new Menu("shopmain");
        int size = cats.size() > 7 ? 36 : 27;
        Inventory inv = Bukkit.createInventory(m, size, SmpCore.c("<gold><bold>Shop"));
        m.inv = inv;
        int i = 0;
        for (Category c : cats.values()) {
            int slot = 10 + i + (i / 7) * 2;
            if (slot >= size) break;
            inv.setItem(slot, named(c.icon(), c.name(), "<gray>" + c.items().size() + " Items", "<yellow>Klicken zum Oeffnen"));
            m.slots.put(slot, c);
            i++;
        }
        pl.openInventory(inv);
    }

    // ---------- Kategorie-Seite ----------
    public void openCategory(Player pl, String id, int page) {
        Category c = cats.get(id);
        if (c == null) return;
        int per = 45;
        int pages = Math.max(1, (c.items().size() + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));
        Menu m = new Menu("shopcat");
        m.cat = id;
        m.page = page;
        Inventory inv = Bukkit.createInventory(m, 54, SmpCore.c(c.name() + " <dark_gray>(" + (page + 1) + "/" + pages + ")"));
        m.inv = inv;
        int start = page * per;
        for (int i = 0; i < per && start + i < c.items().size(); i++) {
            Entry e = c.items().get(start + i);
            inv.setItem(i, named(e.mat(), "<white>" + e.mat().name(),
                    "<green>Preis: $" + SmpCore.fmt(e.buy()),
                    "<gray>Linksklick: 1 Stueck",
                    "<gray>Shift + Linksklick: ein Stack"));
            m.slots.put(i, e);
        }
        ItemStack pane = named(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 45; i < 54; i++) inv.setItem(i, pane);
        inv.setItem(45, named(Material.BARRIER, "<red>Zurueck"));
        m.slots.put(45, "back");
        if (page > 0) {
            inv.setItem(47, named(Material.ARROW, "<yellow>Vorherige Seite"));
            m.slots.put(47, "prev");
        }
        if (page < pages - 1) {
            inv.setItem(51, named(Material.ARROW, "<yellow>Naechste Seite"));
            m.slots.put(51, "next");
        }
        pl.openInventory(inv);
    }

    // ---------- Shard-Shop ----------
    public void openShard(Player pl) {
        Menu m = new Menu("shard");
        Inventory inv = Bukkit.createInventory(m, 54, SmpCore.c("<aqua><bold>Shard-Shop"));
        m.inv = inv;
        int i = 0;
        for (ShardItem s : shard) {
            if (i >= 54) break;
            ItemStack it = s.item().clone();
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = meta.hasLore() && meta.lore() != null ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            lore.add(SmpCore.lore("<aqua>Preis: " + s.price() + " Shards <gray>(Klick zum Kaufen)"));
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
            m.slots.put(i, s);
            i++;
        }
        pl.openInventory(inv);
    }

    // ---------- Klicks ----------
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m) || !LOCKED.contains(m.type)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player pl)) return;
        Object ref = m.slots.get(e.getSlot());
        if (ref == null) return;
        switch (m.type) {
            case "shopmain" -> {
                if (ref instanceof Category c) openCategory(pl, c.id(), 0);
            }
            case "shopcat" -> {
                if (ref instanceof Entry en) buy(pl, en, e.getClick());
                else if ("back".equals(ref)) openShop(pl);
                else if ("prev".equals(ref)) openCategory(pl, m.cat, m.page - 1);
                else if ("next".equals(ref)) openCategory(pl, m.cat, m.page + 1);
            }
            case "shard" -> {
                if (ref instanceof ShardItem si) shardClick(pl, si);
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu m && LOCKED.contains(m.type)) e.setCancelled(true);
    }

    private void buy(Player pl, Entry en, ClickType click) {
        if (!click.isLeftClick()) {
            p.msg(pl, "<gray>Verkaufen geht mit <yellow>/sell<gray>.");
            return;
        }
        int amt = click.isShiftClick() ? en.mat().getMaxStackSize() : 1;
        double cost = en.buy() * amt;
        double have = p.data.get(pl.getUniqueId(), "money");
        if (have < cost) {
            p.msg(pl, "<red>Dir fehlen $" + SmpCore.fmt(cost - have));
            return;
        }
        p.data.add(pl.getUniqueId(), "money", -cost);
        SmpCore.give(pl, new ItemStack(en.mat(), amt));
        p.msg(pl, "<green>Gekauft: " + amt + "x " + en.mat().name() + " fuer $" + SmpCore.fmt(cost));
    }

    private void shardClick(Player pl, ShardItem si) {
        double have = p.data.get(pl.getUniqueId(), "shards");
        if (have < si.price()) {
            p.msg(pl, "<red>Dir fehlen " + (long) (si.price() - have) + " Shards.");
            return;
        }
        p.data.add(pl.getUniqueId(), "shards", -si.price());
        SmpCore.give(pl, si.item().clone());
        p.msg(pl, "<green>Gekauft fuer <aqua>" + si.price() + " Shards<green>.");
    }
}
