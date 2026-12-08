package de.smp.core;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.List;

public class Menu implements InventoryHolder {
    public final String type;
    public Inventory inv;
    public final List<Object> refs = new ArrayList<>();

    public Menu(String type) {
        this.type = type;
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }
}
