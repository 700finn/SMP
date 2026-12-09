package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Crates implements Listener {
    private record Reward(ItemStack item, int weight) {}

    private final SmpCore p;
    private final File file;
    private final YamlConfiguration y;
    private final Map<String, List<Reward>> rewards = new HashMap<>();
    private final Map<String, String> blocks = new HashMap<>(); // "welt;x;y;z" -> Crate-Name
    private final NamespacedKey keyKey;
    private final Random rnd = new Random();

    public Crates(SmpCore p) {
        this.p = p;
        this.file = new File(p.getDataFolder(), "crates.yml");
        this.y = YamlConfiguration.loadConfiguration(file);
        this.keyKey = new NamespacedKey(p, "crate_key");
        load();
    }

    private void load() {
        ConfigurationSection s = y.getConfigurationSection("crates");
        if (s == null) return;
        for (String name : s.getKeys(false)) {
            List<Reward> l = new ArrayList<>();
            ConfigurationSection r = s.getConfigurationSection(name + ".rewards");
            if (r != null) {
                for (String i : r.getKeys(false)) {
                    ItemStack it = r.getItemStack(i + ".item");
                    if (it != null) l.add(new Reward(it, Math.max(1, r.getInt(i + ".weight", 1))));
                }
            }
            rewards.put(name, l);
            for (String b : s.getStringList(name + ".blocks")) blocks.put(b, name);
        }
    }

    public void save() {
        y.set("crates", null);
        for (var en : rewards.entrySet()) {
            String n = en.getKey();
            int i = 0;
            for (Reward r : en.getValue()) {
                y.set("crates." + n + ".rewards." + i + ".item", r.item());
                y.set("crates." + n + ".rewards." + i + ".weight", r.weight());
                i++;
            }
            List<String> bl = new ArrayList<>();
            for (var b : blocks.entrySet()) if (b.getValue().equals(n)) bl.add(b.getKey());
            y.set("crates." + n + ".blocks", bl);
        }
        try {
            y.save(file);
        } catch (IOException e) {
            p.getLogger().warning("crates.yml: " + e.getMessage());
        }
    }

    public List<String> names() {
        return new ArrayList<>(rewards.keySet());
    }

    private static String key(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    public ItemStack keyItem(String name, int n) {
        ItemStack it = new ItemStack(Material.TRIPWIRE_HOOK, n);
        ItemMeta m = it.getItemMeta();
        m.displayName(SmpCore.lore("<gold><bold>Crate Key</bold> <gray>- <yellow>" + name));
        m.setEnchantmentGlintOverride(true);
        m.getPersistentDataContainer().set(keyKey, PersistentDataType.STRING, name);
        it.setItemMeta(m);
        return it;
    }

    // ---------- /crate ----------
    public void command(Player pl, String[] a) {
        if (a.length == 0) {
            p.msg(pl, "<red>/crate <create|additem|place|remove|givekey|list|delete>");
            return;
        }
        String sub = a[0].toLowerCase();
        String name = a.length > 1 ? a[1].toLowerCase() : null;
        switch (sub) {
            case "create" -> {
                if (name == null) { p.msg(pl, "<red>/crate create <name>"); return; }
                if (rewards.containsKey(name)) { p.msg(pl, "<red>Die Crate gibt es schon."); return; }
                rewards.put(name, new ArrayList<>());
                save();
                p.msg(pl, "<green>Crate <yellow>" + name + "<green> erstellt. Mit <yellow>/crate additem " + name + " <gewicht><green> Rewards hinzufuegen.");
            }
            case "additem" -> {
                if (name == null || a.length < 3 || !rewards.containsKey(name)) { p.msg(pl, "<red>/crate additem <name> <gewicht>"); return; }
                ItemStack h = pl.getInventory().getItemInMainHand();
                if (h.getType().isAir()) { p.msg(pl, "<red>Halte ein Item in der Hand."); return; }
                int w;
                try { w = Math.max(1, Integer.parseInt(a[2])); } catch (NumberFormatException e) { p.msg(pl, "<red>Gewicht muss eine Zahl sein."); return; }
                rewards.get(name).add(new Reward(h.clone(), w));
                save();
                p.msg(pl, "<green>Reward hinzugefuegt (Gewicht " + w + ").");
            }
            case "place" -> {
                if (name == null || !rewards.containsKey(name)) { p.msg(pl, "<red>/crate place <name>"); return; }
                Block b = pl.getTargetBlockExact(6);
                if (b == null) { p.msg(pl, "<red>Schau einen Block an."); return; }
                blocks.put(key(b), name);
                save();
                p.msg(pl, "<green>Dieser Block ist jetzt die Crate <yellow>" + name + "<green>. Rechtsklick mit Key oeffnet sie.");
            }
            case "remove" -> {
                Block b = pl.getTargetBlockExact(6);
                if (b == null || blocks.remove(key(b)) == null) { p.msg(pl, "<red>Das ist keine Crate."); return; }
                save();
                p.msg(pl, "<green>Crate-Block entfernt.");
            }
            case "givekey" -> {
                if (a.length < 3 || !rewards.containsKey(a[2].toLowerCase())) { p.msg(pl, "<red>/crate givekey <spieler> <crate> [anzahl]"); return; }
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t == null) { p.msg(pl, "<red>Spieler nicht online."); return; }
                int n = 1;
                if (a.length > 3) try { n = Math.max(1, Integer.parseInt(a[3])); } catch (NumberFormatException ignored) {}
                SmpCore.give(t, keyItem(a[2].toLowerCase(), n));
                p.msg(pl, "<green>" + n + " Key(s) an " + t.getName() + " gegeben.");
            }
            case "delete" -> {
                if (name == null || rewards.remove(name) == null) { p.msg(pl, "<red>Crate nicht gefunden."); return; }
                blocks.values().removeIf(v -> v.equals(name));
                save();
                p.msg(pl, "<green>Crate geloescht.");
            }
            case "list" -> p.msg(pl, "<yellow>Crates: <white>" + (rewards.isEmpty() ? "keine" : String.join(", ", rewards.keySet())));
            default -> p.msg(pl, "<red>Unbekannter Unterbefehl.");
        }
    }

    // ---------- Oeffnen ----------
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        String crate = blocks.get(key(e.getClickedBlock()));
        if (crate == null) return;
        e.setCancelled(true);
        Player pl = e.getPlayer();
        List<Reward> rs = rewards.get(crate);
        if (rs == null || rs.isEmpty()) { p.msg(pl, "<red>Diese Crate hat noch keine Rewards."); return; }
        ItemStack h = pl.getInventory().getItemInMainHand();
        String k = h.hasItemMeta() ? h.getItemMeta().getPersistentDataContainer().get(keyKey, PersistentDataType.STRING) : null;
        if (!crate.equals(k)) { p.msg(pl, "<red>Du brauchst einen <yellow>" + crate + "<red>-Key in der Hand."); return; }
        h.setAmount(h.getAmount() - 1);
        open(pl, rs, crate);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (blocks.containsKey(key(e.getBlock()))) {
            e.setCancelled(true);
            p.msg(e.getPlayer(), "<red>Crate-Bloecke entfernst du mit /crate remove.");
        }
    }

    private Reward pick(List<Reward> rs) {
        int total = rs.stream().mapToInt(Reward::weight).sum();
        int r = rnd.nextInt(total);
        for (Reward x : rs) {
            r -= x.weight();
            if (r < 0) return x;
        }
        return rs.get(0);
    }

    private void open(Player pl, List<Reward> rs, String crate) {
        Menu m = new Menu("crate");
        Inventory inv = Bukkit.createInventory(m, 27, SmpCore.c("<gold><bold>Crate: " + crate));
        m.inv = inv;
        ItemStack pane = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta pm = pane.getItemMeta();
        pm.displayName(SmpCore.c(" "));
        pane.setItemMeta(pm);
        for (int i = 0; i < 27; i++) inv.setItem(i, pane);
        pl.openInventory(inv);

        Reward win = pick(rs);
        int[] t = {0};
        boolean[] done = {false};
        new BukkitRunnable() {
            @Override
            public void run() {
                if (done[0]) { cancel(); return; }
                boolean closed = !pl.isOnline() || pl.getOpenInventory().getTopInventory() != inv;
                t[0]++;
                if (!closed && t[0] <= 14) {
                    inv.setItem(13, pick(rs).item().clone());
                    pl.playSound(pl.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.0f + t[0] * 0.05f);
                    return;
                }
                done[0] = true;
                cancel();
                if (!closed) inv.setItem(13, win.item().clone());
                if (pl.isOnline()) {
                    SmpCore.give(pl, win.item().clone());
                    pl.playSound(pl.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                    p.msg(pl, "<green>Du hast gewonnen: <yellow>" + win.item().getAmount() + "x " + win.item().getType().name());
                }
                if (!closed) Bukkit.getScheduler().runTaskLater(p, () -> pl.closeInventory(), 40L);
            }
        }.runTaskTimer(p, 0L, 4L);
    }
}
