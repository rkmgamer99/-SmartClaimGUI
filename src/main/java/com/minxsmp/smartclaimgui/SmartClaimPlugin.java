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
    private PlaytimeManager playtimeManager;
    private TeleportManager teleportManager;
    private Economy economy = null;

    private final Map<UUID, String> lastClaimName = new HashMap<>();
    private final Map<UUID, BossBar> playerBars = new HashMap<>();
    private final Map<UUID, ClaimManager.Claim> editingClaim = new HashMap<>();
    private final Map<UUID, Set<Location>> shownFakeBlocks = new HashMap<>();
    private final Map<UUID, String> pendingUnclaim = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();
        this.claimManager = new ClaimManager(this);
        this.playtimeManager = new PlaytimeManager(this);
        this.teleportManager = new TeleportManager(this);

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(new ClaimProtectionListener(this), this);

        for (String cmdName : List.of("claim", "unclaim", "claimconfirm", "deleteclaim", "trust", "untrust", "containertrust", "claimban", "acb", "playtime")) {
            PluginCommand cmd = getCommand(cmdName);
            if (cmd != null) {
                cmd.setExecutor(this);
                cmd.setTabCompleter(this);
            }
        }

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new SmartClaimExpansion(this).register();
            getLogger().info("SmartClaimGUI PlaceholderAPI expansion registered for TAB!");
        }

        getLogger().info("SmartClaimGUI v2.5.0 enabled!");
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) economy = rsp.getProvider();
    }

    public Economy getEconomy() {
        return economy;
    }

    public PlaytimeManager getPlaytimeManager() {
        return playtimeManager;
    }

    public TeleportManager getTeleportManager() {
        return teleportManager;
    }

    @Override
    public void onDisable() {
        for (BossBar bar : playerBars.values()) bar.removeAll();
        playerBars.clear();
        if (playtimeManager != null) playtimeManager.saveData();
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

        String usedLabel = label.toLowerCase();

        // Global Playtime commands (accessible anywhere on the server)
        if (usedLabel.equals("playtime") || usedLabel.equals("playtimerewards") || usedLabel.equals("ptrewards")) {
            playtimeManager.openGUI(p, 0);
            return true;
        }

        if (usedLabel.equals("acb")) {
            if (!p.hasPermission("smartclaim.admin")) {
                p.sendMessage(ChatColor.RED + "You don't have permission!");
                return true;
            }
            if (args.length < 2) {
                p.sendMessage(ChatColor.YELLOW + "Usage: /acb <player> <amount>");
                return true;
            }
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
            try {
                int amount = Integer.parseInt(args[1]);
                claimManager.addClaimBlocks(target.getUniqueId(), amount);
                p.sendMessage(ChatColor.GREEN + "Added " + amount + " claim blocks to " + args[0] + ".");
            } catch (NumberFormatException ex) {
                p.sendMessage(ChatColor.RED + "Invalid number!");
            }
            return true;
        }

        if (usedLabel.equals("claimconfirm")) {
            confirmUnclaim(p);
            return true;
        }

        if (usedLabel.equals("unclaim") || usedLabel.equals("abandonclaim") || usedLabel.equals("deleteclaim")) {
            String nameArg = (args.length >= 1) ? args[0] : null;
            requestUnclaim(p, nameArg);
            return true;
        }

        if (usedLabel.equals("trust") || usedLabel.equals("untrust") || usedLabel.equals("claimban") || usedLabel.equals("containertrust") || usedLabel.equals("ctrust")) {
            if (args.length < 1) {
                p.sendMessage(ChatColor.YELLOW + "Usage: /" + usedLabel + " <player>");
                return true;
            }
            ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
            if (c == null || (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin"))) {
                p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                return true;
            }
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
            if (usedLabel.equals("trust") || usedLabel.equals("containertrust") || usedLabel.equals("ctrust")) {
                c.trusted.add(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.GREEN + "Trusted " + args[0] + " in " + c.name + ".");
            } else if (usedLabel.equals("untrust")) {
                c.trusted.remove(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.YELLOW + "Untrusted " + args[0] + " from " + c.name + ".");
            } else {
                if (target.getUniqueId().equals(c.owner)) {
                    p.sendMessage(ChatColor.RED + "You cannot ban the owner!");
                    return true;
                }
                c.banned.add(target.getUniqueId());
                c.trusted.remove(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.RED + "Banned " + args[0] + " from " + c.name + ".");
            }
            return true;
        }

        if (args.length == 0) {
            String res = claimManager.createInstant100BlockClaim(p.getUniqueId(), p.getLocation(), null);
            if (res.startsWith("CREATED:")) {
                String name = res.substring(8);
                clearFakeBlocks(p);
                p.sendMessage(ChatColor.GREEN + "Claimed 10x10 (100 blocks) as " + ChatColor.YELLOW + name + ChatColor.GREEN + "!");
                ClaimManager.Claim c = claimManager.getClaimByName(p.getUniqueId(), name);
                if (c != null) showClaimBorder(p, c, p.getLocation().getBlockY(), false);
            } else if (res.startsWith("OVERLAP:")) {
                String conflictName = res.substring(8);
                ClaimManager.Claim overlap = claimManager.getAnyClaimByName(conflictName);
                p.sendMessage(ChatColor.RED + "This area overlaps with claim " + ChatColor.YELLOW + conflictName + ChatColor.RED + "!");
                p.sendMessage(ChatColor.GRAY + "Showing conflict border (Redstone corners, Netherite edges). Right-click with a Stick to clear.");
                if (overlap != null) showClaimBorder(p, overlap, p.getLocation().getBlockY(), true);
            } else {
                p.sendMessage(ChatColor.RED + res);
            }
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "shop" -> ClaimShopGUI.open(this, p);

            case "settings", "setting", "flags" -> {
                ClaimManager.Claim target = claimManager.getClaimAt(p.getLocation());
                if (target == null) {
                    p.sendMessage(ChatColor.RED + "You must stand inside your own claim to open Settings!");
                    return true;
                }
                if (!target.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin")) {
                    p.sendMessage(ChatColor.RED + "Only the claim owner can open settings for this claim!");
                    return true;
                }
                editingClaim.put(p.getUniqueId(), target);
                SettingsGUI.openSettings(this, p, target);
            }

            case "tp", "teleport", "home", "spawn" -> {
                if (args.length < 2) {
                    List<ClaimManager.Claim> owned = claimManager.getClaimsByOwner(p.getUniqueId());
                    if (owned.isEmpty()) {
                        p.sendMessage(ChatColor.RED + "You don't have any claims yet!");
                        return true;
                    }
                    ClaimManager.Claim c = owned.get(0);
                    teleportManager.startTeleport(p, c.tpLocation);
                    return true;
                }
                ClaimManager.Claim c = claimManager.getClaimByName(p.getUniqueId(), args[1]);
                if (c == null) c = claimManager.getAnyClaimByName(args[1]);
                if (c == null) {
                    p.sendMessage(ChatColor.RED + "Claim '" + args[1] + "' not found!");
                    return true;
                }
                if (!c.owner.equals(p.getUniqueId()) && !c.trusted.contains(p.getUniqueId()) && !p.hasPermission("smartclaim.admin")) {
                    p.sendMessage(ChatColor.RED + "You don't have permission to teleport to this claim!");
                    return true;
                }
                teleportManager.startTeleport(p, c.tpLocation);
            }

            case "setspawn", "sethome" -> {
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null || (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin"))) {
                    p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                    return true;
                }
                c.tpLocation = p.getLocation();
                claimManager.saveData();
                p.sendMessage(ChatColor.GREEN + "Claim spawn/home teleport point updated for " + ChatColor.YELLOW + c.name + ChatColor.GREEN + "!");
            }

            case "rename", "setname" -> {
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

            case "members", "trusted" -> {
                ClaimManager.Claim c = (args.length >= 2)
                        ? claimManager.getClaimByName(p.getUniqueId(), args[1])
                        : claimManager.getClaimAt(p.getLocation());
                if (c == null) {
                    p.sendMessage(ChatColor.RED + "Stand inside a claim or use /claim members <name>.");
                    return true;
                }
                p.sendMessage(ChatColor.GOLD + "--- Members of " + c.name + " ---");
                p.sendMessage(ChatColor.YELLOW + "Owner: " + ChatColor.GREEN + claimManager.ownerName(c.owner));
                if (c.trusted.isEmpty()) {
                    p.sendMessage(ChatColor.GRAY + "Trusted Members: None");
                } else {
                    List<String> names = c.trusted.stream().map(claimManager::ownerName).toList();
                    p.sendMessage(ChatColor.YELLOW + "Trusted (" + names.size() + "): " + ChatColor.WHITE + String.join(", ", names));
                }
            }

            case "trust" -> {
                if (args.length < 2) {
                    p.sendMessage(ChatColor.YELLOW + "Usage: /claim trust <player>");
                    return true;
                }
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null || (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin"))) {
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
                if (c == null || (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin"))) {
                    p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                c.trusted.remove(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.YELLOW + "Untrusted " + args[1] + " from " + c.name + ".");
            }

            case "ban" -> {
                if (args.length < 2) {
                    p.sendMessage(ChatColor.YELLOW + "Usage: /claim ban <player>");
                    return true;
                }
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null || (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin"))) {
                    p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                if (target.getUniqueId().equals(c.owner)) {
                    p.sendMessage(ChatColor.RED + "You cannot ban the owner!");
                    return true;
                }
                c.banned.add(target.getUniqueId());
                c.trusted.remove(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.RED + "Banned " + args[1] + " from " + c.name + ".");
            }

            case "unban" -> {
                if (args.length < 2) {
                    p.sendMessage(ChatColor.YELLOW + "Usage: /claim unban <player>");
                    return true;
                }
                ClaimManager.Claim c = claimManager.getClaimAt(p.getLocation());
                if (c == null || (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin"))) {
                    p.sendMessage(ChatColor.RED + "Stand inside your own claim.");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                c.banned.remove(target.getUniqueId());
                claimManager.saveData();
                p.sendMessage(ChatColor.GREEN + "Unbanned " + args[1] + " from " + c.name + ".");
            }

            case "unclaim", "abandon", "delete" -> {
                String nameArg = (args.length >= 2) ? args[1] : null;
                requestUnclaim(p, nameArg);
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
                    p.sendMessage(ChatColor.YELLOW + "Members: " + ChatColor.WHITE + c.trusted.size());
                }
            }

            case "list" -> {
                List<ClaimManager.Claim> list = claimManager.getClaimsByOwner(p.getUniqueId());
                if (list.isEmpty()) {
                    p.sendMessage(ChatColor.GRAY + "You don't have any claims yet.");
                } else {
                    p.sendMessage(ChatColor.GOLD + "Your Claims (" + list.size() + ") | Blocks Left: " + ChatColor.AQUA + claimManager.getRemainingBlocks(p.getUniqueId()));
                    for (ClaimManager.Claim c : list) {
                        p.sendMessage(ChatColor.YELLOW + "- " + c.name + ChatColor.GRAY + " (" + c.area() + " blocks)");
                    }
                }
            }

            case "blocks" -> {
                p.sendMessage(ChatColor.GOLD + "--- Claim Blocks ---");
                p.sendMessage(ChatColor.YELLOW + "Total: " + ChatColor.WHITE + claimManager.getClaimBlocks(p.getUniqueId()));
                p.sendMessage(ChatColor.YELLOW + "Used: " + ChatColor.RED + claimManager.getUsedBlocks(p.getUniqueId()));
                p.sendMessage(ChatColor.YELLOW + "Remaining: " + ChatColor.GREEN + claimManager.getRemainingBlocks(p.getUniqueId()));
            }

            default -> {
                p.sendMessage(ChatColor.GOLD + "=== SmartClaimGUI Commands ===");
                p.sendMessage(ChatColor.YELLOW + "/claim" + ChatColor.GRAY + " - Instant 10x10 (100 blocks) claim");
                p.sendMessage(ChatColor.YELLOW + "/claim shop" + ChatColor.GRAY + " - Open Claim Block Shop");
                p.sendMessage(ChatColor.YELLOW + "/claim settings" + ChatColor.GRAY + " - Open Settings GUI (Inside own claim)");
                p.sendMessage(ChatColor.YELLOW + "/claim tp | home | spawn [name]" + ChatColor.GRAY + " - 5s Countdown teleport");
                p.sendMessage(ChatColor.YELLOW + "/claim setspawn | sethome" + ChatColor.GRAY + " - Set claim spawn/home point");
                p.sendMessage(ChatColor.YELLOW + "/claim rename <old> <new>" + ChatColor.GRAY + " - Rename a claim");
                p.sendMessage(ChatColor.YELLOW + "/claim members [name]" + ChatColor.GRAY + " - Show trusted members");
                p.sendMessage(ChatColor.YELLOW + "/claim trust/untrust <player>" + ChatColor.GRAY + " - Manage members");
                p.sendMessage(ChatColor.YELLOW + "/claim ban/unban <player>" + ChatColor.GRAY + " - Ban/unban players");
                p.sendMessage(ChatColor.YELLOW + "/unclaim [name]" + ChatColor.GRAY + " - Request unclaim (use /claimconfirm)");
                p.sendMessage(ChatColor.YELLOW + "/playtime" + ChatColor.GRAY + " - Open Playtime Rewards GUI");
                p.sendMessage(ChatColor.YELLOW + "/claim info | list | blocks" + ChatColor.GRAY + " - View claim stats");
            }
        }
        return true;
    }

    private void requestUnclaim(Player p, String nameArg) {
        ClaimManager.Claim c = (nameArg != null)
                ? claimManager.getClaimByName(p.getUniqueId(), nameArg)
                : claimManager.getClaimAt(p.getLocation());

        if (c == null) {
            if (nameArg == null) {
                p.sendMessage(ChatColor.RED + "You are not standing inside your claim! Use /unclaim <name>.");
            } else {
                p.sendMessage(ChatColor.RED + "Claim '" + nameArg + "' not found!");
            }
            return;
        }
        if (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin")) {
            p.sendMessage(ChatColor.RED + "You don't own this claim!");
            return;
        }

        pendingUnclaim.put(p.getUniqueId(), c.name);
        p.sendMessage(ChatColor.YELLOW + "Are you sure you want to delete claim " + ChatColor.WHITE + c.name + ChatColor.YELLOW + "?");
        p.sendMessage(ChatColor.RED + "Type " + ChatColor.GOLD + "/claimconfirm" + ChatColor.RED + " to permanently unclaim it!");
    }

    private void confirmUnclaim(Player p) {
        String claimName = pendingUnclaim.remove(p.getUniqueId());
        if (claimName == null) {
            p.sendMessage(ChatColor.RED + "You have no pending unclaim request!");
            return;
        }
        ClaimManager.Claim c = claimManager.getClaimByName(p.getUniqueId(), claimName);
        if (c == null) c = claimManager.getAnyClaimByName(claimName);
        if (c == null) {
            p.sendMessage(ChatColor.RED + "Claim '" + claimName + "' no longer exists.");
            return;
        }
        if (!c.owner.equals(p.getUniqueId()) && !p.hasPermission("smartclaim.admin")) {
            p.sendMessage(ChatColor.RED + "You don't own this claim!");
            return;
        }
        claimManager.deleteClaim(c);
        clearFakeBlocks(p);
        p.sendMessage(ChatColor.GREEN + "Confirmed! Deleted claim " + ChatColor.YELLOW + c.name + ChatColor.GREEN + ".");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (!(sender instanceof Player p)) return List.of();
        String usedAlias = alias.toLowerCase();

        if (usedAlias.equals("claimconfirm") || usedAlias.equals("playtime") || usedAlias.equals("playtimerewards") || usedAlias.equals("ptrewards")) {
            return List.of();
        }

        if (usedAlias.equals("unclaim") || usedAlias.equals("abandonclaim")) {
            if (args.length == 1) {
                String start = args[0].toLowerCase();
                return claimManager.getClaimsByOwner(p.getUniqueId()).stream()
                        .map(c -> c.name)
                        .filter(n -> n.toLowerCase().startsWith(start))
                        .toList();
            }
            return List.of();
        }

        if (args.length == 1) {
            List<String> subs = List.of(
                    "shop", "settings", "setting", "flags",
                    "tp", "home", "spawn", "setspawn", "sethome",
                    "rename", "members", "trust", "untrust",
                    "ban", "unban", "unclaim",
                    "info", "list", "blocks", "help"
            );
            String start = args[0].toLowerCase();
            return subs.stream().filter(s -> s.startsWith(start)).toList();
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            String start = args[1].toLowerCase();
            if (List.of("tp", "home", "spawn", "rename", "members", "unclaim", "abandon", "delete").contains(sub)) {
                return claimManager.getClaimsByOwner(p.getUniqueId()).stream()
                        .map(c -> c.name)
                        .filter(n -> n.toLowerCase().startsWith(start))
                        .toList();
            }
            if (List.of("trust", "untrust", "ban", "unban").contains(sub)) {
                return Bukkit.getOnlinePlayers().stream()
                        .map(Player::getName)
                        .filter(n -> n.toLowerCase().startsWith(start))
                        .toList();
            }
        }
        return List.of();
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;

        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        Material item = p.getInventory().getItemInMainHand().getType();
        Location loc = e.getClickedBlock().getLocation();

        if (item == Material.STICK) {
            e.setCancelled(true);

            if (claimManager.getPos1(id) != null || claimManager.getResizingClaim(id) != null) {
                claimManager.clearSelection(id);
                clearFakeBlocks(p);
                p.sendMessage(ChatColor.YELLOW + "Selection cancelled! Fake blocks cleared.");
                return;
            }

            if (shownFakeBlocks.containsKey(id) && !shownFakeBlocks.get(id).isEmpty()) {
                clearFakeBlocks(p);
                p.sendMessage(ChatColor.GRAY + "Claim border preview cleared.");
                return;
            }

            ClaimManager.Claim c = claimManager.getClaimAt(loc);
            if (c == null) {
                p.sendMessage(ChatColor.GRAY + "This block is not claimed.");
            } else {
                p.sendMessage(ChatColor.YELLOW + "Claim: " + ChatColor.WHITE + c.name
                        + ChatColor.GRAY + " | Owner: " + ChatColor.GREEN + claimManager.ownerName(c.owner)
                        + ChatColor.GRAY + " | Size: " + ChatColor.AQUA + c.area() + " blocks");
                showClaimBorder(p, c, loc.getBlockY(), false);
            }
            return;
        }

        if (item == Material.GOLDEN_SHOVEL) {
            e.setCancelled(true);

            ClaimManager.Claim resizing = claimManager.getResizingClaim(id);
            if (resizing != null) {
                String res = claimManager.resizeClaimTo(id, resizing, claimManager.getResizeAnchor(id), loc);
                clearFakeBlocks(p);
                if (res.startsWith("RESIZED:")) {
                    p.sendMessage(ChatColor.GREEN + "Claim " + resizing.name + " resized to " + resizing.area() + " blocks!");
                    showClaimBorder(p, resizing, loc.getBlockY(), false);
                } else if (res.startsWith("OVERLAP:")) {
                    String conflictName = res.substring(8);
                    ClaimManager.Claim overlap = claimManager.getAnyClaimByName(conflictName);
                    p.sendMessage(ChatColor.RED + "Resize overlaps with claim " + ChatColor.YELLOW + conflictName + ChatColor.RED + "!");
                    p.sendMessage(ChatColor.GRAY + "Showing conflict border (Redstone corners, Netherite edges). Right-click with a Stick to clear.");
                    if (overlap != null) showClaimBorder(p, overlap, loc.getBlockY(), true);
                } else {
                    p.sendMessage(ChatColor.RED + res);
                }
                return;
            }

            ClaimManager.Claim existing = claimManager.getClaimAt(loc);
            if (existing != null && existing.owner.equals(id) && existing.isCorner(loc.getBlockX(), loc.getBlockZ())) {
                clearFakeBlocks(p);
                int oppX = (loc.getBlockX() == existing.minX) ? existing.maxX : existing.minX;
                int oppZ = (loc.getBlockZ() == existing.minZ) ? existing.maxZ : existing.minZ;
                Location anchor = new Location(loc.getWorld(), oppX, loc.getY(), oppZ);
                claimManager.startResize(id, existing, anchor);
                sendFakeBlock(p, loc, Material.DIAMOND_BLOCK);
                p.sendMessage(ChatColor.AQUA + "Resizing " + existing.name + "! Right-click the new corner (or use a Stick to cancel).");
                return;
            }

            if (claimManager.getPos1(id) == null) {
                clearFakeBlocks(p);
                claimManager.setPos1(id, loc);
                sendFakeBlock(p, loc, Material.DIAMOND_BLOCK);
                p.sendMessage(ChatColor.AQUA + "Corner 1 selected! Right-click Corner 2 (or use a Stick to cancel).");
            } else {
                claimManager.setPos2(id, loc);
                String res = claimManager.createFromCorners(id, null);
                clearFakeBlocks(p);
                if (res.startsWith("CREATED:")) {
                    String name = res.substring(8);
                    p.sendMessage(ChatColor.GREEN + "Created claim " + ChatColor.YELLOW + name + ChatColor.GREEN + "!");
                    ClaimManager.Claim c = claimManager.getClaimByName(id, name);
                    if (c != null) showClaimBorder(p, c, loc.getBlockY(), false);
                } else if (res.startsWith("OVERLAP:")) {
                    String conflictName = res.substring(8);
                    ClaimManager.Claim overlap = claimManager.getAnyClaimByName(conflictName);
                    p.sendMessage(ChatColor.RED + "This area overlaps with claim " + ChatColor.YELLOW + conflictName + ChatColor.RED + "!");
                    p.sendMessage(ChatColor.GRAY + "Showing conflict border (Redstone corners, Netherite edges). Right-click with a Stick to clear.");
                    if (overlap != null) showClaimBorder(p, overlap, loc.getBlockY(), true);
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

        if (title.startsWith(PlaytimeManager.GUI_PREFIX)) {
            e.setCancelled(true);
            playtimeManager.handleClick(p, e.getRawSlot());
            return;
        }

        boolean isSmartGui = title.contains("Claim Shop")
                || title.startsWith("Settings: ") || title.startsWith("Members: ")
                || title.startsWith("Bans: ") || title.equals("My Claims");

        if (!isSmartGui) return;
        e.setCancelled(true);

        if (title.contains("Claim Shop")) return;

        ClaimManager.Claim c = editingClaim.get(p.getUniqueId());
        if (c == null || e.getCurrentItem() == null || e.getCurrentItem().getItemMeta() == null) return;

        int slot = e.getRawSlot();
        if (slot == 49) {
            p.closeInventory();
            return;
        }

        if (slot == 1) { SettingsGUI.openSettings(this, p, c); return; }
        if (slot == 2) { SettingsGUI.openMembers(this, p, c); return; }
        if (slot == 3) { SettingsGUI.openBans(this, p, c); return; }
        if (slot == 4) {
            p.closeInventory();
            teleportManager.startTeleport(p, c.tpLocation);
            return;
        }
        if (slot == 5) {
            p.closeInventory();
            requestUnclaim(p, c.name);
            return;
        }
        if (slot == 6) { SettingsGUI.openList(this, p, c); return; }
        if (slot == 7) { ClaimShopGUI.open(this, p); return; }

        if (title.startsWith("Settings: ") && slot == 35) {
            for (ClaimManager.Claim other : claimManager.getClaimsByOwner(p.getUniqueId())) {
                other.settings.putAll(c.settings);
            }
            claimManager.saveData();
            p.sendMessage(ChatColor.GREEN + "Applied these settings to all your claims!");
            return;
        }

        if (title.startsWith("Settings: ")) {
            List<String> lore = e.getCurrentItem().getItemMeta().getLore();
            if (lore == null || lore.isEmpty()) return;
            String firstLine = ChatColor.stripColor(lore.get(0));
            if (firstLine.startsWith("Flag: ")) {
                String key = firstLine.replace("Flag: ", "").trim();
                boolean current = c.settings.getOrDefault(key, false);
                c.settings.put(key, !current);
                claimManager.saveData();
                SettingsGUI.openSettings(this, p, c);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        String title = ChatColor.stripColor(e.getView().getTitle());
        if (title.contains("Claim Shop") || title.startsWith(PlaytimeManager.GUI_PREFIX)
                || title.startsWith("Settings: ") || title.startsWith("Members: ")
                || title.startsWith("Bans: ") || title.equals("My Claims")) {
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
        shownFakeBlocks.remove(id);
        pendingUnclaim.remove(id);
        if (teleportManager != null) teleportManager.cancelTeleport(e.getPlayer());
        BossBar bar = playerBars.remove(id);
        if (bar != null) bar.removeAll();
    }

    private void sendFakeBlock(Player p, Location loc, Material mat) {
        Location blockLoc = loc.getBlock().getLocation();
        p.sendBlockChange(blockLoc, mat.createBlockData());
        shownFakeBlocks.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>()).add(blockLoc);
    }

    private void clearFakeBlocks(Player p) {
        Set<Location> blocks = shownFakeBlocks.remove(p.getUniqueId());
        if (blocks == null) return;
        for (Location loc : blocks) {
            if (loc.getWorld() != null) {
                p.sendBlockChange(loc, loc.getBlock().getBlockData());
            }
        }
    }

    private void showClaimBorder(Player p, ClaimManager.Claim c, int baseY, boolean conflict) {
        World w = Bukkit.getWorld(c.world);
        if (w == null) return;

        Material cornerMat = conflict ? Material.REDSTONE_BLOCK : Material.GLOWSTONE;
        Material edgeMat = conflict ? Material.NETHERITE_BLOCK : Material.GOLD_BLOCK;

        int[][] corners = {
                {c.minX, c.minZ}, {c.minX, c.maxZ},
                {c.maxX, c.minZ}, {c.maxX, c.maxZ}
        };
        for (int[] pt : corners) {
            sendFakeBlock(p, findSurfaceBlock(w, pt[0], pt[1], baseY), cornerMat);
        }

        int step = Math.max(2, (Math.max(c.maxX - c.minX, c.maxZ - c.minZ) > 30) ? 4 : 2);
        for (int x = c.minX + 1; x < c.maxX; x += step) {
            sendFakeBlock(p, findSurfaceBlock(w, x, c.minZ, baseY), edgeMat);
            sendFakeBlock(p, findSurfaceBlock(w, x, c.maxZ, baseY), edgeMat);
        }
        for (int z = c.minZ + 1; z < c.maxZ; z += step) {
            sendFakeBlock(p, findSurfaceBlock(w, c.minX, z, baseY), edgeMat);
            sendFakeBlock(p, findSurfaceBlock(w, c.maxX, z, baseY), edgeMat);
        }
    }

    private Location findSurfaceBlock(World w, int x, int z, int refY) {
        int y = Math.min(w.getMaxHeight() - 1, Math.max(w.getMinHeight(), refY));
        while (y > w.getMinHeight() && w.getBlockAt(x, y, z).getType().isAir()) {
            y--;
        }
        while (y < w.getMaxHeight() - 1 && !w.getBlockAt(x, y + 1, z).getType().isAir()) {
            y++;
        }
        return new Location(w, x, y, z);
    }
}
