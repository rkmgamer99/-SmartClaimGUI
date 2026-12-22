package com.minxsmp.smartclaimgui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.*;

public class SmartClaimPlugin extends JavaPlugin implements Listener {

    private Economy economy;
    private ClaimManager claimManager;
    private PlaytimeManager playtimeManager;
    private TeleportManager teleportManager;
    private ClaimGUI claimGUI;
    private ClaimShopGUI claimShopGUI;

    private final Map<UUID, ClaimManager.Claim> lastClaim = new HashMap<>();
    private final Map<UUID, BossBar> bossBars = new HashMap<>();
    private final Map<UUID, BukkitTask> bossBarTasks = new HashMap<>();
    private final Map<UUID, ClaimManager.Claim> openGuiClaim = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();

        this.claimManager = new ClaimManager(this);
        this.playtimeManager = new PlaytimeManager(this);
        this.teleportManager = new TeleportManager(this);
        this.claimGUI = new ClaimGUI(this, claimManager);
        this.claimShopGUI = new ClaimShopGUI(this, claimManager);

        getServer().getPluginManager().registerEvents(this, this);

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new ClaimPlaceholder(this, claimManager, playtimeManager).register();
            getLogger().info("PlaceholderAPI hooked! Use %smartclaim_name%, %smartclaim_owner%, %smartclaim_blocks%, %smartclaim_playtime%");
        }
    }

    @Override
    public void onDisable() {
        bossBarTasks.values().forEach(BukkitTask::cancel);
        bossBarTasks.clear();
        bossBars.values().forEach(BossBar::removeAll);
        bossBars.clear();
        if (claimManager != null) claimManager.saveData();
        if (playtimeManager != null) playtimeManager.saveData();
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            this.economy = rsp.getProvider();
        }
    }

    public Economy getEconomy() {
        return economy;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase();

        if (name.equals("acb")) {
            if (!sender.hasPermission("smartclaim.admin") && !sender.isOp()) {
                sender.sendMessage("§cNo permission.");
                return true;
            }
            if (args.length < 2) {
                sender.sendMessage("§eUsage: /acb <player> <amount>");
                return true;
            }
            Player target = Bukkit.getPlayer(args[0]);
            if (target == null) {
                sender.sendMessage("§cPlayer not online.");
                return true;
            }
            try {
                int amt = Integer.parseInt(args[1]);
                claimManager.addClaimBlocks(target.getUniqueId(), amt);
                sender.sendMessage("§aAdded " + amt + " claim blocks to " + target.getName() + ".");
                target.sendMessage("§aYou received §b" + amt + " §aclaim blocks!");
            } catch (NumberFormatException e) {
                sender.sendMessage("§cEnter a valid number.");
            }
            return true;
        }

        if (!(sender instanceof Player player)) return true;

        if (name.equals("playtime")) {
            playtimeManager.openGUI(player, 0);
            return true;
        }

        if (name.equals("claim")) {
            if (args.length == 0) {
                ClaimManager.Claim here = claimManager.getClaimAt(player.getLocation());
                if (here != null) {
                    openGuiClaim.put(player.getUniqueId(), here);
                    claimGUI.openMain(player, here);
                    return true;
                }
                String res = claimManager.createFromCorners(player.getUniqueId(), null);
                if (res.startsWith("CREATED:")) {
                    player.sendMessage("§aClaim created: §e" + res.substring(8));
                } else {
                    player.sendMessage("§e" + res);
                    player.sendMessage("§7Commands: /claim <name> | /claim tp | /claim shop | /claim settings | /claim list");
                }
                return true;
            }

            String sub = args[0].toLowerCase();
            switch (sub) {
                case "shop" -> claimShopGUI.openShop(player);
                case "tp" -> {
                    ClaimManager.Claim target = null;
                    if (args.length >= 2) {
                        target = claimManager.getClaimByName(player.getUniqueId(), args[1]);
                        if (target == null) target = claimManager.getAnyClaimByName(args[1]);
                    } else {
                        List<ClaimManager.Claim> mine = claimManager.getClaimsByOwner(player.getUniqueId());
                        if (!mine.isEmpty()) target = mine.get(0);
                    }
                    if (target == null) {
                        player.sendMessage("§cClaim not found! Use /claim tp <name>");
                        return true;
                    }
                    teleportManager.startClaimTeleport(player, target);
                }
                case "settings" -> {
                    ClaimManager.Claim here = claimManager.getClaimAt(player.getLocation());
                    if (here == null) {
                        player.sendMessage("§cStand inside a claim to open settings.");
                        return true;
                    }
                    openGuiClaim.put(player.getUniqueId(), here);
                    claimGUI.openSettings(player, here);
                }
                case "list" -> {
                    List<ClaimManager.Claim> mine = claimManager.getClaimsByOwner(player.getUniqueId());
                    player.sendMessage("§e§lYour Claims (" + mine.size() + ") §7| Remaining Blocks: §b" + claimManager.getRemainingBlocks(player.getUniqueId()));
                    for (ClaimManager.Claim c : mine) {
                        player.sendMessage("§e- " + c.name + " §7(" + c.area() + " blocks)");
                    }
                }
                case "setname" -> {
                    ClaimManager.Claim here = claimManager.getClaimAt(player.getLocation());
                    if (here == null || !here.owner.equals(player.getUniqueId())) {
                        player.sendMessage("§cStand inside your own claim.");
                        return true;
                    }
                    if (args.length != 2) {
                        player.sendMessage(color(getConfig().getString("naming.space-error",
                                "&cSpaces are not allowed in claim names! Use format like: Trading_Hall")));
                        return true;
                    }
                    String newName = args[1];
                    if (!claimManager.isValidName(newName)) {
                        player.sendMessage(color(getConfig().getString("naming.space-error",
                                "&cSpaces are not allowed in claim names! Use format like: Trading_Hall")));
                        return true;
                    }
                    here.name = newName;
                    claimManager.saveData();
                    player.sendMessage("§aClaim renamed to §e" + here.name + "§a!");
                }
                case "setdescription" -> {
                    ClaimManager.Claim here = claimManager.getClaimAt(player.getLocation());
                    if (here == null || !here.owner.equals(player.getUniqueId())) {
                        player.sendMessage("§cStand inside your own claim.");
                        return true;
                    }
                    if (args.length < 2) {
                        player.sendMessage("§eUsage: /claim setdescription <text>");
                        return true;
                    }
                    here.description = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                    claimManager.saveData();
                    player.sendMessage("§aClaim description updated!");
                }
                default -> {
                    // /claim <Custom_Name> (no spaces allowed)
                    if (args.length > 1) {
                        player.sendMessage(color(getConfig().getString("naming.space-error",
                                "&cSpaces are not allowed in claim names! Use format like: Trading_Hall")));
                        return true;
                    }
                    String res = claimManager.createFromCorners(player.getUniqueId(), args[0]);
                    if (res.startsWith("CREATED:")) {
                        player.sendMessage("§aClaim created: §e" + res.substring(8));
                    } else {
                        player.sendMessage("§c" + res);
                    }
                }
            }
            return true;
        }

        ClaimManager.Claim here = claimManager.getClaimAt(player.getLocation());
        if (here == null || (!here.owner.equals(player.getUniqueId()) && !player.isOp())) {
            player.sendMessage("§cYou must stand inside your own claim.");
            return true;
        }

        switch (name) {
            case "unclaim", "deleteclaim" -> {
                claimManager.deleteClaim(here);
                player.sendMessage("§cClaim §e" + here.name + " §cdeleted!");
            }
            case "trust" -> {
                if (args.length < 1) { player.sendMessage("§eUsage: /trust <player>"); return true; }
                Player t = Bukkit.getPlayer(args[0]);
                if (t == null) { player.sendMessage("§cPlayer not online."); return true; }
                here.trusted.add(t.getUniqueId());
                claimManager.saveData();
                player.sendMessage("§aTrusted §e" + t.getName() + " §ain §e" + here.name + "§a.");
            }
            case "untrust" -> {
                if (args.length < 1) { player.sendMessage("§eUsage: /untrust <player>"); return true; }
                Player t = Bukkit.getPlayer(args[0]);
                if (t == null) { player.sendMessage("§cPlayer not online."); return true; }
                here.trusted.remove(t.getUniqueId());
                claimManager.saveData();
                player.sendMessage("§eUntrusted §f" + t.getName() + " §efrom §f" + here.name + "§e.");
            }
            case "claimban" -> {
                if (args.length < 1) { player.sendMessage("§eUsage: /claimban <player>"); return true; }
                Player t = Bukkit.getPlayer(args[0]);
                if (t == null) { player.sendMessage("§cPlayer not online."); return true; }
                here.banned.add(t.getUniqueId());
                claimManager.saveData();
                player.sendMessage("§cBanned §e" + t.getName() + " §cfrom §e" + here.name + "§c.");
            }
        }
        return true;
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Player p = event.getPlayer();
        if (event.getTo() == null) return;
        teleportManager.checkMoveCancel(p, event.getTo());

        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
                && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }

        ClaimManager.Claim prev = lastClaim.get(p.getUniqueId());
        ClaimManager.Claim curr = claimManager.getClaimAt(event.getTo());

        if (curr != null && curr.banned.contains(p.getUniqueId()) && !p.isOp()) {
            event.setCancelled(true);
            p.sendActionBar(Component.text("§cYou are banned from " + curr.name + "!"));
            return;
        }

        if (prev == curr) return;
        lastClaim.put(p.getUniqueId(), curr);

        if (curr != null) {
            String title = color(getConfig().getString("effects.enter-title", "&e&l{claim}").replace("{claim}", curr.name));
            String sub = color(getConfig().getString("effects.enter-subtitle", "&7Protected Territory").replace("{claim}", curr.name));
            p.showTitle(Title.title(
                    Component.text(title),
                    Component.text(sub),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(400))
            ));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.4f);

            showTemporaryBossBar(p, curr.name);
        } else if (prev != null) {
            String title = color(getConfig().getString("effects.exit-title", "&6&lWilderness").replace("{claim}", prev.name));
            String sub = color(getConfig().getString("effects.exit-subtitle", "&7You left {claim}").replace("{claim}", prev.name));
            p.showTitle(Title.title(
                    Component.text(title),
                    Component.text(sub),
                    Title.Times.times(Duration.ofMillis(150), Duration.ofSeconds(1), Duration.ofMillis(350))
            ));
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.8f);
            clearBossBar(p.getUniqueId());
        }
    }

    private void showTemporaryBossBar(Player p, String claimName) {
        if (!getConfig().getBoolean("bossbar.enabled", true)) return;
        clearBossBar(p.getUniqueId());

        BarColor barColor;
        try {
            barColor = BarColor.valueOf(getConfig().getString("bossbar.color", "YELLOW").toUpperCase());
        } catch (IllegalArgumentException e) {
            barColor = BarColor.YELLOW;
        }

        String text = color(getConfig().getString("bossbar.format", "&e&l{claim}").replace("{claim}", claimName));
        BossBar bar = Bukkit.createBossBar(text, barColor, BarStyle.SOLID);
        bar.addPlayer(p);
        bossBars.put(p.getUniqueId(), bar);

        int durationSec = Math.max(1, getConfig().getInt("bossbar.duration-seconds", 3));
        BukkitTask task = Bukkit.getScheduler().runTaskLater(this, () -> clearBossBar(p.getUniqueId()), durationSec * 20L);
        bossBarTasks.put(p.getUniqueId(), task);
    }

    private void clearBossBar(UUID id) {
        BukkitTask oldTask = bossBarTasks.remove(id);
        if (oldTask != null) oldTask.cancel();
        BossBar oldBar = bossBars.remove(id);
        if (oldBar != null) oldBar.removeAll();
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        Block block = event.getClickedBlock();
        ItemStack item = event.getItem();

        if (item != null && block != null) {
            if (item.getType() == Material.GOLDEN_SHOVEL) {
                Location loc = block.getLocation();
                if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
                    claimManager.setPos1(p.getUniqueId(), loc);
                    p.sendMessage("§aCorner 1 set! Now right-click the opposite corner.");
                    event.setCancelled(true);
                    return;
                } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                    claimManager.setPos2(p.getUniqueId(), loc);
                    p.sendMessage("§aCorner 2 set! Run §e/claim <Name> §ato create (no spaces).");
                    event.setCancelled(true);
                    return;
                }
            } else if (item.getType() == Material.STICK && event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                ClaimManager.Claim c = claimManager.getClaimAt(block.getLocation());
                if (c == null) {
                    p.sendMessage("§7Wilderness (unclaimed).");
                } else {
                    p.sendMessage("§eClaim: §f" + c.name + " §7| Owner: §a" + claimManager.ownerName(c.owner));
                    if (getConfig().getBoolean("effects.particles-on-inspect", true)) {
                        spawnBorderParticles(p, c);
                    }
                }
                return;
            }
        }

        if (block != null && event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            ClaimManager.Claim c = claimManager.getClaimAt(block.getLocation());
            if (c != null && !canBuild(p, c)) {
                if (block.getState() instanceof InventoryHolder && !c.settings.getOrDefault("containers", false)) {
                    event.setCancelled(true);
                    p.sendActionBar(Component.text("§cContainers are protected in " + c.name));
                } else if (block.getType().name().contains("DOOR") || block.getType().name().contains("GATE")) {
                    if (!c.settings.getOrDefault("doors", false)) {
                        event.setCancelled(true);
                        p.sendActionBar(Component.text("§cDoors are protected in " + c.name));
                    }
                }
            }
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent event) {
        Player p = event.getPlayer();
        Location loc = event.getBlock().getLocation();
        if (event.getBlock().getType() == Material.CHEST && getConfig().getBoolean("chest-auto-claim", true)) {
            if (claimManager.createChestClaim(p.getUniqueId(), loc)) {
                p.sendMessage("§aAuto-claim created around your chest!");
                return;
            }
        }
        ClaimManager.Claim c = claimManager.getClaimAt(loc);
        if (c != null && !canBuild(p, c)) {
            event.setCancelled(true);
            p.sendActionBar(Component.text("§cProtected by " + c.name));
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        ClaimManager.Claim c = claimManager.getClaimAt(event.getBlock().getLocation());
        if (c != null && !canBuild(event.getPlayer(), c)) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Component.text("§cProtected by " + c.name));
        }
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(b -> {
            ClaimManager.Claim c = claimManager.getClaimAt(b.getLocation());
            return c != null && !c.settings.getOrDefault("explosions", false);
        });
    }

    @EventHandler
    public void onFireBurn(BlockBurnEvent event) {
        ClaimManager.Claim c = claimManager.getClaimAt(event.getBlock().getLocation());
        if (c != null && !c.settings.getOrDefault("fire-spread", false)) event.setCancelled(true);
    }

    @EventHandler
    public void onFireSpread(BlockSpreadEvent event) {
        if (event.getSource().getType() == Material.FIRE) {
            ClaimManager.Claim c = claimManager.getClaimAt(event.getBlock().getLocation());
            if (c != null && !c.settings.getOrDefault("fire-spread", false)) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMobGrief(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            ClaimManager.Claim c = claimManager.getClaimAt(event.getBlock().getLocation());
            if (c != null && !c.settings.getOrDefault("mob-grief", false)) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPvp(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Player) {
            ClaimManager.Claim c = claimManager.getClaimAt(victim.getLocation());
            if (c != null && !c.settings.getOrDefault("pvp", false)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = ChatColor.stripColor(event.getView().getTitle());

        if (title.startsWith(PlaytimeManager.GUI_PREFIX)) {
            event.setCancelled(true);
            playtimeManager.handleClick(player, event.getRawSlot());
            return;
        }
        if (title.equals(ClaimShopGUI.SHOP_TITLE)) {
            event.setCancelled(true);
            claimShopGUI.handleShopClick(player, event.getRawSlot());
            return;
        }
        if (title.equals(ClaimShopGUI.CONFIRM_TITLE)) {
            event.setCancelled(true);
            claimShopGUI.handleConfirmClick(player, event.getRawSlot());
            return;
        }

        ClaimManager.Claim claim = openGuiClaim.get(player.getUniqueId());
        if (claim == null) return;

        if (title.equals(ClaimGUI.MAIN_TITLE)) {
            event.setCancelled(true);
            switch (event.getRawSlot()) {
                case 10 -> claimGUI.openSettings(player, claim);
                case 11 -> claimGUI.openMembers(player, claim);
                case 12 -> claimGUI.openBans(player, claim);
                case 14 -> { player.closeInventory(); teleportManager.startClaimTeleport(player, claim); }
                case 16 -> {
                    if (claim.owner.equals(player.getUniqueId()) || player.isOp()) {
                        claimManager.deleteClaim(claim);
                        player.closeInventory();
                        player.sendMessage("§cClaim §e" + claim.name + " §cdeleted!");
                    }
                }
                case 22 -> claimShopGUI.openShop(player);
            }
        } else if (title.equals(ClaimGUI.SETTINGS_TITLE)) {
            event.setCancelled(true);
            if (event.getRawSlot() == 18) { claimGUI.openMain(player, claim); return; }
            if (event.getRawSlot() == 22) { player.closeInventory(); return; }
            if (!claim.owner.equals(player.getUniqueId()) && !player.isOp()) return;

            if (event.getRawSlot() == 26) {
                claimManager.applySettingsToAll(claim.owner, claim.settings);
                player.sendMessage("§aApplied settings to all your claims!");
                player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.3f);
                return;
            }
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta()) {
                String key = ChatColor.stripColor(clicked.getItemMeta().getDisplayName());
                if (claim.settings.containsKey(key)) {
                    claim.settings.put(key, !claim.settings.get(key));
                    claimManager.saveData();
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.9f, 1.2f);
                    claimGUI.openSettings(player, claim);
                }
            }
        } else if (title.equals(ClaimGUI.MEMBERS_TITLE) || title.equals(ClaimGUI.BANS_TITLE)) {
            event.setCancelled(true);
            if (event.getRawSlot() == 18) claimGUI.openMain(player, claim);
            else if (event.getRawSlot() == 22) player.closeInventory();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        teleportManager.cancel(id);
        lastClaim.remove(id);
        openGuiClaim.remove(id);
        clearBossBar(id);
    }

    private boolean canBuild(Player p, ClaimManager.Claim c) {
        return p.isOp() || c.owner.equals(p.getUniqueId()) || c.trusted.contains(p.getUniqueId());
    }

    private void spawnBorderParticles(Player p, ClaimManager.Claim c) {
        World w = Bukkit.getWorld(c.world);
        if (w == null) return;
        double y = p.getLocation().getY() + 1.0;
        for (int x = c.minX; x <= c.maxX; x += 2) {
            p.spawnParticle(Particle.HAPPY_VILLAGER, x, y, c.minZ, 1);
            p.spawnParticle(Particle.HAPPY_VILLAGER, x, y, c.maxZ, 1);
        }
        for (int z = c.minZ; z <= c.maxZ; z += 2) {
            p.spawnParticle(Particle.HAPPY_VILLAGER, c.minX, y, z, 1);
            p.spawnParticle(Particle.HAPPY_VILLAGER, c.maxX, y, z, 1);
        }
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
