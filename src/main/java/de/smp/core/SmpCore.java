package de.smp.core;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Locale;

public final class SmpCore extends JavaPlugin {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final String[] CMDS = {"spawn", "setspawn", "crate", "sus", "sustp", "afk", "shop", "shardshop",
            "addtoshardshop", "sell", "sellmulti", "balance", "pay", "baltop", "shards", "rtp", "home", "sethome",
            "delhome", "bounty", "bounties", "stats", "eco", "smpcore"};
    private static final String[] STAFF_CMDS = {"freeze", "mute", "unmute", "vanish", "invsee", "staffchat", "clearchat"};
    private static final String[] TPA_CMDS = {"tpa", "tpahere", "tpaccept", "tpdeny", "tpaauto"};
    private static final String[] TEAM_CMDS = {"team", "tc"};

    public Data data;
    public Shops shops;
    public Sell sell;
    public Crates crates;
    public Board board;
    public AntiCheat ac;
    public Afk afk;
    public Combat combat;
    public Staff staff;
    public SpawnProtect spawnProtect;
    public Tpa tpa;
    public Auction auction;
    public Ranks ranks;
    public Teams teams;
    public Guide guide;

    public static Component c(String s) {
        return MM.deserialize(s);
    }

    public static Component lore(String s) {
        return MM.deserialize(s).decoration(TextDecoration.ITALIC, false);
    }

    public static String fmt(double d) {
        return String.format(Locale.GERMANY, "%,.2f", d);
    }

    public static void give(Player pl, ItemStack it) {
        pl.getInventory().addItem(it).values()
                .forEach(rest -> pl.getWorld().dropItemNaturally(pl.getLocation(), rest));
    }

    public void msg(CommandSender s, String m) {
        s.sendMessage(c(getConfig().getString("prefix", "") + m));
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!new File(getDataFolder(), "shop.yml").exists()) saveResource("shop.yml", false);
        if (!new File(getDataFolder(), "sell.yml").exists()) saveResource("sell.yml", false);

        data = new Data(this);
        shops = new Shops(this);
        sell = new Sell(this);
        crates = new Crates(this);
        board = new Board(this);
        ac = new AntiCheat(this);
        afk = new Afk(this);
        combat = new Combat(this);
        staff = new Staff(this);
        spawnProtect = new SpawnProtect(this);
        tpa = new Tpa(this);
        auction = new Auction(this);
        ranks = new Ranks(this);
        teams = new Teams(this);
        guide = new Guide(this);

        PluginManager pm = getServer().getPluginManager();
        for (Listener l : new Listener[]{shops, sell, crates, board, ac, afk, combat, staff, spawnProtect, auction,
                ranks, teams, guide}) {
            pm.registerEvents(l, this);
        }

        Cmds cmds = new Cmds(this);
        for (String n : CMDS) {
            PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(cmds);
                pc.setTabCompleter(cmds);
            }
        }
        for (String n : STAFF_CMDS) {
            PluginCommand pc = getCommand(n);
            if (pc != null) pc.setExecutor(staff);
        }
        for (String n : TPA_CMDS) {
            PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(tpa);
                pc.setTabCompleter(tpa);
            }
        }
        for (String n : TEAM_CMDS) {
            PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(teams);
                pc.setTabCompleter(teams);
            }
        }
        PluginCommand ah = getCommand("ah");
        if (ah != null) {
            ah.setExecutor(auction);
            ah.setTabCompleter(auction);
        }
        PluginCommand gd = getCommand("guide");
        if (gd != null) {
            gd.setExecutor(guide);
            gd.setTabCompleter(guide);
        }

        afk.init();
        Bukkit.getScheduler().runTaskTimer(this, () -> data.save(), 6000L, 6000L);

        if (pm.getPlugin("ViaVersion") == null || pm.getPlugin("ViaBackwards") == null) {
            getLogger().warning("ViaVersion und/oder ViaBackwards fehlen - Clients 1.21.10 und 26.x koennen NICHT joinen!");
        }
    }

    @Override
    public void onDisable() {
        if (data != null) data.save();
        if (crates != null) crates.save();
        if (shops != null) shops.saveShard();
        if (auction != null) auction.save();
    }
}
