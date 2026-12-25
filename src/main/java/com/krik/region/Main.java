package com.krik.region;

import cn.nukkit.Player;
import cn.nukkit.utils.Config;
import cn.nukkit.utils.TextFormat;
import java.io.File;
import cn.nukkit.block.Block;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.block.BlockPlaceEvent;
import cn.nukkit.event.entity.EntityDamageByEntityEvent;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.form.element.ElementButton;
import cn.nukkit.form.element.ElementInput;
import cn.nukkit.form.element.ElementLabel;
import cn.nukkit.form.element.ElementToggle;
import cn.nukkit.form.response.FormResponseCustom;
import cn.nukkit.form.response.FormResponseSimple;
import cn.nukkit.form.window.FormWindowCustom;
import cn.nukkit.form.window.FormWindowSimple;
import cn.nukkit.item.Item;
import cn.nukkit.level.Location;
import cn.nukkit.level.Position;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import cn.nukkit.utils.TextFormat;
import java.io.File;
import java.util.*;

public class Main extends PluginBase implements Listener {

    private Config regionsConfig;
    private Config messages;
    private final Map<String, Position> pos1Map = new HashMap<>();
    private final Map<String, Position> pos2Map = new HashMap<>();
    private final Map<String, String> selectedRegion = new HashMap<>();
    private final Map<String, List<String>> listedRegions = new HashMap<>();

    private static final String PREFIX = "§l§6KrikCraft §r§8» §r";
    private static final int MAX_REGIONS_PER_PLAYER = 3;
    private static final int MAX_REGION_SIZE = 100;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
                this.saveDefaultConfig();
        this.saveResource("messages.yml", false);
        this.messages = new Config(new File(this.getDataFolder(), "messages.yml"), Config.YAML);
        regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("§aKrikRegion (GamePE Style) enabled successfully!");
    }
    public String getMsg(String key) {
        String prefix = this.getConfig().getString("prefix", "&6&lKrikCraft &8» &r");
        String text = this.messages.getString(key, "&cMessage not found: " + key);
        return TextFormat.colorize('&', prefix + text);
    }
    @Override
    public void onDisable() {
        if (regionsConfig != null) {
            regionsConfig.save();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(PREFIX + "§cWork only in game.");
            return true;
        }

        Player player = (Player) sender;

        if (args.length == 0 || args[0].equalsIgnoreCase("menu")) {
            openMainMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "pos1":
                setPos1(player, player.getPosition());
                break;

            case "pos2":
                setPos2(player, player.getPosition());
                break;

            case "wand":
                player.getInventory().addItem(Item.get(Item.WOODEN_AXE, 0, 1));
                player.sendMessage(PREFIX + "§aYou received Wand! Left-click to Pos1 and Right-click to Pos2.");
                break;

            case "create":
                if (args.length < 2) {
                    openCreateMenu(player);
                } else {
                    createRegion(player, args[1]);
                }
                break;

            case "delete":
            case "remove":
                if (args.length < 2) {
                    player.sendMessage(PREFIX + "§cUse: /rg delete <regionName>");
                } else {
                    deleteRegion(player, args[1]);
                }
                break;

            case "addmember":
                if (args.length < 3) {
                    player.sendMessage(PREFIX + "§cUse: /rg addmember <regionName> <player>");
                } else {
                    addMember(player, args[1], args[2]);
                }
                break;

            case "removemember":
                if (args.length < 3) {
                    player.sendMessage(PREFIX + "§cUse: /rg removemember <regionName> <player>");
                } else {
                    removeMember(player, args[1], args[2]);
                }
                break;

            case "list":
                openMyRegionsMenu(player);
                break;

            default:
                openMainMenu(player);
                break;
        }
        return true;
    }

    // ==================== GAMEPE STYLE UI MENUS ====================

    private void openMainMenu(Player player) {
        String name = player.getName();
        String p1 = pos1Map.containsKey(name) ? formatPos(pos1Map.get(name)) : "§cNot Set";
        String p2 = pos2Map.containsKey(name) ? formatPos(pos2Map.get(name)) : "§cNot Set";

        FormWindowSimple form = new FormWindowSimple(
                "§l§0Region Protection Menu",
                "§7Portect your area:\n" +
                "§ePos 1: §f" + p1 + "\n" +
                "§ePos 2: §f" + p2
        );

        form.addButton(new ElementButton("§l§2Set Position 1\n§r§8Apni current location mark karein"));
        form.addButton(new ElementButton("§l§2Set Position 2\n§r§8Doosra corner mark karein"));
        form.addButton(new ElementButton("§l§1Create Region\n§r§8Naya region claim karein"));
        form.addButton(new ElementButton("§l§6My Regions\n§r§8Manage your regions"));
        form.addButton(new ElementButton("§l§5Get Region Wand\n§r§8Wooden Axe se pos set karein"));
        form.addButton(new ElementButton("§l§cClose Menu"));

        player.showFormWindow(form);
    }

    private void openCreateMenu(Player player) {
        String name = player.getName();
        if (!pos1Map.containsKey(name) || !pos2Map.containsKey(name)) {
            player.sendMessage(PREFIX + "§cFirst select pos1 and pos2!");
            return;
        }

        FormWindowCustom form = new FormWindowCustom("§l§0Create New Region");
        form.addElement(new ElementLabel("§7Pos 1: §e" + formatPos(pos1Map.get(name)) + "\n§7Pos 2: §e" + formatPos(pos2Map.get(name))));
        form.addElement(new ElementInput("§lRegion Name:", "like: myhome"));
        player.showFormWindow(form);
    }

    private void openMyRegionsMenu(Player player) {
        List<String> owned = getPlayerRegions(player);
        listedRegions.put(player.getName(), owned);

        FormWindowSimple form = new FormWindowSimple(
                "§l§0My Regions (" + owned.size() + ")",
                owned.isEmpty() ? "§cYou didn't created rg." : "§7Select a region to manage:"
        );

        for (String rg : owned) {
            String world = regionsConfig.getString("regions." + rg + ".world", "world");
            form.addButton(new ElementButton("§l§9" + rg + "\n§r§8World: " + world));
        }
        form.addButton(new ElementButton("§l§cBack"));

        player.showFormWindow(form);
    }

    private void openManageRegionMenu(Player player, String rgName) {
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(PREFIX + "§cThis rg didn't exist.");
            return;
        }

        selectedRegion.put(player.getName(), rgName);
        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        List<String> members = regionsConfig.getStringList("regions." + rgName + ".members");
        boolean pvp = regionsConfig.getBoolean("regions." + rgName + ".pvp", false);
        boolean interact = regionsConfig.getBoolean("regions." + rgName + ".interact", false);

        String memberText = members.isEmpty() ? "None" : String.join(", ", members);

        FormWindowSimple form = new FormWindowSimple(
                "§l§0Manage: " + rgName,
                "§7Owner: §e" + owner + "\n" +
                "§7Members: §a" + memberText + "\n" +
                "§7PvP: " + (pvp ? "§aON" : "§cOFF") + " §8| §7Chest/Door: " + (interact ? "§aON" : "§cOFF")
        );

        form.addButton(new ElementButton("§l§2Add Member\n§r§8Dost ko permission dein"));
        form.addButton(new ElementButton("§l§eRemove Member\n§r§8Member ko hatayein"));
        form.addButton(new ElementButton("§l§3Region Flags\n§r§8PvP aur Chest settings"));
        form.addButton(new ElementButton("§l§1Teleport to Region\n§r§8Region par teleport hon"));
        form.addButton(new ElementButton("§l§4Delete Region\n§r§8Hamesha ke liye delete karein"));
        form.addButton(new ElementButton("§l§cBack"));

        player.showFormWindow(form);
    }

    private void openAddMemberMenu(Player player, String rgName) {
        FormWindowCustom form = new FormWindowCustom("§l§0Add Member - " + rgName);
        form.addElement(new ElementInput("§lPlayer Ka Exact Naam Likhein:", "PlayerName"));
        player.showFormWindow(form);
    }

    private void openRemoveMemberMenu(Player player, String rgName) {
        FormWindowCustom form = new FormWindowCustom("§l§0Remove Member - " + rgName);
        form.addElement(new ElementInput("§lHatane Wale Player Ka Naam:", "PlayerName"));
        player.showFormWindow(form);
    }

    private void openFlagsMenu(Player player, String rgName) {
        boolean pvp = regionsConfig.getBoolean("regions." + rgName + ".pvp", false);
        boolean interact = regionsConfig.getBoolean("regions." + rgName + ".interact", false);

        FormWindowCustom form = new FormWindowCustom("§l§0Region Flags - " + rgName);
        form.addElement(new ElementToggle("§lPvP Allow (Ladai ON/OFF)", pvp));
        form.addElement(new ElementToggle("§lPublic Chest & Doors Allow", interact));
        player.showFormWindow(form);
    }

    // ==================== FORM RESPONSE HANDLER ====================

    @EventHandler
    public void onFormResponse(PlayerFormRespondedEvent event) {
        if (event.wasClosed() || event.getResponse() == null) return;

        Player player = event.getPlayer();
        String pName = player.getName();

        if (event.getWindow() instanceof FormWindowSimple) {
            FormWindowSimple window = (FormWindowSimple) event.getWindow();
            FormResponseSimple response = (FormResponseSimple) event.getResponse();
            String title = window.getTitle();
            int btn = response.getClickedButtonId();

            if (title.equals("§l§0Region Protection Menu")) {
                switch (btn) {
                    case 0:
                        setPos1(player, player.getPosition());
                        break;
                    case 1:
                        setPos2(player, player.getPosition());
                        break;
                    case 2:
                        openCreateMenu(player);
                        break;
                    case 3:
                        openMyRegionsMenu(player);
                        break;
                    case 4:
                        player.getInventory().addItem(Item.get(Item.WOODEN_AXE, 0, 1));
                        player.sendMessage(PREFIX + "§aRegion Wand (Wooden Axe) mil gayi hai!");
                        break;
                }
            } else if (title.startsWith("§l§0My Regions")) {
                List<String> owned = listedRegions.getOrDefault(pName, Collections.emptyList());
                if (btn < owned.size()) {
                    openManageRegionMenu(player, owned.get(btn));
                } else {
                    openMainMenu(player);
                }
            } else if (title.startsWith("§l§0Manage: ")) {
                String rgName = selectedRegion.get(pName);
                if (rgName == null) return;

                switch (btn) {
                    case 0:
                        openAddMemberMenu(player, rgName);
                        break;
                    case 1:
                        openRemoveMemberMenu(player, rgName);
                        break;
                    case 2:
                        openFlagsMenu(player, rgName);
                        break;
                    case 3:
                        teleportToRegion(player, rgName);
                        break;
                    case 4:
                        deleteRegion(player, rgName);
                        break;
                    case 5:
                        openMyRegionsMenu(player);
                        break;
                }
            }
        } else if (event.getWindow() instanceof FormWindowCustom) {
            FormWindowCustom window = (FormWindowCustom) event.getWindow();
            FormResponseCustom response = (FormResponseCustom) event.getResponse();
            String title = window.getTitle();

            if (title.equals("§l§0Create New Region")) {
                String rgName = response.getInputResponse(1);
                if (rgName != null && !rgName.trim().isEmpty()) {
                    createRegion(player, rgName.trim());
                } else {
                    player.sendMessage(PREFIX + "§cRegion ka valid naam likhein!");
                }
            } else if (title.startsWith("§l§0Add Member - ")) {
                String rgName = selectedRegion.get(pName);
                String target = response.getInputResponse(0);
                if (rgName != null && target != null && !target.trim().isEmpty()) {
                    addMember(player, rgName, target.trim());
                }
            } else if (title.startsWith("§l§0Remove Member - ")) {
                String rgName = selectedRegion.get(pName);
                String target = response.getInputResponse(0);
                if (rgName != null && target != null && !target.trim().isEmpty()) {
                    removeMember(player, rgName, target.trim());
                }
            } else if (title.startsWith("§l§0Region Flags - ")) {
                String rgName = selectedRegion.get(pName);
                if (rgName != null && regionsConfig.exists("regions." + rgName)) {
                    boolean pvp = response.getToggleResponse(0);
                    boolean interact = response.getToggleResponse(1);
                    regionsConfig.set("regions." + rgName + ".pvp", pvp);
                    regionsConfig.set("regions." + rgName + ".interact", interact);
                    regionsConfig.save();
                    player.sendMessage(PREFIX + "§aRegion §e" + rgName + " §aki settings save ho gayi hain!");
                }
            }
        }
    }

    // ==================== REGION LOGIC ====================

    private void setPos1(Player player, Position pos) {
        pos1Map.put(player.getName(), pos.clone());
        player.sendMessage(PREFIX + "§aPosition 1 set: §e" + formatPos(pos));
    }

    private void setPos2(Player player, Position pos) {
        pos2Map.put(player.getName(), pos.clone());
        player.sendMessage(PREFIX + "§aPosition 2 set: §e" + formatPos(pos));
    }

    private void createRegion(Player player, String rawName) {
        String pName = player.getName();
        String rgName = rawName.toLowerCase().replaceAll("[^a-z0-9_]", "");

        if (rgName.isEmpty()) {
            player.sendMessage(PREFIX + "§cSirf letters aur numbers ka naam rakhein!");
            return;
        }

        if (!pos1Map.containsKey(pName) || !pos2Map.containsKey(pName)) {
            player.sendMessage(PREFIX + "§cPehle /rg pos1 aur /rg pos2 set karein!");
            return;
        }

        if (regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(PREFIX + "§cIs naam ka region pehle se bana hua hai!");
            return;
        }

        if (!isAdmin(player) && getPlayerRegions(player).size() >= MAX_REGIONS_PER_PLAYER) {
            player.sendMessage(PREFIX + "§cAap maximum " + MAX_REGIONS_PER_PLAYER + " regions hi bana sakte hain!");
            return;
        }

        Position p1 = pos1Map.get(pName);
        Position p2 = pos2Map.get(pName);

        if (!p1.getLevel().getFolderName().equals(p2.getLevel().getFolderName())) {
            player.sendMessage(PREFIX + "§cPos 1 aur Pos 2 ek hi world mein hone chahiye!");
            return;
        }

        int minX = Math.min(p1.getFloorX(), p2.getFloorX());
        int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
        int minY = 0;
        int maxY = 320;
        int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
        int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

        if (!isAdmin(player) && ((maxX - minX) > MAX_REGION_SIZE || (maxZ - minZ) > MAX_REGION_SIZE)) {
            player.sendMessage(PREFIX + "§cRegion bahut bada hai! Max size: " + MAX_REGION_SIZE + "x" + MAX_REGION_SIZE);
            return;
        }

        String world = p1.getLevel().getFolderName();

        if (isOverlapping(world, minX, maxX, minZ, maxZ)) {
            player.sendMessage(PREFIX + "§cYeh jagah kisi doosre ke region se takra (overlap) rahi hai!");
            return;
        }

        String path = "regions." + rgName;
        regionsConfig.set(path + ".owner", pName);
        regionsConfig.set(path + ".world", world);
        regionsConfig.set(path + ".minX", minX);
        regionsConfig.set(path + ".maxX", maxX);
        regionsConfig.set(path + ".minY", minY);
        regionsConfig.set(path + ".maxY", maxY);
        regionsConfig.set(path + ".minZ", minZ);
        regionsConfig.set(path + ".maxZ", maxZ);
        regionsConfig.set(path + ".members", new ArrayList<String>());
        regionsConfig.set(path + ".pvp", false);
        regionsConfig.set(path + ".interact", false);
        regionsConfig.save();

        pos1Map.remove(pName);
        pos2Map.remove(pName);

        player.sendMessage(PREFIX + "§aRegion §e" + rgName + " §asafaltapurvak protect ho gaya hai! (Full height protected)");
    }

    private void deleteRegion(Player player, String rgName) {
        rgName = rgName.toLowerCase();
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(PREFIX + "§cRegion nahi mila!");
            return;
        }

        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        if (!owner.equalsIgnoreCase(player.getName()) && !isAdmin(player)) {
            player.sendMessage(PREFIX + "§cSirf owner hi is region ko delete kar sakta hai!");
            return;
        }

        regionsConfig.remove("regions." + rgName);
        regionsConfig.save();
        player.sendMessage(PREFIX + "§aRegion §e" + rgName + " §adelete kar diya gaya hai.");
    }

    private void addMember(Player player, String rgName, String target) {
        rgName = rgName.toLowerCase();
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(PREFIX + "§cRegion nahi mila!");
            return;
        }

        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        if (!owner.equalsIgnoreCase(player.getName()) && !isAdmin(player)) {
            player.sendMessage(PREFIX + "§cSirf owner hi member add kar sakta hai!");
            return;
        }

        List<String> members = regionsConfig.getStringList("regions." + rgName + ".members");
        for (String m : members) {
            if (m.equalsIgnoreCase(target)) {
                player.sendMessage(PREFIX + "§e" + target + " §cpehle se member hai!");
                return;
            }
        }

        members.add(target);
        regionsConfig.set("regions." + rgName + ".members", members);
        regionsConfig.save();
        player.sendMessage(PREFIX + "§a" + target + " ko region §e" + rgName + " §amein add kar diya gaya!");
    }

    private void removeMember(Player player, String rgName, String target) {
        rgName = rgName.toLowerCase();
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(PREFIX + "§cRegion nahi mila!");
            return;
        }

        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        if (!owner.equalsIgnoreCase(player.getName()) && !isAdmin(player)) {
            player.sendMessage(PREFIX + "§cSirf owner hi member hata sakta hai!");
            return;
        }

        List<String> members = regionsConfig.getStringList("regions." + rgName + ".members");
        boolean removed = members.removeIf(m -> m.equalsIgnoreCase(target));

        if (!removed) {
            player.sendMessage(PREFIX + "§c" + target + " is region ka member nahi hai.");
            return;
        }

        regionsConfig.set("regions." + rgName + ".members", members);
        regionsConfig.save();
        player.sendMessage(PREFIX + "§a" + target + " ko region §e" + rgName + " §ase hata diya gaya!");
    }

    private void teleportToRegion(Player player, String rgName) {
        String world = regionsConfig.getString("regions." + rgName + ".world");
        if (getServer().getLevelByName(world) == null) {
            player.sendMessage(PREFIX + "§cWorld load nahi hai!");
            return;
        }
        int x = (regionsConfig.getInt("regions." + rgName + ".minX") + regionsConfig.getInt("regions." + rgName + ".maxX")) / 2;
        int z = (regionsConfig.getInt("regions." + rgName + ".minZ") + regionsConfig.getInt("regions." + rgName + ".maxZ")) / 2;
        int y = getServer().getLevelByName(world).getHighestBlockAt(x, z) + 1;

        player.teleport(new Location(x + 0.5, y, z + 0.5, getServer().getLevelByName(world)));
        player.sendMessage(PREFIX + "§aAap region §e" + rgName + " §apar teleport ho gaye hain!");
    }

    // ==================== PROTECTION EVENTS ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();

        if (player.getInventory().getItemInHand().getId() == Item.WOODEN_AXE) {
            event.setCancelled(true);
            setPos1(player, block.getLocation());
            return;
        }

        String rg = getRegionAt(block.getLocation());
        if (rg != null && !canBuild(player, rg)) {
            event.setCancelled(true);
            player.sendMessage(PREFIX + "§cYeh area §e" + rg + " §cprotected hai! Aap yahan block nahi tod sakte.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();

        String rg = getRegionAt(block.getLocation());
        if (rg != null && !canBuild(player, rg)) {
            event.setCancelled(true);
            player.sendMessage(PREFIX + "§cYeh area §e" + rg + " §cprotected hai! Aap yahan block nahi laga sakte.");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (block == null) return;

        if (event.getItem() != null && event.getItem().getId() == Item.WOODEN_AXE) {
            if (event.getAction() == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
                event.setCancelled(true);
                setPos1(player, block.getLocation());
                return;
            } else if (event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                setPos2(player, block.getLocation());
                return;
            }
        }

        String rg = getRegionAt(block.getLocation());
        if (rg != null && !canBuild(player, rg)) {
            boolean allowInteract = regionsConfig.getBoolean("regions." + rg + ".interact", false);
            if (!allowInteract) {
                event.setCancelled(true);
                player.sendMessage(PREFIX + "§cYeh region §e" + rg + " §cprotected hai!");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvP(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player) || !(event.getDamager() instanceof Player)) return;

        Player victim = (Player) event.getEntity();
        String rg = getRegionAt(victim.getLocation());
        if (rg != null) {
            boolean allowPvp = regionsConfig.getBoolean("regions." + rg + ".pvp", false);
            if (!allowPvp) {
                event.setCancelled(true);
                ((Player) event.getDamager()).sendMessage(PREFIX + "§cIs region mein PvP band (OFF) hai!");
            }
        }
    }

    // ==================== HELPERS ====================

    private String getRegionAt(Position pos) {
        if (!regionsConfig.exists("regions")) return null;
        String world = pos.getLevel().getFolderName();
        int x = pos.getFloorX();
        int z = pos.getFloorZ();

        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String rgWorld = regionsConfig.getString("regions." + rg + ".world");
            if (!world.equals(rgWorld)) continue;

            int minX = regionsConfig.getInt("regions." + rg + ".minX");
            int maxX = regionsConfig.getInt("regions." + rg + ".maxX");
            int minZ = regionsConfig.getInt("regions." + rg + ".minZ");
            int maxZ = regionsConfig.getInt("regions." + rg + ".maxZ");

            if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
                return rg;
            }
        }
        return null;
    }

    private boolean isOverlapping(String world, int minX, int maxX, int minZ, int maxZ) {
        if (!regionsConfig.exists("regions")) return false;
        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            if (!world.equals(regionsConfig.getString("regions." + rg + ".world"))) continue;
            int rMinX = regionsConfig.getInt("regions." + rg + ".minX");
            int rMaxX = regionsConfig.getInt("regions." + rg + ".maxX");
            int rMinZ = regionsConfig.getInt("regions." + rg + ".minZ");
            int rMaxZ = regionsConfig.getInt("regions." + rg + ".maxZ");

            if (minX <= rMaxX && maxX >= rMinX && minZ <= rMaxZ && maxZ >= rMinZ) {
                return true;
            }
        }
        return false;
    }

    private boolean canBuild(Player player, String rg) {
        if (isAdmin(player)) return true;
        String owner = regionsConfig.getString("regions." + rg + ".owner", "");
        if (owner.equalsIgnoreCase(player.getName())) return true;

        for (String member : regionsConfig.getStringList("regions." + rg + ".members")) {
            if (member.equalsIgnoreCase(player.getName())) return true;
        }
        return false;
    }

    private List<String> getPlayerRegions(Player player) {
        List<String> list = new ArrayList<>();
        if (!regionsConfig.exists("regions")) return list;
        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String owner = regionsConfig.getString("regions." + rg + ".owner", "");
            if (owner.equalsIgnoreCase(player.getName()) || isAdmin(player)) {
                list.add(rg);
            }
        }
        return list;
    }

    private boolean isAdmin(Player player) {
        return player.isOp() || player.hasPermission("krikregion.admin");
    }

    private String formatPos(Position pos) {
        return pos.getFloorX() + ", " + pos.getFloorY() + ", " + pos.getFloorZ();
    }
}
