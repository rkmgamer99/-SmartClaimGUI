package com.minxsmp.smartclaimgui;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ClaimManager {

    public static final List<String> ALL_FLAGS = List.of(
            "explosions", "fire-spread", "mob-grief", "pvp",
            "containers", "doors", "buttons-levers",
            "block-break", "block-place", "villager-trading",
            "spawners", "item-frames", "ender-pearl"
    );

    public static class Claim {
        public UUID owner;
        public String name;
        public String description;
        public String world;
        public int minX, maxX, minZ, maxZ;
        public Location tpLocation;
        public final Set<UUID> trusted = new HashSet<>();
        public final Set<UUID> banned = new HashSet<>();
        public final Map<String, Boolean> settings = new LinkedHashMap<>();

        public Claim(UUID owner, String name, String world, int minX, int maxX, int minZ, int maxZ, Location tpLocation) {
            this.owner = owner;
            this.name = name;
            this.description = "Protected Territory";
            this.world = world;
            this.minX = minX;
            this.maxX = maxX;
            this.minZ = minZ;
            this.maxZ = maxZ;
            this.tpLocation = tpLocation;
            for (String flag : ALL_FLAGS) {
                this.settings.put(flag, false);
            }
        }

        public boolean contains(Location loc) {
            if (loc == null || loc.getWorld() == null || !loc.getWorld().getName().equals(world)) return false;
            int x = loc.getBlockX();
            int z = loc.getBlockZ();
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }

        public boolean isCorner(int x, int z) {
            return (x == minX || x == maxX) && (z == minZ || z == maxZ);
        }

        public int area() {
            return (maxX - minX + 1) * (maxZ - minZ + 1);
        }
    }

    private final SmartClaimPlugin plugin;
    private final File dataFile;
    private final List<Claim> claims = new ArrayList<>();
    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();
    private final Map<UUID, Claim> resizingClaim = new HashMap<>();
    private final Map<UUID, Location> resizeAnchor = new HashMap<>();
    private final Map<UUID, Integer> claimBlocks = new HashMap<>();

    public ClaimManager(SmartClaimPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "claims.yml");
        loadData();
    }

    public List<Claim> getClaims() {
        return claims;
    }

    public List<Claim> getClaimsByOwner(UUID owner) {
        List<Claim> out = new ArrayList<>();
        for (Claim c : claims) {
            if (c.owner.equals(owner)) out.add(c);
        }
        return out;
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

    public String generateNextClaimName(UUID owner) {
        String prefix = plugin.getConfig().getString("naming.auto-prefix", "claim-");
        int index = plugin.getConfig().getInt("naming.start-index", 0);
        while (getClaimByName(owner, prefix + index) != null) {
            index++;
        }
        return prefix + index;
    }

    public boolean isValidName(String name) {
        if (name == null || name.isEmpty()) return false;
        boolean allowSpaces = plugin.getConfig().getBoolean("naming.allow-spaces", false);
        if (!allowSpaces && name.contains(" ")) return false;
        return name.matches("^[A-Za-z0-9_\\-]+$");
    }

    public String renameClaim(UUID owner, String oldName, String newName) {
        Claim c = getClaimByName(owner, oldName);
        if (c == null) return "Claim '" + oldName + "' not found!";
        if (!isValidName(newName)) {
            return plugin.getConfig().getString("naming.space-error",
                    "Spaces are not allowed in claim names! Use format like: Trading_Hall");
        }
        if (getClaimByName(owner, newName) != null) {
            return "You already have a claim named '" + newName + "'!";
        }
        c.name = newName;
        saveData();
        return "RENAMED:" + c.name;
    }

    public int getClaimBlocks(UUID player) {
        return claimBlocks.getOrDefault(player, plugin.getConfig().getInt("starting-claim-blocks", 100));
    }

    public int getUsedBlocks(UUID player) {
        int used = 0;
        for (Claim c : getClaimsByOwner(player)) used += c.area();
        return used;
    }

    public int getRemainingBlocks(UUID player) {
        return Math.max(0, getClaimBlocks(player) - getUsedBlocks(player));
    }

    public void addClaimBlocks(UUID player, int amount) {
        claimBlocks.put(player, Math.max(0, getClaimBlocks(player) + amount));
        saveData();
    }

    public void setPos1(UUID player, Location loc) { pos1.put(player, loc); }
    public void setPos2(UUID player, Location loc) { pos2.put(player, loc); }
    public Location getPos1(UUID player) { return pos1.get(player); }
    public Location getPos2(UUID player) { return pos2.get(player); }

    public void startResize(UUID player, Claim claim, Location oppositeCorner) {
        resizingClaim.put(player, claim);
        resizeAnchor.put(player, oppositeCorner);
    }

    public Claim getResizingClaim(UUID player) { return resizingClaim.get(player); }
    public Location getResizeAnchor(UUID player) { return resizeAnchor.get(player); }

    public void clearResize(UUID player) {
        resizingClaim.remove(player);
        resizeAnchor.remove(player);
    }

    public Claim getClaimAt(Location loc) {
        for (Claim c : claims) {
            if (c.contains(loc)) return c;
        }
        return null;
    }

    public String createInstant100BlockClaim(UUID owner, Location center, String customName) {
        if (center == null || center.getWorld() == null) return "Invalid location.";
        String finalName = (customName != null && !customName.isEmpty())
                ? customName
                : generateNextClaimName(owner);

        if (!isValidName(finalName)) {
            return plugin.getConfig().getString("naming.space-error",
                    "Spaces are not allowed in claim names!");
        }
        if (getClaimByName(owner, finalName) != null) {
            return "You already have a claim named " + finalName + "!";
        }

        // Exact 10x10 = 100 blocks area around player
        int minX = center.getBlockX() - 4;
        int maxX = center.getBlockX() + 5;
        int minZ = center.getBlockZ() - 4;
        int maxZ = center.getBlockZ() + 5;

        World w = center.getWorld();
        Location tp = new Location(w, center.getBlockX() + 0.5, center.getY(), center.getBlockZ() + 0.5);
        Claim candidate = new Claim(owner, finalName, w.getName(), minX, maxX, minZ, maxZ, tp);
        applyDefaultFlags(candidate);

        for (Claim existing : claims) {
            if (existing.world.equals(candidate.world) && overlaps(existing, candidate)) {
                return "This 10x10 area overlaps an existing claim!";
            }
        }
        if (getUsedBlocks(owner) + candidate.area() > getClaimBlocks(owner)) {
            return "Not enough claim blocks! Need " + candidate.area() + ", Available: " + getRemainingBlocks(owner);
        }

        claims.add(candidate);
        saveData();
        return "CREATED:" + candidate.name;
    }

    public String resizeClaimTo(UUID owner, Claim target, Location anchor, Location newCorner) {
        if (target == null || anchor == null || newCorner == null || !target.owner.equals(owner)) {
            return "Cannot resize this claim.";
        }
        int minX = Math.min(anchor.getBlockX(), newCorner.getBlockX());
        int maxX = Math.max(anchor.getBlockX(), newCorner.getBlockX());
        int minZ = Math.min(anchor.getBlockZ(), newCorner.getBlockZ());
        int maxZ = Math.max(anchor.getBlockZ(), newCorner.getBlockZ());

        int minSize = plugin.getConfig().getInt("min-claim-size", 5);
        if ((maxX - minX + 1) < minSize || (maxZ - minZ + 1) < minSize) {
            return "Claim is too small! Minimum size is " + minSize + "x" + minSize + ".";
        }

        int newArea = (maxX - minX + 1) * (maxZ - minZ + 1);
        int extraNeeded = newArea - target.area();
        if (extraNeeded > 0 && getRemainingBlocks(owner) < extraNeeded) {
            return "Not enough claim blocks! Need " + extraNeeded + " more blocks.";
        }

        Claim temp = new Claim(owner, target.name, target.world, minX, maxX, minZ, maxZ, target.tpLocation);
        for (Claim ex : claims) {
            if (ex != target && ex.world.equals(temp.world) && overlaps(ex, temp)) {
                return "Cannot resize here: overlaps another claim!";
            }
        }

        target.minX = minX;
        target.maxX = maxX;
        target.minZ = minZ;
        target.maxZ = maxZ;
        clearResize(owner);
        saveData();
        return "RESIZED:" + target.name;
    }

    public String createFromCorners(UUID owner, String customName) {
        Location a = pos1.get(owner);
        Location b = pos2.get(owner);
        if (a == null || b == null || a.getWorld() == null || !a.getWorld().equals(b.getWorld())) {
            return "Select both corners with a Golden Shovel first.";
        }

        String finalName = (customName != null && !customName.isEmpty())
                ? customName
                : generateNextClaimName(owner);

        if (!isValidName(finalName)) {
            return plugin.getConfig().getString("naming.space-error",
                    "Spaces are not allowed in claim names! Use format like: Trading_Hall");
        }

        if (getClaimByName(owner, finalName) != null) {
            return "You already have a claim named " + finalName + "!";
        }

        int minX = Math.min(a.getBlockX(), b.getBlockX());
        int maxX = Math.max(a.getBlockX(), b.getBlockX());
        int minZ = Math.min(a.getBlockZ(), b.getBlockZ());
        int maxZ = Math.max(a.getBlockZ(), b.getBlockZ());

        int minSize = plugin.getConfig().getInt("min-claim-size", 5);
        if ((maxX - minX + 1) < minSize || (maxZ - minZ + 1) < minSize) {
            return "Claim is too small! Minimum size is " + minSize + "x" + minSize + ".";
        }

        World w = a.getWorld();
        int centerX = (minX + maxX) / 2;
        int centerZ = (minZ + maxZ) / 2;
        Location tp = new Location(w, centerX + 0.5, w.getHighestBlockYAt(centerX, centerZ) + 1.0, centerZ + 0.5);

        Claim candidate = new Claim(owner, finalName, w.getName(), minX, maxX, minZ, maxZ, tp);
        applyDefaultFlags(candidate);

        for (Claim existing : claims) {
            if (existing.world.equals(candidate.world) && overlaps(existing, candidate)) {
                return "This area overlaps an existing claim!";
            }
        }

        if (getUsedBlocks(owner) + candidate.area() > getClaimBlocks(owner)) {
            return "Not enough claim blocks! Need " + candidate.area() + ", Available: " + getRemainingBlocks(owner);
        }

        claims.add(candidate);
        pos1.remove(owner);
        pos2.remove(owner);
        saveData();
        return "CREATED:" + candidate.name;
    }

    private void applyDefaultFlags(Claim c) {
        for (String key : ALL_FLAGS) {
            c.settings.put(key, plugin.getConfig().getBoolean("flags." + key, false));
        }
    }

    public boolean deleteClaim(Claim claim) {
        boolean removed = claims.remove(claim);
        if (removed) saveData();
        return removed;
    }

    public void applySettingsToAll(UUID owner, Map<String, Boolean> source) {
        for (Claim c : getClaimsByOwner(owner)) {
            c.settings.putAll(source);
        }
        saveData();
    }

    public String ownerName(UUID uuid) {
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        return op.getName() != null ? op.getName() : uuid.toString().substring(0, 8);
    }

    private boolean overlaps(Claim a, Claim b) {
        return a.minX <= b.maxX && a.maxX >= b.minX && a.minZ <= b.maxZ && a.maxZ >= b.minZ;
    }

    public void saveData() {
        FileConfiguration cfg = new YamlConfiguration();
        List<Object> blockList = new ArrayList<>();
        for (Map.Entry<UUID, Integer> e : claimBlocks.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("uuid", e.getKey().toString());
            m.put("blocks", e.getValue());
            blockList.add(m);
        }
        cfg.set("player-blocks", blockList);

        List<Object> out = new ArrayList<>();
        for (Claim c : claims) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("owner", c.owner.toString());
            m.put("name", c.name);
            m.put("description", c.description);
            m.put("world", c.world);
            m.put("minX", c.minX);
            m.put("maxX", c.maxX);
            m.put("minZ", c.minZ);
            m.put("maxZ", c.maxZ);
            m.put("tpX", c.tpLocation.getX());
            m.put("tpY", c.tpLocation.getY());
            m.put("tpZ", c.tpLocation.getZ());
            m.put("trusted", c.trusted.stream().map(UUID::toString).toList());
            m.put("banned", c.banned.stream().map(UUID::toString).toList());
            m.put("settings", new LinkedHashMap<>(c.settings));
            out.add(m);
        }
        cfg.set("claims", out);

        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            cfg.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not save claims.yml: " + e.getMessage());
        }
    }

    private void loadData() {
        if (!dataFile.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(dataFile);

        claimBlocks.clear();
        for (Map<?, ?> m : cfg.getMapList("player-blocks")) {
            try {
                claimBlocks.put(UUID.fromString(String.valueOf(m.get("uuid"))), ((Number) m.get("blocks")).intValue());
            } catch (Exception ignored) {}
        }

        claims.clear();
        for (Map<?, ?> m : cfg.getMapList("claims")) {
            try {
                UUID owner = UUID.fromString(String.valueOf(m.get("owner")));
                String name = String.valueOf(m.get("name"));
                String worldName = String.valueOf(m.get("world"));
                World w = Bukkit.getWorld(worldName);
                int minX = ((Number) m.get("minX")).intValue();
                int maxX = ((Number) m.get("maxX")).intValue();
                int minZ = ((Number) m.get("minZ")).intValue();
                int maxZ = ((Number) m.get("maxZ")).intValue();
                double tpX = m.get("tpX") != null ? ((Number) m.get("tpX")).doubleValue() : (minX + maxX) / 2.0 + 0.5;
                double tpY = m.get("tpY") != null ? ((Number) m.get("tpY")).doubleValue() : 65.0;
                double tpZ = m.get("tpZ") != null ? ((Number) m.get("tpZ")).doubleValue() : (minZ + maxZ) / 2.0 + 0.5;
                Location tp = new Location(w, tpX, tpY, tpZ);

                Claim c = new Claim(owner, name, worldName, minX, maxX, minZ, maxZ, tp);
                if (m.get("description") != null) c.description = String.valueOf(m.get("description"));
                if (m.get("trusted") instanceof List<?> tr) {
                    for (Object id : tr) {
                        try { c.trusted.add(UUID.fromString(String.valueOf(id))); } catch (Exception ignored) {}
                    }
                }
                if (m.get("banned") instanceof List<?> bn) {
                    for (Object id : bn) {
                        try { c.banned.add(UUID.fromString(String.valueOf(id))); } catch (Exception ignored) {}
                    }
                }
                if (m.get("settings") instanceof Map<?, ?> st) {
                    st.forEach((k, v) -> c.settings.put(String.valueOf(k), Boolean.parseBoolean(String.valueOf(v))));
                }
                claims.add(c);
            } catch (Exception ignored) {}
        }
    }
}
