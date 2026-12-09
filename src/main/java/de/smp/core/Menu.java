package de.smp.core;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public class Menu implements InventoryHolder {
    public final String type;
    public Inventory inv;
    /** Slot -> Objekt (Kategorie, Shop-Eintrag, Button) */
    public final Map<Integer, Object> slots = new HashMap<>();
    public String cat;
    public int page;

    public Menu(String type) {
        this.type = type;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
