package com.minxsmp.smartclaimgui;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class SmartClaimExpansion extends PlaceholderExpansion {

    private final SmartClaimPlugin plugin;

    public SmartClaimExpansion(SmartClaimPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "smartclaim";
    }

    @Override
    public @NotNull String getAuthor() {
        return "MinxSMP";
    }

    @Override
    public @NotNull String getVersion() {
        return "2.5.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null) return "";
        ClaimManager cm = plugin.getClaimManager();
        Player p = offlinePlayer.getPlayer();

        switch (params.toLowerCase()) {
            case "blocks", "remaining" -> {
                return String.valueOf(cm.getRemainingBlocks(offlinePlayer.getUniqueId()));
            }
            case "total_blocks", "total" -> {
                return String.valueOf(cm.getClaimBlocks(offlinePlayer.getUniqueId()));
            }
            case "used_blocks", "used" -> {
                return String.valueOf(cm.getUsedBlocks(offlinePlayer.getUniqueId()));
            }
            case "name" -> {
                if (p == null) return "Wilderness";
                ClaimManager.Claim c = cm.getClaimAt(p.getLocation());
                return c != null ? c.name : "Wilderness";
            }
            case "owner" -> {
                if (p == null) return "None";
                ClaimManager.Claim c = cm.getClaimAt(p.getLocation());
                return c != null ? cm.ownerName(c.owner) : "None";
            }
            case "area", "size" -> {
                if (p == null) return "0";
                ClaimManager.Claim c = cm.getClaimAt(p.getLocation());
                return c != null ? String.valueOf(c.area()) : "0";
            }
            case "playtime" -> {
                return plugin.getPlaytimeManager().getFormattedPlaytime(offlinePlayer.getUniqueId());
            }
        }
        return null;
    }
}
