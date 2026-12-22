package com.minxsmp.smartclaimgui;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public class ClaimShopGUI {

    public static void open(SmartClaimPlugin plugin, Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, ChatColor.DARK_GRAY + "Claim Shop");

        ItemStack border = createItem(Material.WHITE_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) {
            if (i < 9 || i >= 18 || i % 9 == 0 || i % 9 == 8) {
                inv.setItem(i, border);
            }
        }

        int remaining = plugin.getClaimManager().getRemainingBlocks(p.getUniqueId());
        inv.setItem(4, createItem(
                Material.GOLD_INGOT,
                ChatColor.YELLOW + "Your Claim Blocks: " + ChatColor.GREEN + remaining,
                List.of(ChatColor.GRAY + "Use blocks to claim land.")
        ));

        inv.setItem(11, createItem(
                Material.EMERALD,
                ChatColor.GREEN + "+100 Claim Blocks",
                List.of(ChatColor.GRAY + "Price: $1000", ChatColor.DARK_GRAY + "Click to buy")
        ));

        inv.setItem(13, createItem(
                Material.EMERALD_BLOCK,
                ChatColor.GREEN + "+500 Claim Blocks",
                List.of(ChatColor.GRAY + "Price: $4500", ChatColor.DARK_GRAY + "Click to buy")
        ));

        inv.setItem(15, createItem(
                Material.DIAMOND,
                ChatColor.AQUA + "+1000 Claim Blocks",
                List.of(ChatColor.GRAY + "Price: $8500", ChatColor.DARK_GRAY + "Click to buy")
        ));

        inv.setItem(22, createItem(
                Material.BARRIER,
                ChatColor.RED + "Close",
                List.of(ChatColor.GRAY + "Click to close menu")
        ));

        p.openInventory(inv);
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
