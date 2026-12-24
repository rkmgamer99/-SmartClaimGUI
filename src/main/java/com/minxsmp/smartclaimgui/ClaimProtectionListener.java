package com.minxsmp.smartclaimgui;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleDamageEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;

public class ClaimProtectionListener implements Listener {

    private final SmartClaimPlugin plugin;

    public ClaimProtectionListener(SmartClaimPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean canBypass(Player p, ClaimManager.Claim c) {
        if (p == null || c == null) return true;
        return p.hasPermission("smartclaim.admin") || c.owner.equals(p.getUniqueId()) || c.trusted.contains(p.getUniqueId());
    }

    private void deny(Player p, String msg) {
        p.sendActionBar(ChatColor.RED + msg);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.5f, 1.2f);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getBlock().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;

        Material mat = e.getBlock().getType();
        if (mat == Material.SPAWNER || mat == Material.BEACON || mat == Material.DRAGON_EGG) {
            if (!c.getFlag("special-block-break", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot break special blocks in this claim!");
            }
            return;
        }

        if (!c.getFlag("block-break", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot break blocks in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getBlock().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;

        if (!c.getFlag("block-place", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot place blocks in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK && e.getAction() != Action.PHYSICAL) return;
        Block b = e.getClickedBlock();
        if (b == null) return;

        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(b.getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;

        Material mat = b.getType();
        String name = mat.name();

        if (name.contains("CHEST") || name.contains("BARREL") || name.contains("SHULKER")
                || name.contains("FURNACE") || name.contains("SMOKER") || name.contains("HOPPER")
                || name.contains("DROPPER") || name.contains("DISPENSER") || name.contains("BREWING")) {
            if (!c.getFlag("chests", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot open containers in this claim!");
            }
        } else if (name.contains("DOOR") && !name.contains("TRAPDOOR")) {
            if (!c.getFlag("doors", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot use doors in this claim!");
            }
        } else if (name.contains("FENCE_GATE")) {
            if (!c.getFlag("gates", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot use fence gates in this claim!");
            }
        } else if (name.contains("TRAPDOOR")) {
            if (!c.getFlag("trapdoors", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot use trapdoors in this claim!");
            }
        } else if (mat == Material.LEVER) {
            if (!c.getFlag("levers", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot use levers in this claim!");
            }
        } else if (name.contains("BUTTON")) {
            if (!c.getFlag("buttons", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot use buttons in this claim!");
            }
        } else if (name.contains("PRESSURE_PLATE") || name.contains("REPEATER")
                || name.contains("COMPARATOR") || name.contains("DAYLIGHT")) {
            if (!c.getFlag("redstone", false)) {
                e.setCancelled(true);
                if (e.getAction() != Action.PHYSICAL) deny(e.getPlayer(), "You cannot use redstone here!");
            }
        } else if (!c.getFlag("use", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot interact here!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getRightClicked().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;

        Entity ent = e.getRightClicked();
        if (ent instanceof Villager) {
            if (!c.getFlag("villager-trade", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot trade with villagers in this claim!");
            }
        } else if (ent instanceof ItemFrame || ent instanceof GlowItemFrame) {
            if (!c.getFlag("item-frames", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot touch item frames in this claim!");
            }
        } else if (ent instanceof ArmorStand) {
            if (!c.getFlag("armor-stands", false)) {
                e.setCancelled(true);
                deny(e.getPlayer(), "You cannot use armor stands in this claim!");
            }
        } else if (!c.getFlag("interact-entities", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot interact with entities here!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getRightClicked().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;
        if (!c.getFlag("armor-stands", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot edit armor stands in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getItem().getLocation());
        if (c == null || canBypass(p, c)) return;
        if (!c.getFlag("item-pickup", true)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getPlayer().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;
        if (!c.getFlag("item-drop", true)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot drop items in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getBlock().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;
        if (!c.getFlag("buckets", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot use buckets in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getBlock().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;
        if (!c.getFlag("buckets", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot use buckets in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getTo() == null) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getTo());
        if (c == null || canBypass(e.getPlayer(), c)) return;

        if (e.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL && !c.getFlag("ender-pearl", true)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "Ender pearls are disabled in this claim!");
        } else if (e.getCause() == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT && !c.getFlag("chorus-fruit", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "Chorus fruit is disabled in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityBlockForm(EntityBlockFormEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getBlock().getLocation());
        if (c == null || canBypass(p, c)) return;
        if (e.getNewState().getType() == Material.FROSTED_ICE && !c.getFlag("frost-walker", false)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent e) {
        if (!(e.getEntered() instanceof Player p)) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getVehicle().getLocation());
        if (c == null || canBypass(p, c)) return;
        if (!c.getFlag("vehicles", false)) {
            e.setCancelled(true);
            deny(p, "You cannot use vehicles in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleDamage(VehicleDamageEvent e) {
        if (!(e.getAttacker() instanceof Player p)) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getVehicle().getLocation());
        if (c == null || canBypass(p, c)) return;
        if (!c.getFlag("vehicles", false)) {
            e.setCancelled(true);
            deny(p, "You cannot break vehicles in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        if (!(e.getRemover() instanceof Player p)) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getEntity().getLocation());
        if (c == null || canBypass(p, c)) return;
        if (!c.getFlag("item-frames", false)) {
            e.setCancelled(true);
            deny(p, "You cannot break item frames/paintings in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        if (e.getPlayer() == null) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getEntity().getLocation());
        if (c == null || canBypass(e.getPlayer(), c)) return;
        if (!c.getFlag("item-frames", false)) {
            e.setCancelled(true);
            deny(e.getPlayer(), "You cannot place item frames/paintings in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMoveEntry(PlayerMoveEvent e) {
        if (e.getTo() == null) return;
        if (e.getFrom().getBlockX() == e.getTo().getBlockX() && e.getFrom().getBlockZ() == e.getTo().getBlockZ()) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getTo());
        if (c == null || canBypass(e.getPlayer(), c)) return;

        if (c.banned.contains(e.getPlayer().getUniqueId()) || !c.getFlag("entry", true)) {
            Location back = e.getFrom();
            e.setTo(back);
            deny(e.getPlayer(), "You are not allowed to enter this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvP(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player p) attacker = p;
        else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) attacker = p;
        if (attacker == null) return;

        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(victim.getLocation());
        if (c == null) return;
        if (!c.getFlag("pvp", false)) {
            e.setCancelled(true);
            deny(attacker, "PvP is disabled in this claim!");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> {
            ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(b.getLocation());
            if (c == null) return false;
            if (e.getEntity() instanceof Creeper || e.getEntity() instanceof Wither || e.getEntity() instanceof Ghast) {
                return !c.getFlag("mob-griefing", false);
            }
            return !c.getFlag("explosions", false);
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> {
            ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(b.getLocation());
            return c != null && !c.getFlag("explosions", false);
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFireSpread(BlockSpreadEvent e) {
        if (e.getSource().getType() != Material.FIRE) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getBlock().getLocation());
        if (c != null && !c.getFlag("fire-spread", false)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent e) {
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getBlock().getLocation());
        if (c != null && !c.getFlag("fire-spread", false)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobSpawn(CreatureSpawnEvent e) {
        if (!(e.getEntity() instanceof Monster)) return;
        if (e.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER) return;
        ClaimManager.Claim c = plugin.getClaimManager().getClaimAt(e.getLocation());
        if (c != null && !c.getFlag("mobs", false)) {
            e.setCancelled(true);
        }
    }
}
