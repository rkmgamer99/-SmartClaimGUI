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

    public static void open(SmartClaimPlugin plugin, Player player, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 36, ChatColor.DARK_GRAY + "Settings: " + ChatColor.YELLOW + claim.name);

        ItemStack border = makeItem(Material.WHITE_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 36; i++) {
            if (i < 9 || i >= 27 || i % 9 == 0 || i % 9 == 8) {
                inv.setItem(i, border);
            }
        }

        // Info item (Blocks instead of Chunks)
        inv.setItem(4, makeItem(Material.BOOK,
                ChatColor.GOLD + "" + ChatColor.BOLD + claim.name + " Info",
                List.of(
                        ChatColor.GRAY + "Owner: " + ChatColor.GREEN + plugin.getClaimManager().ownerName(claim.owner),
                        ChatColor.GRAY + "Claim Size: " + ChatColor.AQUA + claim.area() + " Blocks",
                        ChatColor.GRAY + "Remaining Blocks: " + ChatColor.YELLOW + plugin.getClaimManager().getRemainingBlocks(claim.owner),
                        ChatColor.GRAY + "World: " + ChatColor.WHITE + claim.world
                )));

        // All 13 permission flags
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24};
        Material[] icons = {
                Material.TNT, Material.FLINT_AND_STEEL, Material.CREEPER_HEAD, Material.DIAMOND_SWORD,
                Material.CHEST, Material.OAK_DOOR, Material.LEVER,
                Material.IRON_PICKAXE, Material.GRASS_BLOCK, Material.EMERALD,
                Material.SPAWNER, Material.ITEM_FRAME, Material.ENDER_PEARL
        };
        String[] labels = {
                "Explosions", "Fire Spread", "Mob Grief", "PvP",
                "Containers", "Doors & Gates", "Buttons & Levers",
                "Block Break", "Block Place", "Villager Trading",
                "Spawners", "Item Frames", "Ender Pearl"
        };

        for (int i = 0; i < ClaimManager.ALL_FLAGS.size() && i < slots.length; i++) {
            String key = ClaimManager.ALL_FLAGS.get(i);
            boolean enabled = claim.settings.getOrDefault(key, false);
            String state = enabled ? ChatColor.GREEN + "ALLOWED" : ChatColor.RED + "DENIED";
            inv.setItem(slots[i], makeItem(icons[i],
                    ChatColor.YELLOW + labels[i],
                    List.of(
                            ChatColor.GRAY + "Flag: " + ChatColor.DARK_GRAY + key,
                            ChatColor.GRAY + "Status: " + state,
                            "",
                            ChatColor.AQUA + "Click to toggle!"
                    )));
        }

        inv.setItem(31, makeItem(Material.BARRIER, ChatColor.RED + "Close Menu", List.of()));
        player.openInventory(inv);
    }

    private static ItemStack makeItem(Material mat, String name, List<String> lore) {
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
