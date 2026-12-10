package de.smp.core;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public class Menu implements InventoryHolder {
    public final String type;
    public Inventory inv;
    /** Slot -> Objekt (Kategorie, Shop-Eintrag, Button, Angebots-ID) */
    public final Map<Integer, Object> slots = new HashMap<>();
    public String cat;
    public int page;
    public int sort;
    public String query;

    public Menu(String type) {
        this.type = type;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
