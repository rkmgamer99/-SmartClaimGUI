package com.minxsmp.smartclaimgui;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class TeleportManager {

    private final SmartClaimPlugin plugin;
    private final Map<UUID, BukkitRunnable> activeTasks = new HashMap<>();
    private final Map<UUID, Location> startLocations = new HashMap<>();

    public TeleportManager(SmartClaimPlugin plugin) {
        this.plugin = plugin;
    }

    public void startClaimTeleport(Player player, ClaimManager.Claim claim) {
        cancel(player.getUniqueId());

        int seconds = Math.max(1, plugin.getConfig().getInt("teleport.warmup-seconds", 5));
        startLocations.put(player.getUniqueId(), player.getLocation().clone());

        BukkitRunnable task = new BukkitRunnable() {
            int remaining = seconds;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel(player.getUniqueId());
                    return;
                }

                if (remaining > 0) {
                    // RTP-style "tang-tang" rising pitch sound
                    float pitch = 0.8f + (seconds - remaining) * 0.15f;
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, Math.min(2.0f, pitch));
                    player.sendActionBar(Component.text("§eTeleporting to §a" + claim.name + " §ein §c" + remaining + "s§e... Don't move!"));
                    player.showTitle(Title.title(
                            Component.text("§e§lCLAIM TP"),
                            Component.text("§fTeleporting in §c" + remaining + "s"),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO)
                    ));
                    remaining--;
                } else {
                    Location dest = claim.tpLocation != null ? claim.tpLocation.clone() : null;
                    if (dest != null && dest.getWorld() != null) {
                        player.teleport(dest);
                        player.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.2f);
                        player.playSound(dest, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.6f);
                        player.sendMessage("§aTeleported to claim §e" + claim.name + "§a!");
                    } else {
                        player.sendMessage("§cTeleport location is invalid.");
                    }
                    activeTasks.remove(player.getUniqueId());
                    startLocations.remove(player.getUniqueId());
                    cancel();
                }
            }
        };

        activeTasks.put(player.getUniqueId(), task);
        task.runTaskTimer(plugin, 0L, 20L);
    }

    public void checkMoveCancel(Player player, Location to) {
        if (!plugin.getConfig().getBoolean("teleport.cancel-on-move", true)) return;
        Location from = startLocations.get(player.getUniqueId());
        if (from == null || to == null || to.getWorld() == null || !from.getWorld().equals(to.getWorld())) return;

        if (from.distanceSquared(to) > 0.35) {
            cancel(player.getUniqueId());
            player.sendMessage("§cTeleport cancelled because you moved!");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.6f);
        }
    }

    public void cancel(UUID uuid) {
        BukkitRunnable task = activeTasks.remove(uuid);
        if (task != null) task.cancel();
        startLocations.remove(uuid);
    }
}
