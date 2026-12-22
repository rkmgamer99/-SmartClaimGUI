package com.minxsmp.smartclaimgui;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public class SettingsGUI {

    public static void open(SmartClaimPlugin plugin, Player p, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 36, ChatColor.DARK_GRAY + "Settings: " + ChatColor.YELLOW + claim.name);

        ItemStack border = createItem(Material.WHITE_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 36; i++) {
            if (i < 9 || i >= 27 || i % 9 == 0 || i % 9 == 8) {
                inv.setItem(i, border);
            }
        }

        setFlag(inv, 10, claim, "pvp", "PvP", Material.DIAMOND_SWORD);
        setFlag(inv, 11, claim, "build", "Block Break / Place", Material.GRASS_BLOCK);
        setFlag(inv, 12, claim, "chests", "Chest & Containers", Material.CHEST);
        setFlag(inv, 13, claim, "doors", "Doors & Trapdoors", Material.OAK_DOOR);
        setFlag(inv, 14, claim, "buttons", "Buttons & Levers", Material.LEVER);
        setFlag(inv, 15, claim, "mob-griefing", "Mob Griefing", Material.CREEPER_HEAD);
        setFlag(inv, 16, claim, "explosions", "Explosions (TNT)", Material.TNT);

        setFlag(inv, 19, claim, "fire-spread", "Fire Spread", Material.FLINT_AND_STEEL);
        setFlag(inv, 20, claim, "item-drop", "Item Drop", Material.DROPPER);
        setFlag(inv, 21, claim, "item-pickup", "Item Pickup", Material.HOPPER);
        setFlag(inv, 22, claim, "mobs", "Hostile Mob Spawning", Material.ZOMBIE_HEAD);
        setFlag(inv, 23, claim, "entry", "Player Entry", Material.IRON_BOOTS);
        setFlag(inv, 24, claim, "use", "General Interact", Material.ENDER_PEARL);

        inv.setItem(31, createItem(Material.BARRIER, ChatColor.RED + "Close", List.of(ChatColor.GRAY + "Click to close menu")));

        p.openInventory(inv);
    }

    private static void setFlag(Inventory inv, int slot, ClaimManager.Claim claim, String key, String displayName, Material mat) {
        boolean enabled = claim.settings.getOrDefault(key, false);
        String status = enabled ? ChatColor.GREEN + "ON" : ChatColor.RED + "OFF";
        ItemStack item = createItem(
                mat,
                ChatColor.YELLOW + displayName + ": " + status,
                List.of(
                        ChatColor.GRAY + "Flag: " + key,
                        ChatColor.DARK_GRAY + "Click to toggle " + (enabled ? "OFF" : "ON")
                )
        );
        inv.setItem(slot, item);
    }

    private static ItemStack createItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }
}
