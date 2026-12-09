package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Sell implements Listener {
    private static final int ITEM_SLOTS = 45; // Slots 0-44 sind zum Reinlegen
    private static final int BUTTON = 49;

    private final SmpCore p;
    private final Map<Material, Double> prices = new HashMap<>();

    public Sell(SmpCore p) {
        this.p = p;
        load();
    }

    public void load() {
        prices.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(p.getDataFolder(), "sell.yml"));
        ConfigurationSection s = y.getConfigurationSection("prices");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            Material m = Material.matchMaterial(k);
            double v = s.getDouble(k, 0);
            if (m != null && v > 0) prices.put(m, v);
        }
    }

    public double price(Material m) {
        return prices.getOrDefault(m, 0.0);
    }

    private boolean sellable(ItemStack it) {
        return it != null && !it.getType().isAir() && !it.hasItemMeta() && price(it.getType()) > 0;
    }

    private static String x(double mult) {
        return String.format(Locale.ROOT, "%.2f", mult);
    }

    // ---------- /sell Menue ----------
    public void open(Player pl) {
        Menu m = new Menu("sell");
        Inventory inv = Bukkit.createInventory(m, 54, SmpCore.c("<green><bold>Verkaufen"));
        m.inv = inv;
        ItemStack pane = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta pm = pane.getItemMeta();
        pm.displayName(SmpCore.c(" "));
        pane.setItemMeta(pm);
        for (int i = ITEM_SLOTS; i < 54; i++) inv.setItem(i, pane);
        updateButton(inv, pl);
        pl.openInventory(inv);
        p.msg(pl, "<gray>Lege Items hinein. Beim Schliessen oder Klick auf den Smaragd werden sie verkauft.");
    }

    private void updateButton(Inventory inv, Player pl) {
        double mult = Perks.sellMult(pl);
        double total = 0;
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack it = inv.getItem(i);
            if (sellable(it)) total += it.getAmount() * price(it.getType()) * mult;
        }
        ItemStack b = new ItemStack(Material.EMERALD);
        ItemMeta meta = b.getItemMeta();
        meta.displayName(SmpCore.lore("<green><bold>Verkaufen"));
        List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
        lore.add(SmpCore.lore("<gray>Wert: <green>$" + SmpCore.fmt(total)));
        lore.add(SmpCore.lore("<gray>Multiplikator: <green>x" + x(mult)));
        lore.add(SmpCore.lore("<yellow>Klicken zum Verkaufen"));
        meta.lore(lore);
        b.setItemMeta(meta);
        inv.setItem(BUTTON, b);
    }

    /** Verkauft alles Verkaufbare im Menue, gibt den Rest zurueck. */
    private void finish(Player pl, Inventory inv) {
        double mult = Perks.sellMult(pl);
        double total = 0;
        int count = 0;
        boolean returned = false;
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null) continue;
            inv.setItem(i, null);
            if (sellable(it)) {
                total += it.getAmount() * price(it.getType()) * mult;
                count += it.getAmount();
            } else {
                SmpCore.give(pl, it);
                returned = true;
            }
        }
        if (count > 0) {
            p.data.add(pl.getUniqueId(), "money", total);
            p.msg(pl, "<green>" + count + " Items verkauft fuer $" + SmpCore.fmt(total) + " <gray>(x" + x(mult) + ")");
        }
        if (returned) p.msg(pl, "<gray>Nicht verkaufbare Items hast du zurueckbekommen.");
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Menu m) || !m.type.equals("sell")) return;
        if (!(e.getWhoClicked() instanceof Player pl)) return;
        int raw = e.getRawSlot();
        if (raw >= ITEM_SLOTS && raw < 54) {
            e.setCancelled(true);
            if (raw == BUTTON) {
                finish(pl, top);
                Bukkit.getScheduler().runTask(p, () -> pl.closeInventory());
            }
            return;
        }
        Bukkit.getScheduler().runTask(p, () -> updateButton(top, pl));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Menu m) || !m.type.equals("sell")) return;
        if (!(e.getWhoClicked() instanceof Player pl)) return;
        for (int s : e.getRawSlots()) {
            if (s >= ITEM_SLOTS && s < 54) {
                e.setCancelled(true);
                return;
            }
        }
        Bukkit.getScheduler().runTask(p, () -> updateButton(top, pl));
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Inventory inv = e.getInventory();
        if (inv.getHolder() instanceof Menu m && m.type.equals("sell") && e.getPlayer() instanceof Player pl) {
            finish(pl, inv);
        }
    }

    // ---------- /sell hand, /sell all ----------
    public void sellHand(Player pl) {
        ItemStack h = pl.getInventory().getItemInMainHand();
        if (!sellable(h)) {
            p.msg(pl, "<red>Dieses Item kann nicht verkauft werden.");
            return;
        }
        double mult = Perks.sellMult(pl);
        int n = h.getAmount();
        double gain = n * price(h.getType()) * mult;
        pl.getInventory().setItemInMainHand(null);
        p.data.add(pl.getUniqueId(), "money", gain);
        p.msg(pl, "<green>" + n + "x " + h.getType().name() + " verkauft fuer $" + SmpCore.fmt(gain) + " <gray>(x" + x(mult) + ")");
    }

    public void sellAll(Player pl) {
        double mult = Perks.sellMult(pl);
        double total = 0;
        int count = 0;
        for (Material m : prices.keySet()) {
            int n = take(pl, m);
            if (n > 0) {
                total += n * price(m) * mult;
                count += n;
            }
        }
        if (count == 0) {
            p.msg(pl, "<red>Du hast nichts Verkaufbares.");
            return;
        }
        p.data.add(pl.getUniqueId(), "money", total);
        p.msg(pl, "<green>" + count + " Items verkauft fuer $" + SmpCore.fmt(total) + " <gray>(x" + x(mult) + ")");
    }

    private int take(Player pl, Material m) {
        int removed = 0;
        ItemStack[] c = pl.getInventory().getStorageContents();
        for (int i = 0; i < c.length; i++) {
            ItemStack it = c[i];
            if (it == null || it.getType() != m || it.hasItemMeta()) continue;
            removed += it.getAmount();
            c[i] = null;
        }
        pl.getInventory().setStorageContents(c);
        return removed;
    }

    // ---------- /sellmulti ----------
    public void showMulti(Player pl) {
        double m = Perks.sellMult(pl);
        p.msg(pl, "<gray>Dein Verkaufs-Multiplikator: <green>x" + x(m) + " <gray>(+" + Math.round((m - 1) * 100) + "%)");
        p.msg(pl, "<gray>Gilt fuer <yellow>/sell<gray>, <yellow>/sell hand<gray> und <yellow>/sell all<gray>. Hoehere Raenge verkaufen besser.");
    }
}
