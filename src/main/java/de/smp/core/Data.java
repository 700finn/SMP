package de.smp.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class Data {
    private final SmpCore plugin;
    private final File file;
    private final YamlConfiguration yml;

    public Data(SmpCore plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        this.file = new File(plugin.getDataFolder(), "data.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    public void save() {
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("data.yml konnte nicht gespeichert werden: " + e.getMessage());
        }
    }

    private String path(UUID u, String k) {
        return "players." + u + "." + k;
    }

    /** Keys: money, shards, kills, deaths, playtime (Sekunden), bounty */
    public double get(UUID u, String k) {
        String p = path(u, k);
        if (!yml.contains(p) && k.equals("money")) return plugin.getConfig().getDouble("start-money", 500);
        return yml.getDouble(p, 0);
    }

    public void set(UUID u, String k, double v) {
        yml.set(path(u, k), Math.round(v * 100.0) / 100.0);
    }

    public void add(UUID u, String k, double v) {
        set(u, k, get(u, k) + v);
    }

    public Map<UUID, Double> all(String key) {
        Map<UUID, Double> m = new HashMap<>();
        ConfigurationSection s = yml.getConfigurationSection("players");
        if (s == null) return m;
        for (String id : s.getKeys(false)) {
            try {
                UUID u = UUID.fromString(id);
                m.put(u, get(u, key));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return m;
    }

    // ---- Orte (als Text gespeichert, damit Multiverse-Welten auch spaet geladen werden koennen) ----
    public static String enc(Location l) {
        return l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch();
    }

    public static Location dec(String s) {
        if (s == null) return null;
        String[] a = s.split(";");
        World w = Bukkit.getWorld(a[0]);
        if (w == null) return null;
        return new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]),
                Float.parseFloat(a[4]), Float.parseFloat(a[5]));
    }

    public void setSpawn(Location l) {
        yml.set("spawn", enc(l));
    }

    public Location spawn() {
        return dec(yml.getString("spawn"));
    }

    public void setHome(UUID u, String name, Location l) {
        yml.set("players." + u + ".homes." + name.toLowerCase(), enc(l));
    }

    public Location home(UUID u, String name) {
        return dec(yml.getString("players." + u + ".homes." + name.toLowerCase()));
    }

    public void delHome(UUID u, String name) {
        yml.set("players." + u + ".homes." + name.toLowerCase(), null);
    }

    public Set<String> homes(UUID u) {
        ConfigurationSection s = yml.getConfigurationSection("players." + u + ".homes");
        return s == null ? Set.of() : s.getKeys(false);
    }
}
