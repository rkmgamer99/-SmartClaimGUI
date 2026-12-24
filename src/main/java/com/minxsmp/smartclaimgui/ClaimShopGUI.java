package com.minxsmp.smartclaimgui;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

public class ClaimShopGUI implements Listener {

    private static SmartClaimPlugin pluginInstance;
    private static boolean registered = false;

    public static void open(SmartClaimPlugin plugin, Player p) {
        if (!registered) {
            pluginInstance = plugin;
            Bukkit.getPluginManager().registerEvents(new ClaimShopGUI(), plugin);
            registered = true;
        }

        Inventory inv = Bukkit.createInventory(null, 27, ChatColor.DARK_GRAY + "Claim Shop");

        // White Glass Border
        ItemStack border = createItem(Material.WHITE_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) {
            if (i < 9 || i >= 18 || i % 9 == 0 || i % 9 == 8) {
                inv.setItem(i, border);
            }
        }

        int total = plugin.getClaimManager().getClaimBlocks(p.getUniqueId());
        int used = plugin.getClaimManager().getUsedBlocks(p.getUniqueId());
        int remaining = plugin.getClaimManager().getRemainingBlocks(p.getUniqueId());

        inv.setItem(4, createItem(
                Material.GOLD_INGOT,
                ChatColor.YELLOW + "Your Claim Blocks",
                List.of(
                        ChatColor.GRAY + "Remaining: " + ChatColor.GREEN + remaining,
                        ChatColor.GRAY + "Used: " + ChatColor.RED + used,
                        ChatColor.GRAY + "Total: " + ChatColor.WHITE + total
                )
        ));

        // 100 Blocks
        inv.setItem(10, createItem(
                Material.EMERALD,
                ChatColor.GREEN + "+100 Claim Blocks",
                List.of(
                        ChatColor.GRAY + "Price: " + ChatColor.GOLD + "$1,000",
                        ChatColor.DARK_GRAY + "Click to buy"
                )
        ));

        // 500 Blocks
        inv.setItem(12, createItem(
                Material.EMERALD_BLOCK,
                ChatColor.GREEN + "+500 Claim Blocks",
                List.of(
                        ChatColor.GRAY + "Price: " + ChatColor.GOLD + "$4,500",
                        ChatColor.DARK_GRAY + "Click to buy"
                )
        ));

        // 1000 Blocks
        inv.setItem(14, createItem(
                Material.DIAMOND,
                ChatColor.AQUA + "+1,000 Claim Blocks",
                List.of(
                        ChatColor.GRAY + "Price: " + ChatColor.GOLD + "$8,500",
                        ChatColor.DARK_GRAY + "Click to buy"
                )
        ));

        // Playtime Rewards Button -> Opens PlaytimeManager GUI directly!
        String formattedPlaytime = plugin.getPlaytimeManager().getFormattedPlaytime(p.getUniqueId());
        inv.setItem(16, createItem(
                Material.CLOCK,
                ChatColor.LIGHT_PURPLE + "Playtime Rewards",
                List.of(
                        ChatColor.GRAY + "Your Playtime: " + ChatColor.WHITE + formattedPlaytime,
                        ChatColor.YELLOW + "Click to open Playtime Rewards!"
                )
        ));

        // Close Button
        inv.setItem(22, createItem(
                Material.BARRIER,
                ChatColor.RED + "Close",
                List.of(ChatColor.GRAY + "Click to close menu")
        ));

        p.openInventory(inv);
    }

    @EventHandler
    public void onShopClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = ChatColor.stripColor(e.getView().getTitle());
        if (!title.equals("Claim Shop")) return;

        e.setCancelled(true);
        if (pluginInstance == null) return;

        int slot = e.getRawSlot();
        if (slot == 22) {
            p.closeInventory();
            return;
        }

        if (slot == 16) {
            pluginInstance.getPlaytimeManager().openGUI(p, 0);
            return;
        }

        if (slot == 10) buyBlocks(p, 100, 1000.0);
        else if (slot == 12) buyBlocks(p, 500, 4500.0);
        else if (slot == 14) buyBlocks(p, 1000, 8500.0);
    }

    private void buyBlocks(Player p, int blocks, double price) {
        Economy eco = pluginInstance.getEconomy();
        if (eco == null) {
            p.sendMessage(ChatColor.RED + "Economy (Vault) plugin not found on server!");
            return;
        }
        if (eco.getBalance(p) < price) {
            p.sendMessage(ChatColor.RED + "You don't have enough money! Need $" + price);
            return;
        }
        eco.withdrawPlayer(p, price);
        pluginInstance.getClaimManager().addClaimBlocks(p.getUniqueId(), blocks);
        p.sendMessage(ChatColor.GREEN + "Purchased " + ChatColor.YELLOW + blocks + " claim blocks" + ChatColor.GREEN + " for $" + price + "!");
        open(pluginInstance, p); // Menu refresh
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
