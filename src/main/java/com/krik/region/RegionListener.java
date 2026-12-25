package com.krik.region;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

public class RegionListener implements Listener {

    private final KrikRegion plugin;

    public RegionListener(KrikRegion plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("krikregion.bypass")) return;

        String region = plugin.getRegionAt(event.getBlock().getLocation());
        if (region != null) {
            event.setCancelled(true);
            player.sendMessage(ChatColor.RED + "You cannot break blocks in region: " + region);
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("krikregion.bypass")) return;

        String region = plugin.getRegionAt(event.getBlock().getLocation());
        if (region != null) {
            event.setCancelled(true);
            player.sendMessage(ChatColor.RED + "You cannot place blocks in region: " + region);
        }
    }

    @EventHandler
    public void onPvP(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player victim && event.getDamager() instanceof Player attacker) {
            if (attacker.hasPermission("krikregion.bypass")) return;

            String region = plugin.getRegionAt(victim.getLocation());
            if (region != null) {
                event.setCancelled(true);
                attacker.sendMessage(ChatColor.RED + "PvP is disabled in region: " + region);
            }
        }
    }
}
