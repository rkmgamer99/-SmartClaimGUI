package com.minxsmp.smartclaimgui;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class ClaimPlaceholder extends PlaceholderExpansion {

    private final SmartClaimPlugin plugin;
    private final ClaimManager claimManager;
    private final PlaytimeManager playtimeManager;

    public ClaimPlaceholder(SmartClaimPlugin plugin, ClaimManager claimManager, PlaytimeManager playtimeManager) {
        this.plugin = plugin;
        this.claimManager = claimManager;
        this.playtimeManager = playtimeManager;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "smartclaim";
    }

    @Override
    public @NotNull String getAuthor() {
        return "minx_gamer";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.0.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null) return "";

        Player player = offlinePlayer.getPlayer();

        return switch (params.toLowerCase()) {
            case "name" -> {
                if (player == null) yield "Wilderness";
                ClaimManager.Claim claim = claimManager.getClaimAt(player.getLocation());
                yield claim != null ? claim.name : "Wilderness";
            }
            case "owner" -> {
                if (player == null) yield "None";
                ClaimManager.Claim claim = claimManager.getClaimAt(player.getLocation());
                yield claim != null ? claimManager.ownerName(claim.owner) : "None";
            }
            case "blocks" -> String.valueOf(claimManager.getRemainingBlocks(offlinePlayer.getUniqueId()));
            case "total_blocks" -> String.valueOf(claimManager.getClaimBlocks(offlinePlayer.getUniqueId()));
            case "playtime" -> playtimeManager.getFormattedPlaytime(offlinePlayer.getUniqueId());
            default -> null;
        };
    }
}
