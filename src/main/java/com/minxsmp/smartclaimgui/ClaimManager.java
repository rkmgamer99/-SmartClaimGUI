package com.minxsmp.smartclaimgui;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ClaimManager {

    public static class Claim {
        public String name;
        public UUID owner;
        public String world;
        public int minX, maxX, minZ, maxZ;
        public Location tpLocation;
        public Set<UUID> trusted = new HashSet<>();
        public Set<UUID> banned = new HashSet<>();
        public Map<String, Boolean> settings = new HashMap<>();

        public Claim(String name, UUID owner, String world, int minX, int maxX, int minZ, int maxZ, Location tpLocation) {
            this.name = name;
            this.owner = owner;
            this.world = world;
            this.minX = minX;
            this.maxX = maxX;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.tpLocation = tpLocation;

            // Default settings (26 flags)
            settings.put("block-break", false);
            settings.put("block-place", false);
            settings.put("special-block-break", false);
            settings.put("chests", false);
            settings.put("doors", false);
            settings.put("gates", false);
            settings.put("trapdoors", false);
            settings.put("levers", false);
            settings.put("buttons", false);
            settings.put("redstone", false);
            settings.put("use", false);
            settings.put("villager-trade", false);
            settings.put("interact-entities", false);
            settings.put("item-pickup", true);
            settings.put("item-drop", true);
            settings.put("armor-stands", false);
            settings.put("item-frames", false);
            settings.put("buckets", false);
            settings.put("ender-pearl", true);
            settings.put("chorus-fruit", false);
            settings.put("frost-walker", false);
            settings.put("vehicles", false);
            settings.put("entry", true);
            settings.put("pvp", false);
            settings.put("explosions", false);
            settings.put("mob-griefing", false);
            settings.put("fire-spread", false);
            settings.put("mobs", false);
        }

        public int area() {
            return (maxX - minX + 1) * (maxZ - minZ + 1);
        }

        public boolean contains(Location loc) {
            if (loc == null || loc.getWorld() == null) return false;
            return loc.getWorld().getName().equals(world)
                    && loc.getBlockX() >= minX && loc.getBlockX() <= maxX
                    && loc.getBlockZ() >= minZ && loc.getBlockZ() <= maxZ;
        }

        public boolean isCorner(int x, int z) {
            return (x == minX || x == maxX) && (z == minZ || z == maxZ);
        }

        public boolean overlaps(String w, int oMinX, int oMaxX, int oMinZ, int oMaxZ) {
            if (!this.world.equals(w)) return false;
            return this.minX <= oMaxX && this.maxX >= oMinX && this.minZ <= oMaxZ && this.maxZ >= oMinZ;
        }

        public boolean getFlag(String key, boolean def) {
            return settings.getOrDefault(key, def);
        }
    }

    private final SmartClaimPlugin plugin;
    private final File dataFile;
    private FileConfiguration dataConfig;

    private final List<Claim> claims = new ArrayList<>();
    private final Map<UUID, Integer> playerBlocks = new HashMap<>();

    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();
    private final Map<UUID, Claim> resizingClaim = new HashMap<>();
    private final Map<UUID, Location> resizeAnchor = new HashMap<>();

    public ClaimManager(SmartClaimPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "claims.yml");
        loadData();
    }

    public boolean isWorldDisabled(String worldName) {
        if (worldName == null) return true;
        List<String> disabled = plugin.getConfig().getStringList("disabled-worlds");
        for (String w : disabled) {
            if (w.equalsIgnoreCase(worldName)) return true;
        }
        return false;
    }

    public boolean isInsideWorldGuardRegion(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        if (!plugin.getConfig().getBoolean("worldguard.enabled", true)) return false;
        if (!plugin.getConfig().getBoolean("worldguard.block-claim-in-regions", true)) return false;

        Plugin wg = Bukkit.getPluginManager().getPlugin("WorldGuard");
        if (wg == null || !wg.isEnabled()) return false;

        try {
            com.sk89q.worldguard.WorldGuard instance = com.sk89q.worldguard.WorldGuard.getInstance();
            com.sk89q.worldguard.protection.regions.RegionContainer container = instance.getPlatform().getRegionContainer();
            com.sk89q.worldguard.protection.regions.RegionQuery query = container.createQuery();
            com.sk89q.worldedit.util.Location wgLoc = com.sk89q.worldedit.bukkit.BukkitAdapter.adapt(loc);
            com.sk89q.worldguard.protection.ApplicableRegionSet set = query.getApplicableRegions(wgLoc);
            return set.size() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public int getClaimBlocks(UUID id) {
        int defaultBlocks = plugin.getConfig().getInt("claims.starting-blocks",
                plugin.getConfig().getInt("starting-blocks", 500));
        return playerBlocks.getOrDefault(id, defaultBlocks);
    }

    public void addClaimBlocks(UUID id, int amount) {
        playerBlocks.put(id, getClaimBlocks(id) + amount);
        saveData();
    }

    public int getUsedBlocks(UUID id) {
        int used = 0;
        for (Claim c : claims) {
            if (c.owner.equals(id)) used += c.area();
        }
        return used;
    }

    public int getRemainingBlocks(UUID id) {
        return Math.max(0, getClaimBlocks(id) - getUsedBlocks(id));
    }

    public String ownerName(UUID id) {
        OfflinePlayer op = Bukkit.getOfflinePlayer(id);
        return op.getName() != null ? op.getName() : "Unknown";
    }

    public Claim getClaimAt(Location loc) {
        for (Claim c : claims) {
            if (c.contains(loc)) return c;
        }
        return null;
    }

    public Claim getOverlappingClaim(String world, int minX, int maxX, int minZ, int maxZ, Claim ignore) {
        for (Claim c : claims) {
            if (c == ignore) continue;
            if (c.overlaps(world, minX, maxX, minZ, maxZ)) return c;
        }
        return null;
    }

    public List<Claim> getClaimsByOwner(UUID id) {
        List<Claim> list = new ArrayList<>();
        for (Claim c : claims) {
            if (c.owner.equals(id)) list.add(c);
        }
        return list;
    }

    public Claim getClaimByName(UUID owner, String name) {
        for (Claim c : claims) {
            if (c.owner.equals(owner) && c.name.equalsIgnoreCase(name)) return c;
        }
        return null;
    }

    public Claim getAnyClaimByName(String name) {
        for (Claim c : claims) {
            if (c.name.equalsIgnoreCase(name)) return c;
        }
        return null;
    }

    private String nextAutoName(UUID owner) {
        int idx = 0;
        while (getClaimByName(owner, "claim-" + idx) != null) {
            idx++;
        }
        return "claim-" + idx;
    }

    public String createInstant100BlockClaim(UUID owner, Location center, String requestedName) {
        if (center.getWorld() == null) return "Invalid world.";
        if (isWorldDisabled(center.getWorld().getName())) {
            return "You cannot claim land in this world!";
        }
        if (isInsideWorldGuardRegion(center)) {
            return "You cannot claim land inside a protected WorldGuard region!";
        }
        int minX = center.getBlockX() - 4;
        int maxX = center.getBlockX() + 5;
        int minZ = center.getBlockZ() - 4;
        int maxZ = center.getBlockZ() + 5;
        return createClaim(owner, center.getWorld().getName(), minX, maxX, minZ, maxZ, center, requestedName);
    }

    public String createFromCorners(UUID owner, String requestedName) {
        Location a = pos1.get(owner);
        Location b = pos2.get(owner);
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(b.getWorld())) {
            clearSelection(owner);
            return "Invalid corners selected.";
        }
        if (isWorldDisabled(a.getWorld().getName())) {
            clearSelection(owner);
            return "You cannot claim land in this world!";
        }
        if (isInsideWorldGuardRegion(a) || isInsideWorldGuardRegion(b)) {
            clearSelection(owner);
            return "You cannot claim land inside a protected WorldGuard region!";
        }
        int minX = Math.min(a.getBlockX(), b.getBlockX());
        int maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ());
        int maxZ = Math.max(a.getBlockZ(), b.getBlockZ());

        Location tp = new Location(a.getWorld(), (minX + maxX) / 2.0 + 0.5, a.getY(), (minZ + maxZ) / 2.0 + 0.5);
        clearSelection(owner);
        return createClaim(owner, a.getWorld().getName(), minX, maxX, minZ, maxZ, tp, requestedName);
    }

    private String createClaim(UUID owner, String world, int minX, int maxX, int minZ, int maxZ, Location tp, String requestedName) {
        int area = (maxX - minX + 1) * (maxZ - minZ + 1);
        if (area < 25) return "Claim is too small! Minimum is 5x5 (25 blocks).";

        if (getRemainingBlocks(owner) < area) {
            return "Not enough claim blocks! Need " + area + ", you have " + getRemainingBlocks(owner) + ".";
        }

        Claim overlap = getOverlappingClaim(world, minX, maxX, minZ, maxZ, null);
        if (overlap != null) {
            return "OVERLAP:" + overlap.name;
        }

        String name = (requestedName != null && !requestedName.isBlank()) ? requestedName : nextAutoName(owner);
        if (getClaimByName(owner, name) != null) {
            return "You already have a claim named '" + name + "'!";
        }

        Claim c = new Claim(name, owner, world, minX, maxX, minZ, maxZ, tp);
        claims.add(c);
        saveData();
        return "CREATED:" + name;
    }

    public String resizeClaimTo(UUID owner, Claim claim, Location anchor, Location newCorner) {
        if (anchor == null || newCorner == null || anchor.getWorld() == null || !anchor.getWorld().equals(newCorner.getWorld())) {
            clearSelection(owner);
            return "Invalid resize location.";
        }
        if (isInsideWorldGuardRegion(newCorner)) {
            clearSelection(owner);
            return "You cannot resize a claim into a protected WorldGuard region!";
        }
        int minX = Math.min(anchor.getBlockX(), newCorner.getBlockX());
        int maxX = Math.max(anchor.getBlockX(), newCorner.getBlockX());
        int minZ = Math.min(anchor.getBlockZ(), newCorner.getBlockZ());
        int maxZ = Math.max(anchor.getBlockZ(), newCorner.getBlockZ());

        int newArea = (maxX - minX + 1) * (maxZ - minZ + 1);
        int extraNeeded = newArea - claim.area();
        if (extraNeeded > getRemainingBlocks(owner)) {
            clearSelection(owner);
            return "Not enough claim blocks! Need " + extraNeeded + " more blocks.";
        }

        Claim overlap = getOverlappingClaim(anchor.getWorld().getName(), minX, maxX, minZ, maxZ, claim);
        if (overlap != null) {
            clearSelection(owner);
            return "OVERLAP:" + overlap.name;
        }

        claim.minX = minX;
        claim.maxX = maxX;
        claim.minZ = minZ;
        claim.maxZ = maxZ;
        clearSelection(owner);
        saveData();
        return "RESIZED:" + claim.name;
    }

    public String renameClaim(UUID owner, String oldName, String newName) {
        Claim c = getClaimByName(owner, oldName);
        if (c == null) return "Claim '" + oldName + "' not found.";
        if (getClaimByName(owner, newName) != null) return "You already have a claim named '" + newName + "'.";
        c.name = newName;
        saveData();
        return "RENAMED:" + newName;
    }

    public void deleteClaim(Claim c) {
        claims.remove(c);
        saveData();
    }

    public Location getPos1(UUID id) { return pos1.get(id); }
    public void setPos1(UUID id, Location loc) { pos1.put(id, loc); }
    public Location getPos2(UUID id) { return pos2.get(id); }
    public void setPos2(UUID id, Location loc) { pos2.put(id, loc); }
    public Claim getResizingClaim(UUID id) { return resizingClaim.get(id); }
    public Location getResizeAnchor(UUID id) { return resizeAnchor.get(id); }

    public void startResize(UUID id, Claim c, Location anchor) {
        resizingClaim.put(id, c);
        resizeAnchor.put(id, anchor);
    }

    public void clearSelection(UUID id) {
        pos1.remove(id);
        pos2.remove(id);
        resizingClaim.remove(id);
        resizeAnchor.remove(id);
    }

    public void saveData() {
        dataConfig = new YamlConfiguration();
        for (Map.Entry<UUID, Integer> e : playerBlocks.entrySet()) {
            dataConfig.set("blocks." + e.getKey(), e.getValue());
        }
        int i = 0;
        for (Claim c : claims) {
            String path = "claims." + i++;
            dataConfig.set(path + ".name", c.name);
            dataConfig.set(path + ".owner", c.owner.toString());
            dataConfig.set(path + ".world", c.world);
            dataConfig.set(path + ".minX", c.minX);
            dataConfig.set(path + ".maxX", c.maxX);
            dataConfig.set(path + ".minZ", c.minZ);
            dataConfig.set(path + ".maxZ", c.maxZ);
            if (c.tpLocation != null) {
                dataConfig.set(path + ".tp.x", c.tpLocation.getX());
                dataConfig.set(path + ".tp.y", c.tpLocation.getY());
                dataConfig.set(path + ".tp.z", c.tpLocation.getZ());
                dataConfig.set(path + ".tp.yaw", c.tpLocation.getYaw());
                dataConfig.set(path + ".tp.pitch", c.tpLocation.getPitch());
            }
            dataConfig.set(path + ".trusted", c.trusted.stream().map(UUID::toString).toList());
            dataConfig.set(path + ".banned", c.banned.stream().map(UUID::toString).toList());
            for (Map.Entry<String, Boolean> se : c.settings.entrySet()) {
                dataConfig.set(path + ".settings." + se.getKey(), se.getValue());
            }
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            dataConfig.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not save claims.yml: " + ex.getMessage());
        }
    }

    public void loadData() {
        claims.clear();
        playerBlocks.clear();
        if (!dataFile.exists()) return;
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);

        ConfigurationSection bs = dataConfig.getConfigurationSection("blocks");
        if (bs != null) {
            for (String key : bs.getKeys(false)) {
                try {
                    playerBlocks.put(UUID.fromString(key), bs.getInt(key));
                } catch (IllegalArgumentException ignored) {}
            }
        }

        ConfigurationSection cs = dataConfig.getConfigurationSection("claims");
        if (cs != null) {
            for (String key : cs.getKeys(false)) {
                String path = "claims." + key;
                try {
                    String name = dataConfig.getString(path + ".name", "claim-0");
                    UUID owner = UUID.fromString(dataConfig.getString(path + ".owner"));
                    String worldName = dataConfig.getString(path + ".world", "world");
                    int minX = dataConfig.getInt(path + ".minX");
                    int maxX = dataConfig.getInt(path + ".maxX");
                    int minZ = dataConfig.getInt(path + ".minZ");
                    int maxZ = dataConfig.getInt(path + ".maxZ");

                    World w = Bukkit.getWorld(worldName);
                    double tpX = dataConfig.getDouble(path + ".tp.x", (minX + maxX) / 2.0 + 0.5);
                    double tpY = dataConfig.getDouble(path + ".tp.y", 64.0);
                    double tpZ = dataConfig.getDouble(path + ".tp.z", (minZ + maxZ) / 2.0 + 0.5);
                    float yaw = (float) dataConfig.getDouble(path + ".tp.yaw", 0.0);
                    float pitch = (float) dataConfig.getDouble(path + ".tp.pitch", 0.0);
                    Location tp = new Location(w, tpX, tpY, tpZ, yaw, pitch);

                    Claim c = new Claim(name, owner, worldName, minX, maxX, minZ, maxZ, tp);
                    for (String tid : dataConfig.getStringList(path + ".trusted")) {
                        c.trusted.add(UUID.fromString(tid));
                    }
                    for (String bid : dataConfig.getStringList(path + ".banned")) {
                        c.banned.add(UUID.fromString(bid));
                    }
                    ConfigurationSection ss = dataConfig.getConfigurationSection(path + ".settings");
                    if (ss != null) {
                        for (String sk : ss.getKeys(false)) {
                            c.settings.put(sk, ss.getBoolean(sk));
                        }
                    }
                    claims.add(c);
                } catch (Exception ignored) {}
            }
        }
    }
}
