package com.minxsmp.smartclaimgui;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.*;

public class ClaimBorderVisualizer {

    private final Map<UUID, Set<Location>> shownFakeBlocks = new HashMap<>();

    public void showClaimBorder(Player p, ClaimManager.Claim c, int baseY, boolean conflict) {
        World w = Bukkit.getWorld(c.world);
        if (w == null) return;

        // Overlap / Conflict = REDSTONE_ORE (कोने) और NETHERRACK (किनारे)
        // Normal Claim       = GLOWSTONE (कोने) और GOLD_BLOCK (किनारे)
        Material cornerMat = conflict ? Material.REDSTONE_ORE : Material.GLOWSTONE;
        Material edgeMat = conflict ? Material.NETHERRACK : Material.GOLD_BLOCK;

        // बिल्कुल एक ही सीधा Y-लेवल (flat & straight line)
        int y = Math.min(w.getMaxHeight() - 1, Math.max(w.getMinHeight(), baseY));

        int[][] corners = {
                {c.minX, c.minZ}, {c.minX, c.maxZ},
                {c.maxX, c.minZ}, {c.maxX, c.maxZ}
        };
        for (int[] pt : corners) {
            sendFakeBlock(p, new Location(w, pt[0], y, pt[1]), cornerMat);
        }

        int step = Math.max(2, (Math.max(c.maxX - c.minX, c.maxZ - c.minZ) > 30) ? 4 : 2);
        for (int x = c.minX + 1; x < c.maxX; x += step) {
            sendFakeBlock(p, new Location(w, x, y, c.minZ), edgeMat);
            sendFakeBlock(p, new Location(w, x, y, c.maxZ), edgeMat);
        }
        for (int z = c.minZ + 1; z < c.maxZ; z += step) {
            sendFakeBlock(p, new Location(w, c.minX, y, z), edgeMat);
            sendFakeBlock(p, new Location(w, c.maxX, y, z), edgeMat);
        }
    }

    public void sendFakeBlock(Player p, Location loc, Material mat) {
        Location blockLoc = loc.getBlock().getLocation();
        p.sendBlockChange(blockLoc, mat.createBlockData());
        shownFakeBlocks.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>()).add(blockLoc);
    }

    public void clearFakeBlocks(Player p) {
        Set<Location> blocks = shownFakeBlocks.remove(p.getUniqueId());
        if (blocks == null) return;
        for (Location loc : blocks) {
            if (loc.getWorld() != null) {
                p.sendBlockChange(loc, loc.getBlock().getBlockData());
            }
        }
    }

    public boolean hasFakeBlocks(Player p) {
        Set<Location> blocks = shownFakeBlocks.get(p.getUniqueId());
        return blocks != null && !blocks.isEmpty();
    }

    public void removePlayer(UUID id) {
        shownFakeBlocks.remove(id);
    }
}
