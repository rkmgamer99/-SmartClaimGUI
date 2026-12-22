package com.minxsmp.smartclaimgui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ClaimGUI {

    public static final String MAIN_TITLE = "Claim Menu";
    public static final String SETTINGS_TITLE = "Claim Settings";
    public static final String MEMBERS_TITLE = "Claim Members";
    public static final String BANS_TITLE = "Claim Bans";

    private final SmartClaimPlugin plugin;
    private final ClaimManager manager;

    public ClaimGUI(SmartClaimPlugin plugin, ClaimManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    public void openMain(Player player, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("§8" + MAIN_TITLE));

        inv.setItem(10, item(Material.COMPARATOR, "§aClaim Settings", List.of(
                "§7Toggle Explosions, Fire, Mobs,",
                "§7PvP, Containers, and Doors"
        )));
        inv.setItem(11, item(Material.PLAYER_HEAD, "§bMembers", List.of(
                "§7Trusted Players: §f" + claim.trusted.size(),
                "§eClick to view trusted players"
        )));
        inv.setItem(12, item(Material.REDSTONE_BLOCK, "§cBans", List.of(
                "§7Banned Players: §f" + claim.banned.size(),
                "§eClick to view banned players"
        )));
        inv.setItem(14, item(Material.ENDER_PEARL, "§dClaim TP (RTP)", List.of(
                "§7Countdown teleport to this claim"
        )));
        inv.setItem(15, item(Material.BOOK, "§eClaim Info", List.of(
                "§7Name: §f" + claim.name,
                "§7Owner: §f" + manager.ownerName(claim.owner),
                "§7Area: §f" + claim.area() + " blocks",
                "§7Remaining Blocks: §a" + manager.getRemainingBlocks(claim.owner)
        )));
        inv.setItem(16, item(Material.BARRIER, "§cDelete Claim", List.of(
                "§7Remove this claim permanently"
        )));

        inv.setItem(22, item(Material.EMERALD, "§aOpen Claim Shop", List.of(
                "§7Buy more Claim Blocks with Money"
        )));

        player.openInventory(inv);
    }

    public void openSettings(Player player, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("§8" + SETTINGS_TITLE));

        int slot = 10;
        for (Map.Entry<String, Boolean> entry : claim.settings.entrySet()) {
            boolean enabled = entry.getValue();
            inv.setItem(slot++, item(
                    enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                    (enabled ? "§a" : "§c") + entry.getKey(),
                    List.of(
                            "§7Status: " + (enabled ? "§aENABLED" : "§cDISABLED"),
                            "§eClick to toggle"
                    )
            ));
        }

        inv.setItem(18, item(Material.ARROW, "§e◀ Back", List.of("§7Return to Claim Menu")));
        inv.setItem(22, item(Material.BARRIER, "§cClose", List.of("§7Click to close")));
        inv.setItem(26, item(Material.EMERALD_BLOCK, "§6Apply To All Claims", List.of(
                "§7Copy these settings to all",
                "§7of your claims"
        )));

        player.openInventory(inv);
    }

    public void openMembers(Player player, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("§8" + MEMBERS_TITLE));

        int slot = 0;
        for (UUID id : claim.trusted) {
            if (slot >= 18) break;
            inv.setItem(slot++, skull(id, "§a" + manager.ownerName(id), List.of("§7Status: §aTrusted", "§7Use /untrust " + manager.ownerName(id))));
        }

        inv.setItem(18, item(Material.ARROW, "§e◀ Back", List.of("§7Return to Claim Menu")));
        inv.setItem(22, item(Material.BARRIER, "§cClose", List.of("§7Use /trust <player> to add")));

        player.openInventory(inv);
    }

    public void openBans(Player player, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 27, Component.text("§8" + BANS_TITLE));

        int slot = 0;
        for (UUID id : claim.banned) {
            if (slot >= 18) break;
            inv.setItem(slot++, skull(id, "§c" + manager.ownerName(id), List.of("§7Status: §cBanned")));
        }

        inv.setItem(18, item(Material.ARROW, "§e◀ Back", List.of("§7Return to Claim Menu")));
        inv.setItem(22, item(Material.BARRIER, "§cClose", List.of("§7Use /claimban <player> to ban")));

        player.openInventory(inv);
    }

    private ItemStack item(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name));
        meta.lore(lore.stream().map(Component::text).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    private ItemStack skull(UUID uuid, String name, List<String> lore) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) stack.getItemMeta();
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid));
        meta.displayName(Component.text(name));
        meta.lore(lore.stream().map(Component::text).toList());
        stack.setItemMeta(meta);
        return stack;
    }
}
