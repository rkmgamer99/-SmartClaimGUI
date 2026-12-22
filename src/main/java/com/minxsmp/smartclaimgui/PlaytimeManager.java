package com.minxsmp.smartclaimgui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class PlaytimeManager {

    public static final String GUI_PREFIX = "Playtime Rewards - Page ";
    private static final int[] REWARD_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };

    private final SmartClaimPlugin plugin;
    private final File dataFile;
    private final Map<UUID, Long> playtimeSeconds = new HashMap<>();
    private final Map<UUID, Set<Integer>> claimedTiers = new HashMap<>();
    private final Map<UUID, Integer> openPage = new HashMap<>();

    public PlaytimeManager(SmartClaimPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "playtime.yml");
        loadData();
        startTracker();
    }

    private void startTracker() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                UUID id = p.getUniqueId();
                playtimeSeconds.put(id, playtimeSeconds.getOrDefault(id, 0L) + 60L);
            }
        }, 1200L, 1200L); // Every 60 seconds
    }

    public long getSeconds(UUID uuid) {
        return playtimeSeconds.getOrDefault(uuid, 0L);
    }

    public double getHours(UUID uuid) {
        return getSeconds(uuid) / 3600.0;
    }

    public String getFormattedPlaytime(UUID uuid) {
        long totalSec = getSeconds(uuid);
        long hours = totalSec / 3600;
        long minutes = (totalSec % 3600) / 60;
        return hours + "h " + minutes + "m";
    }

    public int getMilestoneHours(int tier) {
        int first = plugin.getConfig().getInt("playtime.first-milestone-hours", 3);
        int interval = plugin.getConfig().getInt("playtime.interval-hours", 12);
        if (tier == 0) return first;
        return tier * interval;
    }

    public double getRewardMoney(int tier) {
        double base = plugin.getConfig().getDouble("playtime.base-money", 2000);
        double bonus = plugin.getConfig().getDouble("playtime.bonus-money-per-tier", 500);
        return base + (tier * bonus);
    }

    public String getKeyType(int hours) {
        int legEvery = plugin.getConfig().getInt("playtime.legendary-every-hours", 72);
        int rareEvery = plugin.getConfig().getInt("playtime.rare-every-hours", 24);
        if (hours >= legEvery && hours % legEvery == 0) return "Legendary Key";
        if (hours >= rareEvery && hours % rareEvery == 0) return "Rare Key";
        return "Vote Key";
    }

    public String getKeyCommand(int hours, String playerName) {
        int legEvery = plugin.getConfig().getInt("playtime.legendary-every-hours", 72);
        int rareEvery = plugin.getConfig().getInt("playtime.rare-every-hours", 24);
        String cmd;
        if (hours >= legEvery && hours % legEvery == 0) {
            cmd = plugin.getConfig().getString("playtime.legendary-key-command", "crates key give {player} legendary 1");
        } else if (hours >= rareEvery && hours % rareEvery == 0) {
            cmd = plugin.getConfig().getString("playtime.rare-key-command", "crates key give {player} rare 1");
        } else {
            cmd = plugin.getConfig().getString("playtime.vote-key-command", "crates key give {player} vote 1");
        }
        return cmd.replace("{player}", playerName);
    }

    public boolean isClaimed(UUID uuid, int tier) {
        return claimedTiers.getOrDefault(uuid, Collections.emptySet()).contains(tier);
    }

    public void openGUI(Player player, int page) {
        if (page < 0) page = 0;
        openPage.put(player.getUniqueId(), page);

        Inventory inv = Bukkit.createInventory(null, 54, Component.text("§8" + GUI_PREFIX + (page + 1)));

        // Top center: Player Playtime Info
        inv.setItem(4, createItem(
                Material.CLOCK,
                "§e§lYour Playtime",
                List.of(
                        "§7Total Played: §a" + getFormattedPlaytime(player.getUniqueId()),
                        "§7Infinite 12-Hour Rewards!"
                )
        ));

        int startTier = page * REWARD_SLOTS.length;
        double currentHours = getHours(player.getUniqueId());
        String currency = plugin.getConfig().getString("shop.currency-symbol", "₹");

        for (int i = 0; i < REWARD_SLOTS.length; i++) {
            int tier = startTier + i;
            int reqHours = getMilestoneHours(tier);
            double money = getRewardMoney(tier);
            String keyType = getKeyType(reqHours);
            boolean claimed = isClaimed(player.getUniqueId(), tier);
            boolean unlocked = currentHours >= reqHours;

            Material mat;
            String status;
            if (claimed) {
                mat = Material.LIME_DYE;
                status = "§a✔ CLAIMED";
            } else if (unlocked) {
                mat = Material.CHEST_MINECART;
                status = "§e▶ CLICK TO CLAIM!";
            } else {
                mat = Material.RED_STAINED_GLASS_PANE;
                status = "§c✖ LOCKED §7(" + String.format("%.1f", Math.max(0, reqHours - currentHours)) + "h left)";
            }

            inv.setItem(REWARD_SLOTS[i], createItem(
                    mat,
                    "§6§l" + reqHours + " Hours Reward",
                    List.of(
                            "§7Money: §a" + currency + (long) money,
                            "§7Key: §b" + keyType,
                            "",
                            status
                    )
            ));
        }

        // Bottom row: Previous (48), Close Barrier (49), Next (50) - sides left clean
        if (page > 0) {
            inv.setItem(48, createItem(Material.ARROW, "§e◀ Previous Page", List.of("§7Go to Page " + page)));
        }
        inv.setItem(49, createItem(Material.BARRIER, "§cClose Menu", List.of("§7Click to close")));
        inv.setItem(50, createItem(Material.ARROW, "§aNext Page ▶", List.of("§7Go to Page " + (page + 2))));

        player.openInventory(inv);
    }

    public void handleClick(Player player, int rawSlot) {
        int page = openPage.getOrDefault(player.getUniqueId(), 0);

        if (rawSlot == 49) {
            player.closeInventory();
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 0.8f);
            return;
        }
        if (rawSlot == 48 && page > 0) {
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f);
            openGUI(player, page - 1);
            return;
        }
        if (rawSlot == 50) {
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.0f);
            openGUI(player, page + 1);
            return;
        }

        for (int i = 0; i < REWARD_SLOTS.length; i++) {
            if (REWARD_SLOTS[i] == rawSlot) {
                int tier = (page * REWARD_SLOTS.length) + i;
                claimReward(player, tier, page);
                return;
            }
        }
    }

    private void claimReward(Player player, int tier, int page) {
        UUID id = player.getUniqueId();
        int reqHours = getMilestoneHours(tier);

        if (isClaimed(id, tier)) {
            player.sendMessage("§cYou already claimed the " + reqHours + "h reward!");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
            return;
        }

        if (getHours(id) < reqHours) {
            player.sendMessage("§cYou need " + reqHours + " hours of playtime to claim this!");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.6f);
            return;
        }

        claimedTiers.computeIfAbsent(id, k -> new HashSet<>()).add(tier);

        double money = getRewardMoney(tier);
        String currency = plugin.getConfig().getString("shop.currency-symbol", "₹");
        if (plugin.getEconomy() != null) {
            plugin.getEconomy().depositPlayer(player, money);
        }

        String keyCmd = getKeyCommand(reqHours, player.getName());
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), keyCmd);

        player.sendMessage("§a§lREWARD CLAIMED! §7You received §a" + currency + (long) money + " §7and §b" + getKeyType(reqHours) + "§7!");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
        saveData();
        openGUI(player, page);
    }

    private ItemStack createItem(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name));
        meta.lore(lore.stream().map(Component::text).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    public void saveData() {
        FileConfiguration cfg = new YamlConfiguration();
        for (var e : playtimeSeconds.entrySet()) {
            String key = e.getKey().toString();
            cfg.set("players." + key + ".seconds", e.getValue());
            Set<Integer> claimed = claimedTiers.getOrDefault(e.getKey(), Collections.emptySet());
            cfg.set("players." + key + ".claimed", new ArrayList<>(claimed));
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            cfg.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save playtime.yml: " + e.getMessage());
        }
    }

    private void loadData() {
        if (!dataFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(dataFile);
        if (!cfg.isConfigurationSection("players")) return;
        for (String key : cfg.getConfigurationSection("players").getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                playtimeSeconds.put(id, cfg.getLong("players." + key + ".seconds", 0L));
                List<Integer> list = cfg.getIntegerList("players." + key + ".claimed");
                claimedTiers.put(id, new HashSet<>(list));
            } catch (Exception ignored) {}
        }
    }
}
