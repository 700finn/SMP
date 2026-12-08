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
    public record Entry(Material mat, double buy, double sell) {}

    public record ShardItem(ItemStack item, long price) {}

    private final SmpCore p;
    private final Map<Material, Entry> normal = new LinkedHashMap<>();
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
        normal.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(p.getDataFolder(), "shop.yml"));
        ConfigurationSection s = y.getConfigurationSection("items");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                Material m = Material.matchMaterial(k);
                if (m == null || !m.isItem()) continue;
                normal.put(m, new Entry(m, s.getDouble(k + ".buy", -1), s.getDouble(k + ".sell", -1)));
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

    public double sellPrice(Material m) {
        Entry e = normal.get(m);
        return e == null || e.sell() < 0 ? 0 : e.sell();
    }

    // ---------- GUIs ----------
    public void openShop(Player pl) {
        Menu m = new Menu("shop");
        Inventory inv = Bukkit.createInventory(m, 54, SmpCore.c("<gold><bold>Shop"));
        m.inv = inv;
        int i = 0;
        for (Entry e : normal.values()) {
            if (i >= 54) break;
            ItemStack it = new ItemStack(e.mat());
            ItemMeta meta = it.getItemMeta();
            List<Component> lore = new ArrayList<>();
            if (e.buy() >= 0) lore.add(SmpCore.lore("<green>Kaufen: $" + SmpCore.fmt(e.buy()) + " <gray>(Linksklick, Shift = 64)"));
            if (e.sell() >= 0) lore.add(SmpCore.lore("<red>Verkaufen: $" + SmpCore.fmt(e.sell()) + " <gray>(Rechtsklick, Shift = 64)"));
            meta.lore(lore);
            it.setItemMeta(meta);
            inv.setItem(i, it);
            m.refs.add(e);
            i++;
        }
        pl.openInventory(inv);
    }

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
            m.refs.add(s);
            i++;
        }
        pl.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player pl)) return;
        int slot = e.getSlot();
        if (slot < 0 || slot >= m.refs.size()) return;
        switch (m.type) {
            case "shop" -> shopClick(pl, (Entry) m.refs.get(slot), e.getClick());
            case "shard" -> shardClick(pl, (ShardItem) m.refs.get(slot));
            default -> {
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }

    private void shopClick(Player pl, Entry en, ClickType click) {
        boolean shift = click.isShiftClick();
        if (click.isLeftClick()) {
            if (en.buy() < 0) {
                p.msg(pl, "<red>Das kann man nicht kaufen.");
                return;
            }
            int amt = shift ? en.mat().getMaxStackSize() : 1;
            double cost = en.buy() * amt;
            if (p.data.get(pl.getUniqueId(), "money") < cost) {
                p.msg(pl, "<red>Dir fehlen $" + SmpCore.fmt(cost - p.data.get(pl.getUniqueId(), "money")));
                return;
            }
            p.data.add(pl.getUniqueId(), "money", -cost);
            SmpCore.give(pl, new ItemStack(en.mat(), amt));
            p.msg(pl, "<green>Gekauft: " + amt + "x " + en.mat().name() + " fuer $" + SmpCore.fmt(cost));
        } else if (click.isRightClick()) {
            if (en.sell() < 0) {
                p.msg(pl, "<red>Das kann man nicht verkaufen.");
                return;
            }
            int sold = take(pl, en.mat(), shift ? 64 : 1);
            if (sold == 0) {
                p.msg(pl, "<red>Du hast nichts davon im Inventar.");
                return;
            }
            double gain = sold * en.sell();
            p.data.add(pl.getUniqueId(), "money", gain);
            p.msg(pl, "<green>Verkauft: " + sold + "x " + en.mat().name() + " fuer $" + SmpCore.fmt(gain));
        }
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

    /** Entfernt bis zu max Items (ohne Meta) aus dem Inventar und gibt die Anzahl zurueck. */
    private int take(Player pl, Material m, int max) {
        int removed = 0;
        ItemStack[] c = pl.getInventory().getStorageContents();
        for (int i = 0; i < c.length && removed < max; i++) {
            ItemStack it = c[i];
            if (it == null || it.getType() != m || it.hasItemMeta()) continue;
            int t = Math.min(it.getAmount(), max - removed);
            removed += t;
            if (t == it.getAmount()) c[i] = null;
            else it.setAmount(it.getAmount() - t);
        }
        pl.getInventory().setStorageContents(c);
        return removed;
    }

    // ---------- /sell ----------
    public void sellHand(Player pl) {
        ItemStack h = pl.getInventory().getItemInMainHand();
        double pr = sellPrice(h.getType());
        if (h.getType().isAir() || pr <= 0 || h.hasItemMeta()) {
            p.msg(pl, "<red>Dieses Item kann nicht verkauft werden.");
            return;
        }
        int n = h.getAmount();
        pl.getInventory().setItemInMainHand(null);
        p.data.add(pl.getUniqueId(), "money", n * pr);
        p.msg(pl, "<green>Verkauft: " + n + "x " + h.getType().name() + " fuer $" + SmpCore.fmt(n * pr));
    }

    public void sellAll(Player pl) {
        double total = 0;
        int count = 0;
        for (Material m : normal.keySet()) {
            double pr = sellPrice(m);
            if (pr <= 0) continue;
            int n = take(pl, m, Integer.MAX_VALUE);
            if (n > 0) {
                total += n * pr;
                count += n;
            }
        }
        if (count == 0) {
            p.msg(pl, "<red>Du hast nichts Verkaufbares.");
            return;
        }
        p.data.add(pl.getUniqueId(), "money", total);
        p.msg(pl, "<green>" + count + " Items verkauft fuer $" + SmpCore.fmt(total));
    }
}
