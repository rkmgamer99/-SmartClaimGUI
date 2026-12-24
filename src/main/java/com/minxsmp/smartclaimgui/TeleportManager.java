package com.minxsmp.smartclaimgui;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class TeleportManager {

    private final SmartClaimPlugin plugin;
    private final Map<UUID, BukkitTask> pendingTeleports = new HashMap<>();

    public TeleportManager(SmartClaimPlugin plugin) {
        this.plugin = plugin;
    }

    public void startTeleport(Player player, Location target) {
        cancelTeleport(player);

        final int totalSeconds = plugin.getConfig().getInt("teleport.countdown-seconds", 5);
        final Location startLoc = player.getLocation().clone();

        final float[] pitches = {0.8f, 1.1f, 1.4f, 1.7f, 2.0f};
        final int[] remaining = {totalSeconds};

        player.sendMessage("§aTeleporting in §e" + totalSeconds + " §aseconds... Don't move!");

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline()) {
                cancelTeleport(player);
                return;
            }

            if (plugin.getConfig().getBoolean("teleport.cancel-on-move", true)) {
                Location cur = player.getLocation();
                if (cur.getBlockX() != startLoc.getBlockX()
                        || cur.getBlockY() != startLoc.getBlockY()
                        || cur.getBlockZ() != startLoc.getBlockZ()) {
                    player.sendTitle("§cCancelled!", "§7You moved during teleport", 0, 25, 10);
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.7f);
                    cancelTeleport(player);
                    return;
                }
            }

            if (remaining[0] > 0) {
                int stepIndex = Math.min(totalSeconds - remaining[0], pitches.length - 1);
                float pitch = pitches[Math.max(0, stepIndex)];

                player.sendTitle("§e" + remaining[0], "§7Teleporting in " + remaining[0] + "s...", 0, 22, 5);
                player.sendActionBar("§aTeleporting in §e" + remaining[0] + "s §8• §7Don't move!");
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, pitch);
                remaining[0]--;
            } else {
                cancelTeleport(player);
                player.teleport(target);
                player.sendTitle("§aTeleported!", "§7Welcome to your claim", 5, 25, 10);
                player.playSound(target, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
                player.playSound(target, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.5f);
            }
        }, 0L, 20L);

        pendingTeleports.put(player.getUniqueId(), task);
    }

    public void cancelTeleport(Player player) {
        BukkitTask task = pendingTeleports.remove(player.getUniqueId());
        if (task != null) {
            task.cancel();
        }
    }
}
