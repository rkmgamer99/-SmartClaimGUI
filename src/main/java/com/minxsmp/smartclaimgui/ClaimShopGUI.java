package com.minxsmp.smartclaimgui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class ClaimShopGUI {

    public static final String SHOP_TITLE = "Claim Shop";
    public static final String CONFIRM_TITLE = "Confirm Purchase";

    public record ShopPack(String id, String displayName, int blocks, double price, Material material) {}

    private final SmartClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final Map<Integer, ShopPack> slotMap = new HashMap<>();
    private final Map<UUID, ShopPack> pendingPurchase = new HashMap<>();

    public ClaimShopGUI(SmartClaimPlugin plugin, ClaimManager claimManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
    }

    public void openShop(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("§8" + SHOP_TITLE));
        slotMap.clear();

        String currency = plugin.getConfig().getString("shop.currency-symbol", "₹");
        double balance = plugin.getEconomy() != null ? plugin.getEconomy().getBalance(player) : 0;

        inv.setItem(4, createItem(
                Material.GOLD_INGOT,
                "§e§lYour Balance & Blocks",
                List.of(
                        "§7Money: §a" + currency + (long) balance,
                        "§7Claim Blocks: §b" + claimManager.getRemainingBlocks(player.getUniqueId())
                )
        ));

        ConfigurationSection packsSec = plugin.getConfig().getConfigurationSection("shop.packs");
        int[] packSlots = {11, 12, 13, 14, 15};
        int idx = 0;

        if (packsSec != null) {
            for (String key : packsSec.getKeys(false)) {
                if (idx >= packSlots.length) break;
                String name = color(packsSec.getString(key + ".name", "&aClaim Blocks"));
                int blocks = packsSec.getInt(key + ".blocks", 100);
                double price = packsSec.getDouble(key + ".price", 1000);
                Material mat = Material.matchMaterial(packsSec.getString(key + ".material", "GRASS_BLOCK"));
                if (mat == null) mat = Material.GRASS_BLOCK;

                ShopPack pack = new ShopPack(key, name, blocks, price, mat);
                int slot = packSlots[idx++];
                slotMap.put(slot, pack);

                inv.setItem(slot, createItem(
                        mat,
                        name,
                        List.of(
                                "§7Blocks: §b+" + blocks,
                                "§7Price: §a" + currency + (long) price,
                                "",
                                "§eClick to buy!"
                        )
                ));
            }
        }

        inv.setItem(22, createItem(Material.BARRIER, "§cClose Shop", List.of("§7Click to close")));
        player.openInventory(inv);
    }

    public void openConfirm(Player player, ShopPack pack) {
        pendingPurchase.put(player.getUniqueId(), pack);
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("§8" + CONFIRM_TITLE));
        String currency = plugin.getConfig().getString("shop.currency-symbol", "₹");

        ItemStack green = createItem(Material.LIME_STAINED_GLASS_PANE, "§a§lCONFIRM BUY", List.of(
                "§7Buy §b" + pack.blocks() + " Claim Blocks",
                "§7For §a" + currency + (long) pack.price()
        ));
        ItemStack red = createItem(Material.RED_STAINED_GLASS_PANE, "§c§lCANCEL", List.of(
                "§7Return to Claim Shop"
        ));
        ItemStack yellow = createItem(Material.YELLOW_STAINED_GLASS_PANE, "§e", List.of());

        // Left side = Green (Confirm)
        for (int s : new int[]{0, 1, 2, 9, 10, 11, 18, 19, 20}) inv.setItem(s, green);
        // Right side = Red (Cancel)
        for (int s : new int[]{6, 7, 8, 15, 16, 17, 24, 25, 26}) inv.setItem(s, red);
        // Middle column = Yellow border + Item preview
        for (int s : new int[]{3, 4, 5, 12, 14, 21, 22, 23}) inv.setItem(s, yellow);

        inv.setItem(13, createItem(
                pack.material(),
                pack.displayName(),
                List.of(
                        "§7Blocks: §b+" + pack.blocks(),
                        "§7Cost: §a" + currency + (long) pack.price()
                )
        ));

        player.openInventory(inv);
    }

    public void handleShopClick(Player player, int rawSlot) {
        if (rawSlot == 22) {
            player.closeInventory();
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.8f);
            return;
        }
        ShopPack pack = slotMap.get(rawSlot);
        if (pack != null) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.9f, 1.2f);
            openConfirm(player, pack);
        }
    }

    public void handleConfirmClick(Player player, int rawSlot) {
        ShopPack pack = pendingPurchase.get(player.getUniqueId());
        if (pack == null) {
            player.closeInventory();
            return;
        }

        // Green side slots (Confirm)
        if (rawSlot % 9 <= 2) {
            pendingPurchase.remove(player.getUniqueId());
            if (plugin.getEconomy() == null) {
                player.sendMessage("§cVault Economy plugin not found on server!");
                player.closeInventory();
                return;
            }

            String currency = plugin.getConfig().getString("shop.currency-symbol", "₹");
            if (!plugin.getEconomy().has(player, pack.price())) {
                player.sendMessage("§cNot enough money! You need §e" + currency + (long) pack.price());
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.6f);
                player.closeInventory();
                return;
            }

            plugin.getEconomy().withdrawPlayer(player, pack.price());
            claimManager.addClaimBlocks(player.getUniqueId(), pack.blocks());
            player.sendMessage("§aPurchased §b" + pack.blocks() + " Claim Blocks §afor §e" + currency + (long) pack.price() + "§a!");
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.3f);
            player.closeInventory();
            return;
        }

        // Red side slots (Cancel)
        if (rawSlot % 9 >= 6) {
            pendingPurchase.remove(player.getUniqueId());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
            openShop(player);
        }
    }

    private ItemStack createItem(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name));
        meta.lore(lore.stream().map(Component::text).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
