package com.minxsmp.smartclaimgui;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class SmartClaimPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private ClaimManager claimManager;
    private Economy economy = null;
    private final Map<UUID, String> lastClaimName = new HashMap<>();
    private final Map<UUID, BossBar> playerBars = new HashMap<>();
    private final Map<UUID, ClaimManager.Claim> editingClaim = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();
        this.claimManager = new ClaimManager(this);
        getServer().getPluginManager().registerEvents(this, this);

        PluginCommand claimCmd = getCommand("claim");
        if (claimCmd != null) {
            claimCmd.setExecutor(this);
            claimCmd.setTabCompleter(this);
        }
        getLogger().info("SmartClaimGUI v2.0.0 enabled!");
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            economy = rsp.getProvider();
        }
    }

    public Economy getEconomy() {
        return economy;
    }

    @Override
    public void onDisable() {
        for (BossBar bar : playerBars.values()) bar.removeAll();
        playerBars.clear();
        if (claimManager != null) claimManager.saveData();
    }

    public ClaimManager getClaimManager() {
        return claimManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        if (args.length == 0) {
            String res = claimManager.createInstant100BlockClaim(p.getUniqueId(), p.getLocation(), null);
            if (res.startsWith("CREATED:")) {
                String name = res.substring(8);
                p.sendMessage(ChatColor.GREEN + "Claimed 10x10 (100 blocks) as " + ChatColor.YELLOW + name + ChatColor.GREEN + "!");
                ClaimManager.Claim c = claimManager.getClaimByName(p.getUniqueId(), name);
                if (c != null) showCorners(p, c, Material.GLOWSTONE);
            } else {
                p.sendMessage(ChatColor.RED + res);
            }
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "settings" -> {
                ClaimManager.Claim target = (args.length >= 2)
                        ? claimManager.getClaimByName(p.getUniqueId(), args[1])
                        : claimManager.getClaimAt(p.getLocation());
                if (target == null) {
                    p.sendMessage(ChatColor.RED + "Stand inside your claim or use /claim settings <name>.");
                    return true;
                }
                if (!target.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin")) {
                    p.sendMessage(ChatColor.RED + "You don't own this claim!");
                    return true;
                }
                editingClaim.put(p.getUniqueId(), target);
                SettingsGUI.open(this, p, target);
            }
            case "rename" -> {
                if (args.length < 3) {
                    p.sendMessage(ChatColor.YELLOW + "Usage: /claim rename <oldName> <newName>");
                    return true;
                }
                String res = claimManager.renameClaim(p.getUniqueId(), args[1], args[2]);
                if (res.startsWith("RENAMED:")) {
                    p.sendMessage(ChatColor.GREEN + "Claim renamed to " + ChatColor.YELLOW + res.substring(8) + ChatColor.GREEN + "!");
                } else {
                    p.sendMessage(ChatColor.RED + res);
                }
            }
            case "info" -> {
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null) {
                    p.sendMessage(ChatColor.GRAY + "This area is not claimed.");
                } else {
                    p.sendMessage(ChatColor.GOLD + "--- Claim Info ---");
                    p.sendMessage(ChatColor.YELLOW + "Name: " + ChatColor.WHITE + c.name);
                    p.sendMessage(ChatColor.YELLOW + "Owner: " + ChatColor.GREEN + claimManager.ownerName(c.owner));
                    p.sendMessage(ChatColor.YELLOW + "Size: " + ChatColor.AQUA + c.area() + " blocks");
                }
            }
            case "list" -> {
                List<ClaimManager.Claim> list = claimManager.getClaimsByOwner(p.getUniqueId());
                if (list.isEmpty()) {
                    p.sendMessage(ChatColor.GRAY + "You don't have any claims yet.");
                } else {
                    p.sendMessage(ChatColor.GOLD + "Your Claims (" + list.size() + "):");
                    for (ClaimManager.Claim c : list) {
                        p.sendMessage(ChatColor.YELLOW + "- " + c.name + ChatColor.GRAY + " (" + c.area() + " blocks)");
                    }
                }
            }
            case "trust" -> {
                if (args.length < 2) {
                    p.sendMessage(ChatColor.YELLOW + "Usage: /claim trust <player>");
                    return true;
                }
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null || !c.owner.equals(p.getUniqueId())) {
                    p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                c.trusted.add(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.GREEN + "Trusted " + args[1] + " in " + c.name + ".");
            }
            case "untrust" -> {
                if (args.length < 2) {
                    p.sendMessage(ChatColor.YELLOW + "Usage: /claim untrust <player>");
                    return true;
                }
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null || !c.owner.equals(p.getUniqueId())) {
                    p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                c.trusted.remove(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.YELLOW + "Untrusted " + args[1] + " from " + c.name + ".");
            }
            case "settp" -> {
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null || !c.owner.equals(p.getUniqueId())) {
                    p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                    return true;
                }
                c.tpLocation = p.getLocation();
                claimManager.saveData();
                p.sendMessage(ChatColor.GREEN + "Claim teleport point updated for " + c.name + "!");
            }
            default -> {
                p.sendMessage(ChatColor.GOLD + "SmartClaimGUI Commands:");
                p.sendMessage(ChatColor.YELLOW + "/claim" + ChatColor.GRAY + " - Instant 10x10 (100 blocks) claim");
                p.sendMessage(ChatColor.YELLOW + "/claim settings [name]" + ChatColor.GRAY + " - Open settings GUI");
                p.sendMessage(ChatColor.YELLOW + "/claim rename <old> <new>" + ChatColor.GRAY + " - Rename a claim");
                p.sendMessage(ChatColor.YELLOW + "/claim info" + ChatColor.GRAY + " - View claim info");
                p.sendMessage(ChatColor.YELLOW + "/claim list" + ChatColor.GRAY + " - List your claims");
                p.sendMessage(ChatColor.YELLOW + "/claim trust/untrust <player>" + ChatColor.GRAY + " - Manage trust");
                p.sendMessage(ChatColor.YELLOW + "/claim settp" + ChatColor.GRAY + " - Set claim teleport");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (!(sender instanceof Player p)) return List.of();
        if (args.length == 1) {
            List<String> subs = List.of("settings", "rename", "info", "list", "trust", "untrust", "settp", "help");
            String start = args[0].toLowerCase();
            return subs.stream().filter(s -> s.startsWith(start)).toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("settings") || args[0].equalsIgnoreCase("rename"))) {
            String start = args[1].toLowerCase();
            return claimManager.getClaimsByOwner(p.getUniqueId()).stream()
                    .map(c -> c.name)
                    .filter(n -> n.toLowerCase().startsWith(start))
                    .toList();
        }
        return List.of();
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;

        Player p = e.getPlayer();
        Material item = p.getInventory().getItemInMainHand().getType();
        Location loc = e.getClickedBlock().getLocation();

        // 1. STICK INSPECTION TOOL
        if (item == Material.STICK) {
            e.setCancelled(true);
            ClaimManager.Claim c = claimManager.getClaimAt(loc);
            if (c == null) {
                p.sendMessage(ChatColor.GRAY + "This block is not claimed.");
            } else {
                p.sendMessage(ChatColor.YELLOW + "Claim: " + ChatColor.WHITE + c.name
                        + ChatColor.GRAY + " | Owner: " + ChatColor.GREEN + claimManager.ownerName(c.owner)
                        + ChatColor.GRAY + " | Size: " + ChatColor.AQUA + c.area() + " blocks");
                showCorners(p, c, Material.GLOWSTONE);
            }
            return;
        }

        // 2. GOLDEN SHOVEL CLAIM / RESIZE TOOL
        if (item == Material.GOLDEN_SHOVEL) {
            e.setCancelled(true);
            UUID id = p.getUniqueId();

            ClaimManager.Claim resizing = claimManager.getResizingClaim(id);
            if (resizing != null) {
                String res = claimManager.resizeClaimTo(id, resizing, claimManager.getResizeAnchor(id), loc);
                if (res.startsWith("RESIZED:")) {
                    p.sendMessage(ChatColor.GREEN + "Claim " + resizing.name + " resized to " + resizing.area() + " blocks!");
                    showCorners(p, resizing, Material.GLOWSTONE);
                } else {
                    p.sendMessage(ChatColor.RED + res);
                }
                return;
            }

            ClaimManager.Claim existing = claimManager.getClaimAt(loc);
            if (existing != null && existing.owner.equals(id) && existing.isCorner(loc.getBlockX(), loc.getBlockZ())) {
                int oppX = (loc.getBlockX() == existing.minX) ? existing.maxX : existing.minX;
                int oppZ = (loc.getBlockZ() == existing.minZ) ? existing.maxZ : existing.minZ;
                Location anchor = new Location(loc.getWorld(), oppX, loc.getY(), oppZ);
                claimManager.startResize(id, existing, anchor);
                p.sendBlockChange(loc, Material.DIAMOND_BLOCK.createBlockData());
                p.sendMessage(ChatColor.AQUA + "Resizing " + existing.name + "! Right-click the new corner position.");
                return;
            }

            if (claimManager.getPos1(id) == null) {
                claimManager.setPos1(id, loc);
                p.sendBlockChange(loc, Material.DIAMOND_BLOCK.createBlockData());
                p.sendMessage(ChatColor.AQUA + "Corner 1 selected! Right-click Corner 2 to create claim.");
            } else {
                claimManager.setPos2(id, loc);
                String res = claimManager.createFromCorners(id, null);
                if (res.startsWith("CREATED:")) {
                    String name = res.substring(8);
                    p.sendMessage(ChatColor.GREEN + "Created claim " + ChatColor.YELLOW + name + ChatColor.GREEN + "!");
                    ClaimManager.Claim c = claimManager.getClaimByName(id, name);
                    if (c != null) showCorners(p, c, Material.GLOWSTONE);
                } else {
                    p.sendMessage(ChatColor.RED + res);
                }
            }
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String title = ChatColor.stripColor(e.getView().getTitle());

        if (title.contains("Claim Shop") || title.contains("Playtime") || title.startsWith("Settings: ")) {
            e.setCancelled(true);

            if (!title.startsWith("Settings: ")) return;

            ClaimManager.Claim c = editingClaim.get(p.getUniqueId());
            if (c == null || e.getCurrentItem() == null || e.getCurrentItem().getItemMeta() == null) return;

            if (e.getSlot() == 31) {
                p.closeInventory();
                return;
            }

            List<String> lore = e.getCurrentItem().getItemMeta().getLore();
            if (lore == null || lore.isEmpty()) return;
            String firstLine = ChatColor.stripColor(lore.get(0));
            if (firstLine.startsWith("Flag: ")) {
                String key = firstLine.replace("Flag: ", "").trim();
                boolean current = c.settings.getOrDefault(key, false);
                c.settings.put(key, !current);
                claimManager.saveData();
                SettingsGUI.open(this, p, c);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        String title = ChatColor.stripColor(e.getView().getTitle());
        if (title.contains("Claim Shop") || title.contains("Playtime") || title.startsWith("Settings: ")) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (e.getTo() == null) return;
        if (e.getFrom().getBlockX() == e.getTo().getBlockX() && e.getFrom().getBlockZ() == e.getTo().getBlockZ()) return;

        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        ClaimManager.Claim c = claimManager.getClaimAt(e.getTo());
        String currentName = (c != null) ? c.name : "";
        String prevName = lastClaimName.getOrDefault(id, "");

        if (!currentName.equals(prevName)) {
            lastClaimName.put(id, currentName);
            BossBar bar = playerBars.get(id);

            if (c != null) {
                String owner = claimManager.ownerName(c.owner);
                String barText = ChatColor.translateAlternateColorCodes('&',
                        getConfig().getString("visuals.bossbar-text", "&e{claim} &7| &fOwner: &a{owner} &7| &b{area} Blocks")
                                .replace("{claim}", c.name)
                                .replace("{owner}", owner)
                                .replace("{area}", String.valueOf(c.area())));

                if (bar == null) {
                    bar = Bukkit.createBossBar(barText, BarColor.YELLOW, BarStyle.SOLID);
                    bar.addPlayer(p);
                    playerBars.put(id, bar);
                } else {
                    bar.setTitle(barText);
                    bar.setVisible(true);
                }

                String t = ChatColor.translateAlternateColorCodes('&',
                        getConfig().getString("visuals.enter-title", "&e&l{claim}").replace("{claim}", c.name));
                String sub = ChatColor.translateAlternateColorCodes('&',
                        getConfig().getString("visuals.enter-subtitle", "&fOwner: &a{owner} &7| &b{area} Blocks")
                                .replace("{owner}", owner)
                                .replace("{area}", String.valueOf(c.area())));
                p.sendTitle(t, sub, 5, 35, 10);

                String soundName = getConfig().getString("visuals.enter-sound", "ENTITY_EXPERIENCE_ORB_PICKUP");
                try {
                    p.playSound(p.getLocation(), Sound.valueOf(soundName), 0.8f, 1.0f);
                } catch (Exception ignored) {}
            } else if (bar != null) {
                bar.setVisible(false);
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        lastClaimName.remove(id);
        editingClaim.remove(id);
        BossBar bar = playerBars.remove(id);
        if (bar != null) bar.removeAll();
    }

    private void showCorners(Player p, ClaimManager.Claim c, Material mat) {
        World w = Bukkit.getWorld(c.world);
        if (w == null) return;
        int[][] corners = {
                {c.minX, c.minZ}, {c.minX, c.maxZ},
                {c.maxX, c.minZ}, {c.maxX, c.maxZ}
        };
        for (int[] pt : corners) {
            int y = w.getHighestBlockYAt(pt[0], pt[1]);
            p.sendBlockChange(new Location(w, pt[0], y, pt[1]), mat.createBlockData());
        }
    }
}
