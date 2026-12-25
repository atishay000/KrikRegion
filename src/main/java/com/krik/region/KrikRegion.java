package com.krik.region;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class KrikRegion extends JavaPlugin implements CommandExecutor {

    private final Map<UUID, Location> pos1Map = new HashMap<>();
    private final Map<UUID, Location> pos2Map = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (getCommand("kregion") != null) {
            getCommand("kregion").setExecutor(this);
        }
        getServer().getPluginManager().registerEvents(new RegionListener(this), this);
        getLogger().info("KrikRegion enabled!");
    }

    public String getRegionAt(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        ConfigurationSection regions = getConfig().getConfigurationSection("regions");
        if (regions == null) return null;

        String worldName = loc.getWorld().getName();
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();

        for (String name : regions.getKeys(false)) {
            String path = "regions." + name + ".";
            if (!worldName.equals(getConfig().getString(path + "world"))) continue;

            int minX = getConfig().getInt(path + "minX");
            int minY = getConfig().getInt(path + "minY");
            int minZ = getConfig().getInt(path + "minZ");
            int maxX = getConfig().getInt(path + "maxX");
            int maxY = getConfig().getInt(path + "maxY");
            int maxZ = getConfig().getInt(path + "maxZ");

            if (x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ) {
                return name;
            }
        }
        return null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use this command.");
            return true;
        }

        if (args.length == 0) {
            player.sendMessage(ChatColor.YELLOW + "Usage: /rg <pos1|pos2|create|delete|list>");
            return true;
        }

        String sub = args[0].toLowerCase();
        UUID uuid = player.getUniqueId();

        switch (sub) {
            case "pos1" -> {
                pos1Map.put(uuid, player.getLocation().getBlock().getLocation());
                player.sendMessage(ChatColor.GREEN + "Position 1 set!");
            }
            case "pos2" -> {
                pos2Map.put(uuid, player.getLocation().getBlock().getLocation());
                player.sendMessage(ChatColor.GREEN + "Position 2 set!");
            }
            case "create" -> {
                if (args.length < 2) {
                    player.sendMessage(ChatColor.RED + "Usage: /rg create <name>");
                    return true;
                }
                Location p1 = pos1Map.get(uuid);
                Location p2 = pos2Map.get(uuid);
                if (p1 == null || p2 == null || !p1.getWorld().equals(p2.getWorld())) {
                    player.sendMessage(ChatColor.RED + "Set both pos1 and pos2 in the same world first!");
                    return true;
                }
                String name = args[1].toLowerCase();
                String path = "regions." + name + ".";
                getConfig().set(path + "world", p1.getWorld().getName());
                getConfig().set(path + "minX", Math.min(p1.getBlockX(), p2.getBlockX()));
                getConfig().set(path + "minY", Math.min(p1.getBlockY(), p2.getBlockY()));
                getConfig().set(path + "minZ", Math.min(p1.getBlockZ(), p2.getBlockZ()));
                getConfig().set(path + "maxX", Math.max(p1.getBlockX(), p2.getBlockX()));
                getConfig().set(path + "maxY", Math.max(p1.getBlockY(), p2.getBlockY()));
                getConfig().set(path + "maxZ", Math.max(p1.getBlockZ(), p2.getBlockZ()));
                saveConfig();
                player.sendMessage(ChatColor.GREEN + "Region '" + name + "' created!");
            }
            case "delete" -> {
                if (args.length < 2) {
                    player.sendMessage(ChatColor.RED + "Usage: /rg delete <name>");
                    return true;
                }
                String name = args[1].toLowerCase();
                if (!getConfig().contains("regions." + name)) {
                    player.sendMessage(ChatColor.RED + "Region not found.");
                    return true;
                }
                getConfig().set("regions." + name, null);
                saveConfig();
                player.sendMessage(ChatColor.YELLOW + "Region '" + name + "' deleted.");
            }
            case "list" -> {
                ConfigurationSection sec = getConfig().getConfigurationSection("regions");
                if (sec == null || sec.getKeys(false).isEmpty()) {
                    player.sendMessage(ChatColor.YELLOW + "No regions created yet.");
                } else {
                    player.sendMessage(ChatColor.GREEN + "Regions: " + String.join(", ", sec.getKeys(false)));
                }
            }
            default -> player.sendMessage(ChatColor.YELLOW + "Usage: /rg <pos1|pos2|create|delete|list>");
        }
        return true;
    }
}
