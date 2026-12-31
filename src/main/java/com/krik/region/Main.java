package com.krik.region;

import cn.nukkit.Player;
import cn.nukkit.block.Block;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.command.SimpleCommandMap;
import cn.nukkit.entity.Entity;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.block.BlockPlaceEvent;
import cn.nukkit.event.entity.EntityDamageByEntityEvent;
import cn.nukkit.event.entity.EntityExplodeEvent;
import cn.nukkit.event.player.PlayerCommandPreprocessEvent;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.form.element.ElementButton;
import cn.nukkit.form.element.ElementButtonImageData;
import cn.nukkit.form.element.ElementInput;
import cn.nukkit.form.element.ElementLabel;
import cn.nukkit.form.element.ElementToggle;
import cn.nukkit.form.response.FormResponseCustom;
import cn.nukkit.form.response.FormResponseSimple;
import cn.nukkit.form.window.FormWindowCustom;
import cn.nukkit.form.window.FormWindowSimple;
import cn.nukkit.item.Item;
import cn.nukkit.level.Level;
import cn.nukkit.level.particle.DustParticle;
import cn.nukkit.math.Vector3;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;

import java.io.File;
import java.util.*;

public class Main extends PluginBase implements Listener {

    private Config config;
    private Config messages;
    private Config regionsConfig;

    private final Map<String, RegionData> regions = new LinkedHashMap<>();
    private final Map<UUID, Vector3> pos1Map = new HashMap<>();
    private final Map<UUID, Vector3> pos2Map = new HashMap<>();
    private final Map<UUID, String> posWorldMap = new HashMap<>();

    // Form IDs
    private static final int FORM_MAIN_MENU = 91001;
    private static final int FORM_MANAGE_LIST = 91002;
    private static final int FORM_MANAGE_SINGLE = 91003;
    private static final int FORM_CREATE_REGION = 91004;
    private static final int FORM_MY_REGIONS = 91005;
    private static final int FORM_ADD_RESIDENT = 91006;
    private static final int FORM_REMOVE_RESIDENT = 91007;
    private static final int FORM_ADD_GUEST = 91008;
    private static final int FORM_REMOVE_GUEST = 91009;
    private static final int FORM_FLAGS = 91010;
    private static final int FORM_DELETE_CONFIRM = 91011;

    private final Map<UUID, String> selectedRegionForm = new HashMap<>();
    private final Map<UUID, List<String>> listedRegionsForm = new HashMap<>();

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        setupFiles();
        loadRegions();

        getServer().getPluginManager().registerEvents(this, this);
        getServer().getScheduler().scheduleDelayedTask(this, this::overrideGamemodeCommand, 1);
        getServer().getScheduler().scheduleRepeatingTask(this, this::renderSelections, 10);

        getLogger().info("§aKrikRegion enabled successfully on Nukkit-MOT!");
    }

    @Override
    public void onDisable() {
        saveRegions();
    }

    // ==================== CONFIG & AUTO-SAVE ====================

    private void setupFiles() {
        File cfgFile = new File(getDataFolder(), "config.yml");
        config = new Config(cfgFile, Config.YAML);
        config.setDefault(new LinkedHashMap<String, Object>() {{
            put("wand-item-id", Item.WOODEN_AXE);
            put("particle-step", 0.35);
            put("particle-color-r", 255);
            put("particle-color-g", 255);
            put("particle-color-b", 255);
            put("default-region-limit", 2);
            put("rank-limits.vip", 4);
            put("rank-limits.mvp", 6);
            put("rank-limits.creative", 10);
            put("rank-limits.administer", -1);
            put("default-flags.build", false);
            put("default-flags.interact", false);
            put("default-flags.pvp", false);
            put("default-flags.explosions", false);
        }});
        config.save();

        File msgFile = new File(getDataFolder(), "messages.yml");
        messages = new Config(msgFile, Config.YAML);
        messages.setDefault(new LinkedHashMap<String, Object>() {{
            put("prefix", "§8» §r");
            put("pos1-set", "§fPosition 1 set to §b{x} {y} {z}");
            put("pos2-set", "§fPosition 2 set to §b{x} {y} {z} §7(§b{blocks} §fblocks total§7)");
            put("actionbar-pos1", "§aPos 1: §f{x}, {y}, {z} §7| §eRight-click for Pos 2");
            put("actionbar-pos2", "§aPos 1 & Pos 2 Selected §7(§b{blocks} blocks§7) §7| §eType /rg");
            put("need-pos", "§cSelect Position 1 and Position 2 with Wooden Axe (//wand) first!");
            put("region-exists", "§cA region with that name already exists!");
            put("invalid-name", "§cUse 3-16 letters or numbers for the region name!");
            put("region-overlap", "§cYour selection overlaps with an existing region!");
            put("limit-reached", "§cYou reached your maximum region limit ({limit})!");
            put("region-created", "§aRegion §e{region} §acreated successfully!");
            put("region-deleted", "§cRegion §e{region} §cdeleted!");
            put("resident-added", "§aAdded Resident §e{player} §ato region §b{region}§a!");
            put("resident-removed", "§cRemoved Resident §e{player} §cfrom region §b{region}§c!");
            put("guest-added", "§aAdded Guest §e{player} §ato region §b{region}§a!");
            put("guest-removed", "§cRemoved Guest §e{player} §cfrom region §b{region}§c!");
            put("flags-saved", "§aFlags updated for region §b{region}§a!");
            put("protected-break", "§cYou cannot break blocks in this protected region!");
            put("protected-place", "§cYou cannot place blocks in this protected region!");
            put("protected-interact", "§cYou cannot use chests or switches in this region!");
            put("protected-pvp", "§cPvP is disabled in this region!");
            put("gm-creative", "§fGamemode changed to §dCreative");
            put("gm-survival", "§fGamemode changed to §aSurvival");
            put("gm-no-perm", "§cYou do not have permission to use /gm!");
            put("gm-only-toggle", "§cUse only §e/gm §cto switch between Creative and Survival!");
            put("reloaded", "§aKrikRegion config.yml, messages.yml & regions.yml reloaded!");
        }});
        messages.save();

        File regFile = new File(getDataFolder(), "regions.yml");
        regionsConfig = new Config(regFile, Config.YAML);
        regionsConfig.save();
    }

    private String msg(String key) {
        return messages.getString("prefix", "§8» §r") + messages.getString(key, key);
    }

    private String rawMsg(String key) {
        return messages.getString(key, key);
    }

    private void loadRegions() {
        regions.clear();
        if (!regionsConfig.exists("regions")) return;
        Map<String, Object> map = regionsConfig.getSection("regions").getAllMap();
        for (String name : map.keySet()) {
            String path = "regions." + name + ".";
            String owner = regionsConfig.getString(path + "owner", "");
            String world = regionsConfig.getString(path + "world", "world");
            int minX = regionsConfig.getInt(path + "minX");
            int minY = regionsConfig.getInt(path + "minY");
            int minZ = regionsConfig.getInt(path + "minZ");
            int maxX = regionsConfig.getInt(path + "maxX");
            int maxY = regionsConfig.getInt(path + "maxY");
            int maxZ = regionsConfig.getInt(path + "maxZ");
            List<String> residents = new ArrayList<>(regionsConfig.getStringList(path + "residents"));
            List<String> guests = new ArrayList<>(regionsConfig.getStringList(path + "guests"));
            boolean build = regionsConfig.getBoolean(path + "flags.build", false);
            boolean interact = regionsConfig.getBoolean(path + "flags.interact", false);
            boolean pvp = regionsConfig.getBoolean(path + "flags.pvp", false);
            boolean explosions = regionsConfig.getBoolean(path + "flags.explosions", false);

            regions.put(name.toLowerCase(), new RegionData(
                    name, owner, world, minX, minY, minZ, maxX, maxY, maxZ,
                    residents, guests, build, interact, pvp, explosions
            ));
        }
    }

    private void saveRegions() {
        regionsConfig.set("regions", new LinkedHashMap<>());
        for (RegionData r : regions.values()) {
            String path = "regions." + r.name + ".";
            regionsConfig.set(path + "owner", r.owner);
            regionsConfig.set(path + "world", r.world);
            regionsConfig.set(path + "minX", r.minX);
            regionsConfig.set(path + "minY", r.minY);
            regionsConfig.set(path + "minZ", r.minZ);
            regionsConfig.set(path + "maxX", r.maxX);
            regionsConfig.set(path + "maxY", r.maxY);
            regionsConfig.set(path + "maxZ", r.maxZ);
            regionsConfig.set(path + "residents", r.residents);
            regionsConfig.set(path + "guests", r.guests);
            regionsConfig.set(path + "flags.build", r.build);
            regionsConfig.set(path + "flags.interact", r.interact);
            regionsConfig.set(path + "flags.pvp", r.pvp);
            regionsConfig.set(path + "flags.explosions", r.explosions);
        }
        regionsConfig.save();
    }

    // ==================== OVERRIDE ESSENTIALS /GM & SUGGESTIONS ====================

    private void overrideGamemodeCommand() {
        SimpleCommandMap map = getServer().getCommandMap();
        if (map == null) return;

        List<String> blocked = Arrays.asList(
                "gm", "gamemode", "gms", "gmc", "gma", "gmt",
                "essentials:gm", "essentials:gamemode", "essentials:gms",
                "essentials:gmc", "essentials:gma", "essentials:gmt"
        );

        Map<String, Command> known = map.getCommands();
        for (String name : blocked) {
            Command cmd = known.remove(name);
            if (cmd != null) {
                cmd.unregister(map);
            }
        }

        map.register("krikregion", new GmCommand());
        for (Player p : getServer().getOnlinePlayers().values()) {
            p.sendCommandData();
        }
    }

    private class GmCommand extends Command {
        public GmCommand() {
            super("gm", "Toggle Creative and Survival gamemode", "/gm");
            this.setAliases(new String[0]);
            this.commandParameters.clear();
        }

        @Override
        public boolean execute(CommandSender sender, String label, String[] args) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Players only.");
                return true;
            }
            if (!player.hasPermission("krikregion.gm") && !player.isOp()) {
                player.sendMessage(msg("gm-no-perm"));
                player.sendActionBar(rawMsg("gm-no-perm"));
                return true;
            }
            if (args.length > 0) {
                player.sendMessage(msg("gm-only-toggle"));
                player.sendActionBar(rawMsg("gm-only-toggle"));
                return true;
            }
            toggleGamemode(player);
            return true;
        }
    }

    private void toggleGamemode(Player player) {
        if (player.getGamemode() == Player.CREATIVE) {
            player.setGamemode(Player.SURVIVAL);
            player.sendMessage(msg("gm-survival"));
            player.sendActionBar(rawMsg("gm-survival"));
        } else {
            player.setGamemode(Player.CREATIVE);
            player.sendMessage(msg("gm-creative"));
            player.sendActionBar(rawMsg("gm-creative"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String raw = event.getMessage().trim().toLowerCase();

        if (raw.equals("/gm") || raw.startsWith("/gm ")
                || raw.equals("/gamemode") || raw.startsWith("/gamemode ")
                || raw.equals("/gms") || raw.equals("/gmc") || raw.equals("/gma") || raw.equals("/gmt")
                || raw.startsWith("/essentials:gm") || raw.startsWith("/essentials:gamemode")) {

            event.setCancelled(true);

            if (!player.hasPermission("krikregion.gm") && !player.isOp()) {
                player.sendMessage(msg("gm-no-perm"));
                player.sendActionBar(rawMsg("gm-no-perm"));
                return;
            }

            if (raw.equals("/gm")) {
                toggleGamemode(player);
            } else {
                player.sendMessage(msg("gm-only-toggle"));
                player.sendActionBar(rawMsg("gm-only-toggle"));
            }
        }
    }

    // ==================== WAND POS1 / POS2 & WHITE LINES ====================

    @EventHandler(priority = EventPriority.LOW)
    public void onWandLeftClick(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Item hand = player.getInventory().getItemInHand();
        int wandId = config.getInt("wand-item-id", Item.WOODEN_AXE);

        if (hand.getId() == wandId) {
            event.setCancelled(true);
            Block b = event.getBlock();
            Vector3 pos = new Vector3(b.getFloorX(), b.getFloorY(), b.getFloorZ());

            String oldWorld = posWorldMap.get(player.getUniqueId());
            if (oldWorld != null && !oldWorld.equals(b.getLevel().getName())) {
                pos2Map.remove(player.getUniqueId());
            }

            pos1Map.put(player.getUniqueId(), pos);
            posWorldMap.put(player.getUniqueId(), b.getLevel().getName());

            String chat = msg("pos1-set")
                    .replace("{x}", String.valueOf((int) pos.x))
                    .replace("{y}", String.valueOf((int) pos.y))
                    .replace("{z}", String.valueOf((int) pos.z));
            String bar = rawMsg("actionbar-pos1")
                    .replace("{x}", String.valueOf((int) pos.x))
                    .replace("{y}", String.valueOf((int) pos.y))
                    .replace("{z}", String.valueOf((int) pos.z));

            player.sendMessage(chat);
            player.sendActionBar(bar);
            drawBoxForPlayer(player);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onWandRightClick(PlayerInteractEvent event) {
        if (event.getAction() != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        Item hand = player.getInventory().getItemInHand();
        int wandId = config.getInt("wand-item-id", Item.WOODEN_AXE);

        if (hand.getId() == wandId && event.getBlock() != null) {
            event.setCancelled(true);
            Block b = event.getBlock();
            Vector3 pos = new Vector3(b.getFloorX(), b.getFloorY(), b.getFloorZ());

            String oldWorld = posWorldMap.get(player.getUniqueId());
            if (oldWorld != null && !oldWorld.equals(b.getLevel().getName())) {
                pos1Map.remove(player.getUniqueId());
            }

            pos2Map.put(player.getUniqueId(), pos);
            posWorldMap.put(player.getUniqueId(), b.getLevel().getName());

            Vector3 p1 = pos1Map.getOrDefault(player.getUniqueId(), pos);
            long totalBlocks = calculateBlocks(p1, pos);

            String chat = msg("pos2-set")
                    .replace("{x}", String.valueOf((int) pos.x))
                    .replace("{y}", String.valueOf((int) pos.y))
                    .replace("{z}", String.valueOf((int) pos.z))
                    .replace("{blocks}", String.valueOf(totalBlocks));
            String bar = rawMsg("actionbar-pos2")
                    .replace("{blocks}", String.valueOf(totalBlocks));

            player.sendMessage(chat);
            player.sendActionBar(bar);
            drawBoxForPlayer(player);
        }
    }

    private long calculateBlocks(Vector3 a, Vector3 b) {
        long dx = Math.abs(a.getFloorX() - b.getFloorX()) + 1L;
        long dy = Math.abs(a.getFloorY() - b.getFloorY()) + 1L;
        long dz = Math.abs(a.getFloorZ() - b.getFloorZ()) + 1L;
        return dx * dy * dz;
    }

    private void renderSelections() {
        for (Player player : getServer().getOnlinePlayers().values()) {
            if (pos1Map.containsKey(player.getUniqueId()) || pos2Map.containsKey(player.getUniqueId())) {
                drawBoxForPlayer(player);
            }
        }
    }

    private void drawBoxForPlayer(Player player) {
        UUID uuid = player.getUniqueId();
        String worldName = posWorldMap.get(uuid);
        if (worldName == null || !player.getLevel().getName().equals(worldName)) return;

        Vector3 p1 = pos1Map.get(uuid);
        Vector3 p2 = pos2Map.get(uuid);
        if (p1 == null && p2 == null) return;
        if (p1 == null) p1 = p2;
        if (p2 == null) p2 = p1;

        double minX = Math.min(p1.getFloorX(), p2.getFloorX());
        double minY = Math.min(p1.getFloorY(), p2.getFloorY());
        double minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
        double maxX = Math.max(p1.getFloorX(), p2.getFloorX()) + 1.0;
        double maxY = Math.max(p1.getFloorY(), p2.getFloorY()) + 1.0;
        double maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ()) + 1.0;

        if ((maxX - minX) > 120 || (maxZ - minZ) > 120) return;

        double step = config.getDouble("particle-step", 0.35);
        int r = config.getInt("particle-color-r", 255);
        int g = config.getInt("particle-color-g", 255);
        int b = config.getInt("particle-color-b", 255);
        Level level = player.getLevel();

        for (double x = minX; x <= maxX; x += step) {
            spawnLineDot(level, player, x, minY, minZ, r, g, b);
            spawnLineDot(level, player, x, maxY, minZ, r, g, b);
            spawnLineDot(level, player, x, minY, maxZ, r, g, b);
            spawnLineDot(level, player, x, maxY, maxZ, r, g, b);
        }
        for (double z = minZ; z <= maxZ; z += step) {
            spawnLineDot(level, player, minX, minY, z, r, g, b);
            spawnLineDot(level, player, maxX, minY, z, r, g, b);
            spawnLineDot(level, player, minX, maxY, z, r, g, b);
            spawnLineDot(level, player, maxX, maxY, z, r, g, b);
        }
        for (double y = minY; y <= maxY; y += step) {
            spawnLineDot(level, player, minX, y, minZ, r, g, b);
            spawnLineDot(level, player, maxX, y, minZ, r, g, b);
            spawnLineDot(level, player, minX, y, maxZ, r, g, b);
            spawnLineDot(level, player, maxX, y, maxZ, r, g, b);
        }
    }

    private void spawnLineDot(Level level, Player player, double x, double y, double z, int r, int g, int b) {
        level.addParticle(new DustParticle(new Vector3(x, y, z), r, g, b), player);
    }

    private void clearSelection(Player player) {
        UUID id = player.getUniqueId();
        pos1Map.remove(id);
        pos2Map.remove(id);
        posWorldMap.remove(id);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clearSelection(event.getPlayer());
        selectedRegionForm.remove(event.getPlayer().getUniqueId());
        listedRegionsForm.remove(event.getPlayer().getUniqueId());
    }

    // ==================== /RG COMMAND & MENU ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("rg")) return false;

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("krikregion.admin") && !sender.isOp()) {
                sender.sendMessage(msg("gm-no-perm"));
                return true;
            }
            config.reload();
            messages.reload();
            regionsConfig.reload();
            loadRegions();
            sender.sendMessage(msg("reloaded"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("clear")) {
            clearSelection(player);
            player.sendActionBar("§eSelection lines cleared!");
            return true;
        }

        openMainMenu(player);
        return true;
    }

    private void openMainMenu(Player player) {
        FormWindowSimple form = new FormWindowSimple("Menu", "");
        form.addButton(new ElementButton("Region Management",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_writable.png")));
        form.addButton(new ElementButton("Create Region",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/campfire.png")));
        form.addButton(new ElementButton("My Regions",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_normal.png")));
        form.addButton(new ElementButton("Current Region Info",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/map_empty.png")));
        form.addButton(new ElementButton("Guide",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/knowledge_book.png")));

        player.showFormWindow(form, FORM_MAIN_MENU);
    }

    private void openCreateRegionForm(Player player) {
        UUID id = player.getUniqueId();
        if (!pos1Map.containsKey(id) || !pos2Map.containsKey(id)) {
            player.sendMessage(msg("need-pos"));
            player.sendActionBar(rawMsg("need-pos"));
            return;
        }

        long blocks = calculateBlocks(pos1Map.get(id), pos2Map.get(id));
        FormWindowCustom form = new FormWindowCustom("Create Region");
        form.addElement(new ElementLabel("§fSelected Area: §b" + blocks + " blocks\n§7Enter a unique name for your region:"));
        form.addElement(new ElementInput("Region Name", "e.g. myhouse"));
        player.showFormWindow(form, FORM_CREATE_REGION);
    }

    private void openRegionListForm(Player player, int formId, String title) {
        List<String> owned = getAccessibleRegions(player);
        if (owned.isEmpty()) {
            player.sendMessage("§8» §cYou do not have any regions yet!");
            player.sendActionBar("§cYou do not have any regions yet!");
            return;
        }

        listedRegionsForm.put(player.getUniqueId(), owned);
        FormWindowSimple form = new FormWindowSimple(title, "Select a region:");
        for (String name : owned) {
            RegionData r = regions.get(name.toLowerCase());
            form.addButton(new ElementButton("§l" + r.name + "\n§r§7World: " + r.world + " (" + r.getVolume() + " blocks)",
                    new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_normal.png")));
        }
        player.showFormWindow(form, formId);
    }

    private void openSingleRegionManage(Player player, RegionData r) {
        selectedRegionForm.put(player.getUniqueId(), r.name.toLowerCase());
        String info = "§7Owner: §f" + r.owner + "\n"
                + "§7World: §f" + r.world + "\n"
                + "§7Coords: §b" + r.minX + "," + r.minY + "," + r.minZ + " §7-> §b" + r.maxX + "," + r.maxY + "," + r.maxZ + "\n"
                + "§7Residents: §a" + (r.residents.isEmpty() ? "None" : String.join(", ", r.residents)) + "\n"
                + "§7Guests: §e" + (r.guests.isEmpty() ? "None" : String.join(", ", r.guests));

        FormWindowSimple form = new FormWindowSimple("Manage: " + r.name, info);
        form.addButton(new ElementButton("Add Resident",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/emerald.png")));
        form.addButton(new ElementButton("Remove Resident",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/redstone_dust.png")));
        form.addButton(new ElementButton("Add Guest",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/gold_ingot.png")));
        form.addButton(new ElementButton("Remove Guest",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/iron_ingot.png")));
        form.addButton(new ElementButton("Region Flags",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/repeater.png")));
        form.addButton(new ElementButton("§cDelete Region",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));
        player.showFormWindow(form, FORM_MANAGE_SINGLE);
    }

    private void openFlagsForm(Player player, RegionData r) {
        FormWindowCustom form = new FormWindowCustom("Flags: " + r.name);
        form.addElement(new ElementToggle("Allow Public Build / Break", r.build));
        form.addElement(new ElementToggle("Allow Public Chest / Door Interact", r.interact));
        form.addElement(new ElementToggle("Allow PvP Combat", r.pvp));
        form.addElement(new ElementToggle("Allow TNT / Explosions", r.explosions));
        player.showFormWindow(form, FORM_FLAGS);
    }

    private void openCurrentRegionInfo(Player player) {
        RegionData r = getRegionAt(player.getLevel().getName(), player.getFloorX(), player.getFloorY(), player.getFloorZ());
        if (r == null) {
            player.sendMessage("§8» §eYou are currently in Wilderness (No protected region here).");
            player.sendActionBar("§eWilderness §7(No protected region)");
            return;
        }

        String content = "§fRegion Name: §b" + r.name + "\n"
                + "§fOwner: §a" + r.owner + "\n"
                + "§fResidents: §a" + (r.residents.isEmpty() ? "None" : String.join(", ", r.residents)) + "\n"
                + "§fGuests: §e" + (r.guests.isEmpty() ? "None" : String.join(", ", r.guests)) + "\n"
                + "§fSize: §b" + r.getVolume() + " blocks\n"
                + "§fBounds: §7(" + r.minX + ", " + r.minY + ", " + r.minZ + ") to (" + r.maxX + ", " + r.maxY + ", " + r.maxZ + ")\n\n"
                + "§l§fFlags:\n"
                + "§r§7- Build/Break: " + (r.build ? "§aON" : "§cOFF") + "\n"
                + "§7- Chests/Interact: " + (r.interact ? "§aON" : "§cOFF") + "\n"
                + "§7- PvP: " + (r.pvp ? "§aON" : "§cOFF") + "\n"
                + "§7- Explosions: " + (r.explosions ? "§aON" : "§cOFF");

        FormWindowSimple form = new FormWindowSimple("Current Region Info", content);
        form.addButton(new ElementButton("Close"));
        player.showFormWindow(form);
    }

    private void openGuideForm(Player player) {
        String guide = "§l§bHow to Protect Your Land:\n\n"
                + "§r§e1. Get Wand: §fUse §b//wand §f(Wooden Axe).\n"
                + "§e2. Set Pos 1: §fLeft-click first corner block. White lines appear.\n"
                + "§e3. Set Pos 2: §fRight-click opposite corner block.\n"
                + "§e4. Create Region: §fType §b/rg §fand click §aCreate Region§f.\n"
                + "§e5. Roles: §aResidents §fcan build & open chests. §eGuests §fcan only open chests/doors.";

        FormWindowSimple form = new FormWindowSimple("Guide", guide);
        form.addButton(new ElementButton("Back to Menu"));
        player.showFormWindow(form, 91099);
    }

    @EventHandler
    public void onFormResponse(PlayerFormRespondedEvent event) {
        Player player = event.getPlayer();
        if (event.wasClosed() || event.getResponse() == null) return;

        int id = event.getFormID();

        if (id == 91099) {
            openMainMenu(player);
            return;
        }

        if (id == FORM_MAIN_MENU && event.getResponse() instanceof FormResponseSimple res) {
            switch (res.getClickedButtonId()) {
                case 0 -> openRegionListForm(player, FORM_MANAGE_LIST, "Region Management");
                case 1 -> openCreateRegionForm(player);
                case 2 -> openRegionListForm(player, FORM_MY_REGIONS, "My Regions");
                case 3 -> openCurrentRegionInfo(player);
                case 4 -> openGuideForm(player);
            }
            return;
        }

        if (id == FORM_CREATE_REGION && event.getResponse() instanceof FormResponseCustom res) {
            String rawName = res.getInputResponse(1);
            if (rawName == null || !rawName.matches("[a-zA-Z0-9_]{3,16}")) {
                player.sendMessage(msg("invalid-name"));
                player.sendActionBar(rawMsg("invalid-name"));
                return;
            }
            if (regions.containsKey(rawName.toLowerCase())) {
                player.sendMessage(msg("region-exists"));
                player.sendActionBar(rawMsg("region-exists"));
                return;
            }

            UUID uuid = player.getUniqueId();
            Vector3 p1 = pos1Map.get(uuid);
            Vector3 p2 = pos2Map.get(uuid);
            String world = posWorldMap.get(uuid);
            if (p1 == null || p2 == null || world == null) {
                player.sendMessage(msg("need-pos"));
                return;
            }

            int limit = getPlayerRegionLimit(player);
            if (limit != -1 && countOwnedRegions(player.getName()) >= limit) {
                String txt = msg("limit-reached").replace("{limit}", String.valueOf(limit));
                player.sendMessage(txt);
                player.sendActionBar(rawMsg("limit-reached").replace("{limit}", String.valueOf(limit)));
                return;
            }

            int minX = Math.min(p1.getFloorX(), p2.getFloorX());
            int minY = Math.min(p1.getFloorY(), p2.getFloorY());
            int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
            int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
            int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
            int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

            for (RegionData existing : regions.values()) {
                if (existing.world.equalsIgnoreCase(world) && existing.overlaps(minX, minY, minZ, maxX, maxY, maxZ)) {
                    player.sendMessage(msg("region-overlap"));
                    player.sendActionBar(rawMsg("region-overlap"));
                    return;
                }
            }

            RegionData created = new RegionData(
                    rawName,
                    player.getName(),
                    world,
                    minX, minY, minZ,
                    maxX, maxY, maxZ,
                    new ArrayList<>(),
                    new ArrayList<>(),
                    config.getBoolean("default-flags.build", false),
                    config.getBoolean("default-flags.interact", false),
                    config.getBoolean("default-flags.pvp", false),
                    config.getBoolean("default-flags.explosions", false)
            );

            regions.put(rawName.toLowerCase(), created);
            saveRegions();
            clearSelection(player);

            player.sendMessage(msg("region-created").replace("{region}", rawName));
            player.sendActionBar(rawMsg("region-created").replace("{region}", rawName));
            return;
        }

        if ((id == FORM_MANAGE_LIST || id == FORM_MY_REGIONS) && event.getResponse() instanceof FormResponseSimple res) {
            List<String> list = listedRegionsForm.get(player.getUniqueId());
            if (list == null || res.getClickedButtonId() >= list.size()) return;
            String regKey = list.get(res.getClickedButtonId()).toLowerCase();
            RegionData r = regions.get(regKey);
            if (r != null) {
                openSingleRegionManage(player, r);
            }
            return;
        }

        if (id == FORM_MANAGE_SINGLE && event.getResponse() instanceof FormResponseSimple res) {
            String regKey = selectedRegionForm.get(player.getUniqueId());
            RegionData r = regKey == null ? null : regions.get(regKey);
            if (r == null) return;

            switch (res.getClickedButtonId()) {
                case 0 -> {
                    FormWindowCustom add = new FormWindowCustom("Add Resident: " + r.name);
                    add.addElement(new ElementInput("Resident Name (Can build & open chests)", "Enter player nickname"));
                    player.showFormWindow(add, FORM_ADD_RESIDENT);
                }
                case 1 -> {
                    if (r.residents.isEmpty()) {
                        player.sendMessage("§8» §cThis region has no residents to remove.");
                        return;
                    }
                    FormWindowSimple rem = new FormWindowSimple("Remove Resident: " + r.name, "Click a resident to remove:");
                    for (String m : r.residents) {
                        rem.addButton(new ElementButton(m));
                    }
                    player.showFormWindow(rem, FORM_REMOVE_RESIDENT);
                }
                case 2 -> {
                    FormWindowCustom add = new FormWindowCustom("Add Guest: " + r.name);
                    add.addElement(new ElementInput("Guest Name (Can open chests/doors only)", "Enter player nickname"));
                    player.showFormWindow(add, FORM_ADD_GUEST);
                }
                case 3 -> {
                    if (r.guests.isEmpty()) {
                        player.sendMessage("§8» §cThis region has no guests to remove.");
                        return;
                    }
                    FormWindowSimple rem = new FormWindowSimple("Remove Guest: " + r.name, "Click a guest to remove:");
                    for (String g : r.guests) {
                        rem.addButton(new ElementButton(g));
                    }
                    player.showFormWindow(rem, FORM_REMOVE_GUEST);
                }
                case 4 -> openFlagsForm(player, r);
                case 5 -> {
                    FormWindowSimple del = new FormWindowSimple("Delete " + r.name + "?", "§cAre you sure you want to delete region §e" + r.name + "§c?");
                    del.addButton(new ElementButton("§cYes, Delete"));
                    del.addButton(new ElementButton("Cancel"));
                    player.showFormWindow(del, FORM_DELETE_CONFIRM);
                }
            }
            return;
        }

        if (id == FORM_ADD_RESIDENT && event.getResponse() instanceof FormResponseCustom res) {
            String regKey = selectedRegionForm.get(player.getUniqueId());
            RegionData r = regKey == null ? null : regions.get(regKey);
            String target = res.getInputResponse(0);
            if (r != null && target != null && !target.trim().isEmpty()) {
                String clean = target.trim();
                r.guests.removeIf(g -> g.equalsIgnoreCase(clean));
                if (!r.containsIgnoreCase(r.residents, clean)) {
                    r.residents.add(clean);
                }
                saveRegions();
                player.sendMessage(msg("resident-added").replace("{player}", clean).replace("{region}", r.name));
                player.sendActionBar(rawMsg("resident-added").replace("{player}", clean).replace("{region}", r.name));
            }
            return;
        }

        if (id == FORM_REMOVE_RESIDENT && event.getResponse() instanceof FormResponseSimple res) {
            String regKey = selectedRegionForm.get(player.getUniqueId());
            RegionData r = regKey == null ? null : regions.get(regKey);
            if (r != null && res.getClickedButtonId() < r.residents.size()) {
                String removed = r.residents.remove(res.getClickedButtonId());
                saveRegions();
                player.sendMessage(msg("resident-removed").replace("{player}", removed).replace("{region}", r.name));
                player.sendActionBar(rawMsg("resident-removed").replace("{player}", removed).replace("{region}", r.name));
            }
            return;
        }

        if (id == FORM_ADD_GUEST && event.getResponse() instanceof FormResponseCustom res) {
            String regKey = selectedRegionForm.get(player.getUniqueId());
            RegionData r = regKey == null ? null : regions.get(regKey);
            String target = res.getInputResponse(0);
            if (r != null && target != null && !target.trim().isEmpty()) {
                String clean = target.trim();
                r.residents.removeIf(m -> m.equalsIgnoreCase(clean));
                if (!r.containsIgnoreCase(r.guests, clean)) {
                    r.guests.add(clean);
                }
                saveRegions();
                player.sendMessage(msg("guest-added").replace("{player}", clean).replace("{region}", r.name));
                player.sendActionBar(rawMsg("guest-added").replace("{player}", clean).replace("{region}", r.name));
            }
            return;
        }

        if (id == FORM_REMOVE_GUEST && event.getResponse() instanceof FormResponseSimple res) {
            String regKey = selectedRegionForm.get(player.getUniqueId());
            RegionData r = regKey == null ? null : regions.get(regKey);
            if (r != null && res.getClickedButtonId() < r.guests.size()) {
                String removed = r.guests.remove(res.getClickedButtonId());
                saveRegions();
                player.sendMessage(msg("guest-removed").replace("{player}", removed).replace("{region}", r.name));
                player.sendActionBar(rawMsg("guest-removed").replace("{player}", removed).replace("{region}", r.name));
            }
            return;
        }

        if (id == FORM_FLAGS && event.getResponse() instanceof FormResponseCustom res) {
            String regKey = selectedRegionForm.get(player.getUniqueId());
            RegionData r = regKey == null ? null : regions.get(regKey);
            if (r != null) {
                r.build = res.getToggleResponse(0);
                r.interact = res.getToggleResponse(1);
                r.pvp = res.getToggleResponse(2);
                r.explosions = res.getToggleResponse(3);
                saveRegions();
                player.sendMessage(msg("flags-saved").replace("{region}", r.name));
                player.sendActionBar(rawMsg("flags-saved").replace("{region}", r.name));
            }
            return;
        }

        if (id == FORM_DELETE_CONFIRM && event.getResponse() instanceof FormResponseSimple res) {
            if (res.getClickedButtonId() == 0) {
                String regKey = selectedRegionForm.get(player.getUniqueId());
                RegionData r = regKey == null ? null : regions.remove(regKey);
                if (r != null) {
                    saveRegions();
                    player.sendMessage(msg("region-deleted").replace("{region}", r.name));
                    player.sendActionBar(rawMsg("region-deleted").replace("{region}", r.name));
                }
            }
        }
    }

    // ==================== PROTECTION & FLAGS LISTENERS ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreakProtect(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block b = event.getBlock();
        RegionData r = getRegionAt(b.getLevel().getName(), b.getFloorX(), b.getFloorY(), b.getFloorZ());
        if (r != null && !r.build && !r.canBuild(player)) {
            event.setCancelled(true);
            player.sendActionBar(rawMsg("protected-break"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlaceProtect(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Block b = event.getBlock();
        RegionData r = getRegionAt(b.getLevel().getName(), b.getFloorX(), b.getFloorY(), b.getFloorZ());
        if (r != null && !r.build && !r.canBuild(player)) {
            event.setCancelled(true);
            player.sendActionBar(rawMsg("protected-place"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractProtect(PlayerInteractEvent event) {
        if (event.getBlock() == null) return;
        Player player = event.getPlayer();
        if (player.getInventory().getItemInHand().getId() == config.getInt("wand-item-id", Item.WOODEN_AXE)) return;

        Block b = event.getBlock();
        RegionData r = getRegionAt(b.getLevel().getName(), b.getFloorX(), b.getFloorY(), b.getFloorZ());
        if (r != null && !r.interact && !r.canInteract(player)) {
            event.setCancelled(true);
            player.sendActionBar(rawMsg("protected-interact"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvPProtect(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        Entity damager = event.getDamager();
        if (!(victim instanceof Player) || !(damager instanceof Player attacker)) return;

        RegionData r = getRegionAt(victim.getLevel().getName(), victim.getFloorX(), victim.getFloorY(), victim.getFloorZ());
        if (r != null && !r.pvp && !attacker.hasPermission("krikregion.admin")) {
            event.setCancelled(true);
            attacker.sendActionBar(rawMsg("protected-pvp"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplodeProtect(EntityExplodeEvent event) {
        event.getBlockList().removeIf(b -> {
            RegionData r = getRegionAt(b.getLevel().getName(), b.getFloorX(), b.getFloorY(), b.getFloorZ());
            return r != null && !r.explosions;
        });
    }

    // ==================== HELPER METHODS & DATA CLASS ====================

    private RegionData getRegionAt(String world, int x, int y, int z) {
        for (RegionData r : regions.values()) {
            if (r.world.equalsIgnoreCase(world) && r.contains(x, y, z)) {
                return r;
            }
        }
        return null;
    }

    private List<String> getAccessibleRegions(Player player) {
        List<String> list = new ArrayList<>();
        boolean admin = player.hasPermission("krikregion.admin") || player.isOp();
        for (RegionData r : regions.values()) {
            if (admin || r.owner.equalsIgnoreCase(player.getName())) {
                list.add(r.name);
            }
        }
        return list;
    }

    private int countOwnedRegions(String playerName) {
        int count = 0;
        for (RegionData r : regions.values()) {
            if (r.owner.equalsIgnoreCase(playerName)) count++;
        }
        return count;
    }

    private int getPlayerRegionLimit(Player player) {
        if (player.isOp() || player.hasPermission("krikregion.unlimited") || player.hasPermission("krikregion.admin")) {
            return -1;
        }
        int maxLimit = config.getInt("default-region-limit", 2);
        if (config.exists("rank-limits")) {
            Map<String, Object> ranks = config.getSection("rank-limits").getAllMap();
            for (String rank : ranks.keySet()) {
                if (player.hasPermission("krikregion.limit." + rank.toLowerCase())) {
                    int val = config.getInt("rank-limits." + rank, maxLimit);
                    if (val == -1) return -1;
                    if (val > maxLimit) maxLimit = val;
                }
            }
        }
        return maxLimit;
    }

    private static class RegionData {
        final String name;
        final String owner;
        final String world;
        final int minX, minY, minZ, maxX, maxY, maxZ;
        final List<String> residents;
        final List<String> guests;
        boolean build;
        boolean interact;
        boolean pvp;
        boolean explosions;

        RegionData(String name, String owner, String world,
                   int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                   List<String> residents, List<String> guests,
                   boolean build, boolean interact, boolean pvp, boolean explosions) {
            this.name = name;
            this.owner = owner;
            this.world = world;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.residents = residents;
            this.guests = guests;
            this.build = build;
            this.interact = interact;
            this.pvp = pvp;
            this.explosions = explosions;
        }

        boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }

        boolean overlaps(int oMinX, int oMinY, int oMinZ, int oMaxX, int oMaxY, int oMaxZ) {
            return this.minX <= oMaxX && this.maxX >= oMinX
                    && this.minY <= oMaxY && this.maxY >= oMinY
                    && this.minZ <= oMaxZ && this.maxZ >= oMinZ;
        }

        long getVolume() {
            return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }

        boolean containsIgnoreCase(List<String> list, String name) {
            for (String s : list) {
                if (s.equalsIgnoreCase(name)) return true;
            }
            return false;
        }

        boolean canBuild(Player player) {
            if (player.isOp() || player.hasPermission("krikregion.admin")) return true;
            if (owner.equalsIgnoreCase(player.getName())) return true;
            return containsIgnoreCase(residents, player.getName());
        }

        boolean canInteract(Player player) {
            if (canBuild(player)) return true;
            return containsIgnoreCase(guests, player.getName());
        }
    }
}
