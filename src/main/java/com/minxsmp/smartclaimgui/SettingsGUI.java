package com.minxsmp.smartclaimgui;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.List;
import java.util.UUID;

public class SettingsGUI {

    public static void open(SmartClaimPlugin plugin, Player p, ClaimManager.Claim claim) {
        openSettings(plugin, p, claim);
    }

    // ---- PAGE 1: SETTINGS (All Permissions Separate & Organized) ----
    public static void openSettings(SmartClaimPlugin plugin, Player p, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 54, ChatColor.DARK_GRAY + "Settings: " + ChatColor.YELLOW + claim.name);
        addTopBar(inv, claim, 1);

        // Row 2: Building, Mining, Chests & Doors
        setFlag(inv, 9, claim, "block-break", "Block Break (Mine)", Material.IRON_PICKAXE);
        setFlag(inv, 10, claim, "block-place", "Block Place", Material.GRASS_BLOCK);
        setFlag(inv, 11, claim, "special-block-break", "Special Break (Spawners)", Material.SPAWNER);
        setFlag(inv, 12, claim, "chests", "Chests & Containers", Material.CHEST);
        setFlag(inv, 13, claim, "doors", "Doors", Material.OAK_DOOR);
        setFlag(inv, 14, claim, "gates", "Fence Gates", Material.OAK_FENCE_GATE);
        setFlag(inv, 15, claim, "trapdoors", "Trapdoors", Material.OAK_TRAPDOOR);
        setFlag(inv, 16, claim, "levers", "Levers", Material.LEVER);
        setFlag(inv, 17, claim, "buttons", "Buttons", Material.STONE_BUTTON);

        // Row 3: Redstone, Entities, Trading & Items (Pickup / Drop Alag-Alag)
        setFlag(inv, 18, claim, "redstone", "Redstone & Plates", Material.REDSTONE);
        setFlag(inv, 19, claim, "use", "General Interact", Material.CRAFTING_TABLE);
        setFlag(inv, 20, claim, "villager-trade", "Villager Trading", Material.EMERALD);
        setFlag(inv, 21, claim, "interact-entities", "Interact Entities (Mobs)", Material.LEAD);
        setFlag(inv, 22, claim, "item-pickup", "Item Pickup", Material.HOPPER);
        setFlag(inv, 23, claim, "item-drop", "Item Drop", Material.DROPPER);
        setFlag(inv, 24, claim, "armor-stands", "Armor Stands", Material.ARMOR_STAND);
        setFlag(inv, 25, claim, "item-frames", "Item Frames", Material.ITEM_FRAME);
        setFlag(inv, 26, claim, "buckets", "Buckets (Water/Lava)", Material.WATER_BUCKET);

        // Row 4: Movement, Vehicles & Travel
        setFlag(inv, 27, claim, "ender-pearl", "Ender Pearls", Material.ENDER_PEARL);
        setFlag(inv, 28, claim, "chorus-fruit", "Chorus Fruit", Material.CHORUS_FRUIT);
        setFlag(inv, 29, claim, "frost-walker", "Frost Walker", Material.ICE);
        setFlag(inv, 30, claim, "vehicles", "Vehicles (Boats/Carts)", Material.OAK_BOAT);
        setFlag(inv, 31, claim, "entry", "Player Entry", Material.IRON_BOOTS);

        // Quick Action: Apply to All Claims
        inv.setItem(35, createItem(
                Material.PURPLE_SHULKER_BOX,
                ChatColor.LIGHT_PURPLE + "Apply Settings to All Claims",
                List.of(
                        ChatColor.GRAY + "Copy these settings to all",
                        ChatColor.GRAY + "of your owned claims.",
                        ChatColor.DARK_GRAY + "Click to apply!"
                )
        ));

        // Row 5: Combat (PvP) & Natural Safety
        setFlag(inv, 38, claim, "pvp", "PvP (Combat)", Material.DIAMOND_SWORD);
        setFlag(inv, 39, claim, "explosions", "Explosions (TNT)", Material.TNT);
        setFlag(inv, 40, claim, "mob-griefing", "Mob Griefing", Material.CREEPER_HEAD);
        setFlag(inv, 41, claim, "fire-spread", "Fire Spread", Material.FLINT_AND_STEEL);
        setFlag(inv, 42, claim, "mobs", "Hostile Mob Spawning", Material.ZOMBIE_HEAD);

        // Close Button
        inv.setItem(49, createItem(Material.BARRIER, ChatColor.RED + "Close", List.of(ChatColor.GRAY + "Click to close menu")));
        p.openInventory(inv);
    }

    // ---- PAGE 2: MEMBERS ----
    public static void openMembers(SmartClaimPlugin plugin, Player p, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 54, ChatColor.DARK_GRAY + "Members: " + ChatColor.YELLOW + claim.name);
        addTopBar(inv, claim, 2);

        inv.setItem(10, createSkull(claim.owner, ChatColor.GOLD + "Owner: " + ChatColor.GREEN + plugin.getClaimManager().ownerName(claim.owner),
                List.of(ChatColor.GRAY + "Owner of this claim")));

        int slot = 11;
        for (UUID tid : claim.trusted) {
            if (slot >= 44) break;
            if ((slot + 1) % 9 == 0) slot += 2;
            String name = plugin.getClaimManager().ownerName(tid);
            inv.setItem(slot++, createSkull(tid, ChatColor.YELLOW + name,
                    List.of(ChatColor.GRAY + "Role: " + ChatColor.GREEN + "Trusted Member", ChatColor.DARK_GRAY + "Use /claim untrust " + name + " to remove")));
        }

        inv.setItem(49, createItem(Material.BARRIER, ChatColor.RED + "Close", List.of(ChatColor.GRAY + "Click to close menu")));
        p.openInventory(inv);
    }

    // ---- PAGE 3: BANS ----
    public static void openBans(SmartClaimPlugin plugin, Player p, ClaimManager.Claim claim) {
        Inventory inv = Bukkit.createInventory(null, 54, ChatColor.DARK_GRAY + "Bans: " + ChatColor.YELLOW + claim.name);
        addTopBar(inv, claim, 3);

        if (claim.banned.isEmpty()) {
            inv.setItem(22, createItem(Material.GRAY_DYE, ChatColor.GRAY + "No Banned Players",
                    List.of(ChatColor.DARK_GRAY + "Use /claim ban <player> to ban someone.")));
        } else {
            int slot = 10;
            for (UUID bid : claim.banned) {
                if (slot >= 44) break;
                if ((slot + 1) % 9 == 0) slot += 2;
                String name = plugin.getClaimManager().ownerName(bid);
                inv.setItem(slot++, createSkull(bid, ChatColor.RED + name,
                        List.of(ChatColor.GRAY + "Status: Banned", ChatColor.DARK_GRAY + "Use /claim unban " + name + " to unban")));
            }
        }

        inv.setItem(49, createItem(Material.BARRIER, ChatColor.RED + "Close", List.of(ChatColor.GRAY + "Click to close menu")));
        p.openInventory(inv);
    }

    // ---- PAGE 4: CLAIM LIST ----
    public static void openList(SmartClaimPlugin plugin, Player p, ClaimManager.Claim current) {
        Inventory inv = Bukkit.createInventory(null, 54, ChatColor.DARK_GRAY + "My Claims");
        addTopBar(inv, current, 6);

        int slot = 10;
        for (ClaimManager.Claim c : plugin.getClaimManager().getClaimsByOwner(p.getUniqueId())) {
            if (slot >= 44) break;
            if ((slot + 1) % 9 == 0) slot += 2;
            inv.setItem(slot++, createItem(
                    Material.GRASS_BLOCK,
                    ChatColor.YELLOW + c.name,
                    List.of(
                            ChatColor.GRAY + "Size: " + ChatColor.AQUA + c.area() + " blocks",
                            ChatColor.GRAY + "Members: " + ChatColor.WHITE + c.trusted.size(),
                            ChatColor.GRAY + "Bans: " + ChatColor.RED + c.banned.size(),
                            ChatColor.DARK_GRAY + "Use /claim tp " + c.name + " to teleport"
                    )
            ));
        }

        inv.setItem(49, createItem(Material.BARRIER, ChatColor.RED + "Close", List.of(ChatColor.GRAY + "Click to close menu")));
        p.openInventory(inv);
    }

    // ---- TOP NAVIGATION BAR (SimpleClaimSystem Style) ----
    private static void addTopBar(Inventory inv, ClaimManager.Claim claim, int activeTab) {
        ItemStack border = createItem(Material.WHITE_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 9; i++) inv.setItem(i, border);
        for (int i = 45; i < 54; i++) inv.setItem(i, border);

        inv.setItem(1, createItem(Material.COMPARATOR,
                (activeTab == 1 ? ChatColor.GREEN + "► " : ChatColor.YELLOW) + "Settings",
                List.of(ChatColor.GRAY + "Manage claim permissions & flags")));
        inv.setItem(2, createItem(Material.PLAYER_HEAD,
                (activeTab == 2 ? ChatColor.GREEN + "► " : ChatColor.YELLOW) + "Members (" + claim.trusted.size() + ")",
                List.of(ChatColor.GRAY + "View trusted players")));
        inv.setItem(3, createItem(Material.IRON_BARS,
                (activeTab == 3 ? ChatColor.GREEN + "► " : ChatColor.YELLOW) + "Bans (" + claim.banned.size() + ")",
                List.of(ChatColor.GRAY + "View banned players")));
        inv.setItem(4, createItem(Material.ENDER_PEARL,
                ChatColor.AQUA + "Teleport to Claim",
                List.of(ChatColor.GRAY + "Click to teleport to " + claim.name)));
        inv.setItem(5, createItem(Material.TNT,
                ChatColor.RED + "Unclaim (" + claim.name + ")",
                List.of(ChatColor.GRAY + "Click to request unclaim", ChatColor.DARK_GRAY + "Requires /claimconfirm")));
        inv.setItem(6, createItem(Material.BOOK,
                (activeTab == 6 ? ChatColor.GREEN + "► " : ChatColor.YELLOW) + "My Claims List",
                List.of(ChatColor.GRAY + "View all your claims")));
        inv.setItem(7, createItem(Material.EMERALD,
                ChatColor.GREEN + "Claim Shop",
                List.of(ChatColor.GRAY + "Buy blocks or view playtime")));
    }

    private static void setFlag(Inventory inv, int slot, ClaimManager.Claim claim, String key, String displayName, Material mat) {
        boolean enabled = claim.settings.getOrDefault(key, false);
        String status = enabled ? ChatColor.GREEN + "ENABLED ✔" : ChatColor.RED + "DISABLED ✖";
        ItemStack item = createItem(
                mat,
                ChatColor.YELLOW + displayName,
                List.of(
                        ChatColor.GRAY + "Flag: " + key,
                        ChatColor.GRAY + "Status: " + status,
                        ChatColor.DARK_GRAY + "Click to toggle"
                )
        );
        inv.setItem(slot, item);
    }

    private static ItemStack createSkull(UUID uuid, String name, List<String> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid));
            meta.setDisplayName(name);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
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
