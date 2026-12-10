package de.smp.core;

import net.kyori.adventure.text.Component;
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
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class Sell implements Listener {
    private static final int ITEM_SLOTS = 45; // Slots 0-44 sind zum Reinlegen
    private static final int BUTTON = 49;

    private final SmpCore p;
    private final Map<Material, Double> prices = new EnumMap<>(Material.class);

    public Sell(SmpCore p) {
        this.p = p;
        load();
    }

    /** Laedt Preise: sell.yml ueberschreibt die automatische Preisberechnung (alle Items). */
    public void load() {
        prices.clear();
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new File(p.getDataFolder(), "sell.yml"));
        boolean auto = y.getBoolean("auto-pricing", true);
        Set<String> blocked = new HashSet<>(y.getStringList("blocked"));
        ConfigurationSection s = y.getConfigurationSection("prices");
        for (Material m : Material.values()) {
            if (m.isLegacy() || !m.isItem() || m.isAir()) continue;
            if (Prices.blocked(m) || blocked.contains(m.name())) continue;
            double v = -1;
            if (s != null && s.contains(m.name())) v = s.getDouble(m.name(), 0);
            else if (auto) v = Prices.auto(m);
            if (v > 0) prices.put(m, v);
        }
        p.getLogger().info("Verkaufspreise geladen: " + prices.size() + " Items.");
    }

    /** Schreibt ALLE Items mit Preis in sell.yml, damit du sie einzeln aendern kannst. */
    public int dump() {
        File f = new File(p.getDataFolder(), "sell.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
        y.set("prices", null);
        List<Material> l = new ArrayList<>(prices.keySet());
        l.sort(Comparator.comparing(Material::name));
        for (Material m : l) y.set("prices." + m.name(), Math.round(prices.get(m) * 100.0) / 100.0);
        try {
            y.save(f);
        } catch (IOException e) {
            p.getLogger().warning("sell.yml: " + e.getMessage());
        }
        return l.size();
    }

    public double price(Material m) {
        return prices.getOrDefault(m, 0.0);
    }

    private boolean sellable(ItemStack it) {
        return it != null && !it.getType().isAir() && !it.hasItemMeta() && price(it.getType()) > 0;
    }

    private static String x(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ---------- Multiplikator: waechst mit jedem verkauften Item ----------
    public double progress(Player pl) {
        double sold = p.data.get(pl.getUniqueId(), "sold");
        double per = p.getConfig().getDouble("sellmulti.per-item", 0.00002);
        double max = p.getConfig().getDouble("sellmulti.max", 5.0);
        return Math.min(max, 1.0 + sold * per);
    }

    /** Gesamt-Multi = Verkaufs-Fortschritt mal Rang-Bonus. */
    public double mult(Player pl) {
        return progress(pl) * Perks.sellMult(pl);
    }

    private void pay(Player pl, int count, double total, double before) {
        p.data.add(pl.getUniqueId(), "money", total);
        p.data.add(pl.getUniqueId(), "sold", count);
        p.msg(pl, "<green>" + count + " Items verkauft fuer $" + SmpCore.fmt(total)
                + " <gray>(Multi x" + x(before) + " -> x" + x(mult(pl)) + ")");
    }

    public void showMulti(Player pl) {
        double sold = p.data.get(pl.getUniqueId(), "sold");
        double prog = progress(pl);
        double rank = Perks.sellMult(pl);
        double per = p.getConfig().getDouble("sellmulti.per-item", 0.00002);
        double max = p.getConfig().getDouble("sellmulti.max", 5.0);
        p.msg(pl, "<gray>Dein Verkaufs-Multi: <green><bold>x" + x(prog * rank));
        p.msg(pl, "<gray>Durch Verkaufen: <green>x" + x(prog) + " <gray>(" + (long) sold + " Items verkauft"
                + (prog >= max ? ", Maximum erreicht" : "") + ")");
        p.msg(pl, "<gray>Durch Rang: <green>x" + x(rank));
        p.msg(pl, "<gray>Jedes verkaufte Item erhoeht deinen Multi um <yellow>+"
                + String.format(Locale.ROOT, "%.3f", per * 100) + "%<gray> (Maximum x" + x(max) + ").");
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
        double mult = mult(pl);
        double total = 0;
        int count = 0;
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack it = inv.getItem(i);
            if (sellable(it)) {
                total += it.getAmount() * price(it.getType()) * mult;
                count += it.getAmount();
            }
        }
        ItemStack b = new ItemStack(Material.EMERALD);
        ItemMeta meta = b.getItemMeta();
        meta.displayName(SmpCore.lore("<green><bold>Verkaufen"));
        List<Component> lore = new ArrayList<>();
        lore.add(SmpCore.lore("<gray>Items: <white>" + count));
        lore.add(SmpCore.lore("<gray>Wert: <green>$" + SmpCore.fmt(total)));
        lore.add(SmpCore.lore("<gray>Multi: <green>x" + x(mult) + " <dark_gray>(steigt mit jedem Item)"));
        lore.add(SmpCore.lore("<yellow>Klicken zum Verkaufen"));
        meta.lore(lore);
        b.setItemMeta(meta);
        inv.setItem(BUTTON, b);
    }

    /** Verkauft alles Verkaufbare im Menue und gibt den Rest zurueck. */
    private void finish(Player pl, Inventory inv) {
        double before = mult(pl);
        double total = 0;
        int count = 0;
        boolean returned = false;
        for (int i = 0; i < ITEM_SLOTS; i++) {
            ItemStack it = inv.getItem(i);
            if (it == null) continue;
            inv.setItem(i, null);
            if (sellable(it)) {
                total += it.getAmount() * price(it.getType()) * before;
                count += it.getAmount();
            } else {
                SmpCore.give(pl, it);
                returned = true;
            }
        }
        if (count > 0) pay(pl, count, total, before);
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
        double before = mult(pl);
        int n = h.getAmount();
        double gain = n * price(h.getType()) * before;
        pl.getInventory().setItemInMainHand(null);
        pay(pl, n, gain, before);
    }

    public void sellAll(Player pl) {
        double before = mult(pl);
        double total = 0;
        int count = 0;
        ItemStack[] c = pl.getInventory().getStorageContents();
        for (int i = 0; i < c.length; i++) {
            ItemStack it = c[i];
            if (!sellable(it)) continue;
            total += it.getAmount() * price(it.getType()) * before;
            count += it.getAmount();
            c[i] = null;
        }
        if (count == 0) {
            p.msg(pl, "<red>Du hast nichts Verkaufbares.");
            return;
        }
        pl.getInventory().setStorageContents(c);
        pay(pl, count, total, before);
    }
}
