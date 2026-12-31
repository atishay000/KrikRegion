package com.krik.region;

import cn.nukkit.Player;
import cn.nukkit.Server;
import cn.nukkit.block.Block;
import cn.nukkit.block.BlockID;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.entity.Entity;
import cn.nukkit.entity.mob.EntityMob;
import cn.nukkit.entity.passive.EntityAnimal;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.block.BlockBurnEvent;
import cn.nukkit.event.block.BlockIgniteEvent;
import cn.nukkit.event.block.BlockPlaceEvent;
import cn.nukkit.event.entity.EntityDamageByEntityEvent;
import cn.nukkit.event.entity.EntityDamageEvent;
import cn.nukkit.event.entity.EntityExplodeEvent;
import cn.nukkit.event.entity.EntitySpawnEvent;
import cn.nukkit.event.inventory.InventoryPickupItemEvent;
import cn.nukkit.event.player.PlayerDropItemEvent;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerQuitEvent;
import cn.nukkit.form.element.ElementButton;
import cn.nukkit.form.element.ElementButtonImageData;
import cn.nukkit.form.element.ElementDropdown;
import cn.nukkit.form.element.ElementInput;
import cn.nukkit.form.element.ElementLabel;
import cn.nukkit.form.element.ElementToggle;
import cn.nukkit.form.response.FormResponseCustom;
import cn.nukkit.form.response.FormResponseSimple;
import cn.nukkit.form.window.FormWindowCustom;
import cn.nukkit.form.window.FormWindowSimple;
import cn.nukkit.item.Item;
import cn.nukkit.level.Level;
import cn.nukkit.level.Position;
import cn.nukkit.math.Vector3;
import cn.nukkit.nbt.NBTIO;
import cn.nukkit.nbt.tag.CompoundTag;
import cn.nukkit.network.protocol.BlockEntityDataPacket;
import cn.nukkit.network.protocol.UpdateBlockPacket;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;
import cn.nukkit.utils.TextFormat;

import java.io.File;
import java.nio.ByteOrder;
import java.util.*;

public class Main extends PluginBase implements Listener {

    private Config regionsConfig;
    private Config messages;

    private final Map<String, RegionData> regions = new LinkedHashMap<>();
    private final Map<UUID, Position> pos1Map = new HashMap<>();
    private final Map<UUID, Position> pos2Map = new HashMap<>();
    private final Map<UUID, Vector3> activeBoxOrigin = new HashMap<>();
    private final Map<UUID, Long> wandCooldown = new HashMap<>();
    private final Map<UUID, Long> warnCooldown = new HashMap<>();

    // Form IDs
    private static final int FORM_MAIN = 48100;
    private static final int FORM_CREATE = 48101;
    private static final int FORM_MANAGE_LIST = 48102;
    private static final int FORM_MANAGE_SINGLE = 48103;
    private static final int FORM_ADD_RESIDENT = 48104;
    private static final int FORM_ADD_GUEST = 48105;
    private static final int FORM_REMOVE_MEMBER = 48106;
    private static final int FORM_FLAGS = 48107;
    private static final int FORM_TRANSFER = 48108;
    private static final int FORM_DELETE_CONFIRM = 48109;
    private static final int FORM_MY_REGIONS = 48110;

    // Session tracking for open forms
    private final Map<UUID, String> selectedRegion = new HashMap<>();
    private final Map<UUID, List<String>> formListCache = new HashMap<>();

    private static final String[] FLAG_KEYS = {
            "pvp", "block-break", "block-place", "chest", "interact",
            "explosion", "item-drop", "item-pickup", "mob-spawn",
            "damage-animals", "fall-damage", "fire"
    };

    private static final String[] FLAG_LABELS = {
            "PvP Combat", "Block Break", "Block Place", "Open Chests & Containers",
            "Interact (Doors, Buttons, Levers)", "Explosions (TNT / Creepers)",
            "Item Drop", "Item Pickup", "Hostile Mob Spawning",
            "Damage Passive Animals", "Fall Damage", "Fire Spread & Ignite"
    };

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveResource("messages.yml", false);
        messages = new Config(new File(getDataFolder(), "messages.yml"), Config.YAML);
        regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);

        loadRegions();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info(TextFormat.GREEN + "KrikRegion enabled! Loaded " + regions.size() + " regions.");
    }

    @Override
    public void onDisable() {
        saveRegions();
    }

    private String msg(String key) {
        String raw = messages.getString(key, key);
        return TextFormat.colorize('&', raw);
    }

    private void sendBottomWarning(Player player, String key) {
        long now = System.currentTimeMillis();
        if (now - warnCooldown.getOrDefault(player.getUniqueId(), 0L) < 700) return;
        warnCooldown.put(player.getUniqueId(), now);
        player.sendActionBar(msg(key), 1, 25, 1);
    }

    // ==================== DATA STORAGE ====================

    private void loadRegions() {
        regions.clear();
        for (String name : regionsConfig.getKeys(false)) {
            String path = name + ".";
            String owner = regionsConfig.getString(path + "owner", "");
            String world = regionsConfig.getString(path + "world", "world");
            int minX = regionsConfig.getInt(path + "minX");
            int minY = regionsConfig.getInt(path + "minY");
            int minZ = regionsConfig.getInt(path + "minZ");
            int maxX = regionsConfig.getInt(path + "maxX");
            int maxY = regionsConfig.getInt(path + "maxY");
            int maxZ = regionsConfig.getInt(path + "maxZ");

            RegionData r = new RegionData(name, owner, world, minX, minY, minZ, maxX, maxY, maxZ);
            for (String res : regionsConfig.getStringList(path + "residents")) {
                r.residents.add(res.toLowerCase());
            }
            for (String gst : regionsConfig.getStringList(path + "guests")) {
                r.guests.add(gst.toLowerCase());
            }
            for (String flag : FLAG_KEYS) {
                r.flags.put(flag, regionsConfig.getBoolean(path + "flags." + flag, getDefaultFlag(flag)));
            }
            regions.put(name.toLowerCase(), r);
        }
    }

    private void saveRegions() {
        regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);
        for (RegionData r : regions.values()) {
            String path = r.name + ".";
            regionsConfig.set(path + "owner", r.owner);
            regionsConfig.set(path + "world", r.world);
            regionsConfig.set(path + "minX", r.minX);
            regionsConfig.set(path + "minY", r.minY);
            regionsConfig.set(path + "minZ", r.minZ);
            regionsConfig.set(path + "maxX", r.maxX);
            regionsConfig.set(path + "maxY", r.maxY);
            regionsConfig.set(path + "maxZ", r.maxZ);
            regionsConfig.set(path + "residents", new ArrayList<>(r.residents));
            regionsConfig.set(path + "guests", new ArrayList<>(r.guests));
            for (String flag : FLAG_KEYS) {
                regionsConfig.set(path + "flags." + flag, r.getFlag(flag));
            }
        }
        regionsConfig.save();
    }

    private boolean getDefaultFlag(String flag) {
        return getConfig().getBoolean("default-flags." + flag,
                flag.equals("item-drop") || flag.equals("item-pickup") || flag.equals("mob-spawn") || flag.equals("fall-damage"));
    }

    private int getMaxRegions(Player player) {
        if (player.isOp() || player.hasPermission("krikregion.unlimited") || player.hasPermission("krikregion.admin")) {
            return -1;
        }
        int max = getConfig().getInt("default-region-limit", 2);
        if (getConfig().isSection("rank-limits")) {
            for (String rank : getConfig().getSection("rank-limits").getKeys(false)) {
                if (player.hasPermission("krikregion.limit." + rank.toLowerCase())) {
                    int val = getConfig().getInt("rank-limits." + rank);
                    if (val == -1) return -1;
                    if (val > max) max = val;
                }
            }
        }
        return max;
    }

    private int getPlayerRegionCount(String playerName) {
        int count = 0;
        for (RegionData r : regions.values()) {
            if (r.owner.equalsIgnoreCase(playerName)) count++;
        }
        return count;
    }

    private RegionData getRegionAt(Position pos) {
        if (pos == null || pos.getLevel() == null) return null;
        String w = pos.getLevel().getFolderName();
        int x = pos.getFloorX();
        int y = pos.getFloorY();
        int z = pos.getFloorZ();
        for (RegionData r : regions.values()) {
            if (r.world.equalsIgnoreCase(w)
                    && x >= r.minX && x <= r.maxX
                    && y >= r.minY && y <= r.maxY
                    && z >= r.minZ && z <= r.maxZ) {
                return r;
            }
        }
        return null;
    }

    private boolean overlapsExisting(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (RegionData r : regions.values()) {
            if (!r.world.equalsIgnoreCase(world)) continue;
            if (minX <= r.maxX && maxX >= r.minX
                    && minY <= r.maxY && maxY >= r.minY
                    && minZ <= r.maxZ && maxZ >= r.minZ) {
                return true;
            }
        }
        return false;
    }

    // ==================== 3D WHITE WIREFRAME SELECTION BOX ====================

    private void setPos1(Player player, Block block) {
        if (block == null) return;
        Position pos = block.getLocation();
        pos1Map.put(player.getUniqueId(), pos);
        int total = calculateTotalBlocks(player.getUniqueId());
        String text = msg("pos1-set")
                .replace("{x}", String.valueOf(pos.getFloorX()))
                .replace("{y}", String.valueOf(pos.getFloorY()))
                .replace("{z}", String.valueOf(pos.getFloorZ()))
                .replace("{blocks}", String.valueOf(total));
        player.sendMessage(text);
        updateSelectionBox(player);
    }

    private void setPos2(Player player, Block block) {
        if (block == null) return;
        Position pos = block.getLocation();
        pos2Map.put(player.getUniqueId(), pos);
        int total = calculateTotalBlocks(player.getUniqueId());
        String text = msg("pos2-set")
                .replace("{x}", String.valueOf(pos.getFloorX()))
                .replace("{y}", String.valueOf(pos.getFloorY()))
                .replace("{z}", String.valueOf(pos.getFloorZ()))
                .replace("{blocks}", String.valueOf(total));
        player.sendMessage(text);
        updateSelectionBox(player);
    }

    private int calculateTotalBlocks(UUID uuid) {
        Position p1 = pos1Map.get(uuid);
        Position p2 = pos2Map.get(uuid);
        if (p1 == null || p2 == null || p1.getLevel() != p2.getLevel()) return 1;
        int dx = Math.abs(p1.getFloorX() - p2.getFloorX()) + 1;
        int dy = Math.abs(p1.getFloorY() - p2.getFloorY()) + 1;
        int dz = Math.abs(p1.getFloorZ() - p2.getFloorZ()) + 1;
        return dx * dy * dz;
    }

    private void updateSelectionBox(Player player) {
        UUID uuid = player.getUniqueId();
        Position p1 = pos1Map.get(uuid);
        Position p2 = pos2Map.get(uuid);
        if (p1 == null) return;
        if (p2 == null || p2.getLevel() != p1.getLevel()) p2 = p1;

        clearSelectionBox(player);

        int minX = Math.min(p1.getFloorX(), p2.getFloorX());
        int minY = Math.min(p1.getFloorY(), p2.getFloorY());
        int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
        int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
        int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
        int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

        int sizeX = (maxX - minX) + 1;
        int sizeY = (maxY - minY) + 1;
        int sizeZ = (maxZ - minZ) + 1;

        // Place hidden Structure Block underground at minX, minZ so only 3D wireframe shows
        int sbX = minX;
        int sbY = Math.max(1, minY - 2);
        int sbZ = minZ;

        UpdateBlockPacket ubp = new UpdateBlockPacket();
        ubp.x = sbX;
        ubp.y = sbY;
        ubp.z = sbZ;
        ubp.flags = UpdateBlockPacket.FLAG_NETWORK;
        ubp.blockRuntimeId = Block.get(BlockID.STRUCTURE_BLOCK).getRuntimeId();
        player.dataPacket(ubp);

        try {
            CompoundTag tag = new CompoundTag()
                    .putString("id", "StructureBlock")
                    .putInt("x", sbX)
                    .putInt("y", sbY)
                    .putInt("z", sbZ)
                    .putByte("isMovable", 1)
                    .putByte("showBoundingBox", 1)
                    .putByte("showboundingbox", 1)
                    .putInt("xStructureOffset", minX - sbX)
                    .putInt("yStructureOffset", minY - sbY)
                    .putInt("zStructureOffset", minZ - sbZ)
                    .putInt("xStructureSize", sizeX)
                    .putInt("yStructureSize", sizeY)
                    .putInt("zStructureSize", sizeZ)
                    .putInt("data", 5);

            BlockEntityDataPacket bedp = new BlockEntityDataPacket();
            bedp.x = sbX;
            bedp.y = sbY;
            bedp.z = sbZ;
            bedp.namedTag = NBTIO.write(tag, ByteOrder.LITTLE_ENDIAN, true);
            player.dataPacket(bedp);

            activeBoxOrigin.put(uuid, new Vector3(sbX, sbY, sbZ));
        } catch (Exception ignored) {
        }
    }

    private void clearSelectionBox(Player player) {
        Vector3 old = activeBoxOrigin.remove(player.getUniqueId());
        if (old != null && player.getLevel() != null) {
            player.getLevel().sendBlocks(new Player[]{player}, new Vector3[]{old});
        }
    }

    // ==================== COMMANDS ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("rg")) return false;

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("krikregion.admin") && !sender.isOp()) {
                sender.sendMessage(msg("no-permission"));
                return true;
            }
            reloadConfig();
            messages = new Config(new File(getDataFolder(), "messages.yml"), Config.YAML);
            loadRegions();
            sender.sendMessage(msg("reloaded"));
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage(TextFormat.RED + "This command can only be used in-game.");
            return true;
        }

        Player player = (Player) sender;

        if (args.length > 0) {
            String sub = args[0].toLowerCase();
            if (sub.equals("pos1")) {
                setPos1(player, player.getLevel().getBlock(player.floor()));
                return true;
            }
            if (sub.equals("pos2")) {
                setPos2(player, player.getLevel().getBlock(player.floor()));
                return true;
            }
            if (sub.equals("clear")) {
                pos1Map.remove(player.getUniqueId());
                pos2Map.remove(player.getUniqueId());
                clearSelectionBox(player);
                player.sendMessage(msg("selection-cleared"));
                return true;
            }
            if (sub.equals("info")) {
                openCurrentRegionInfo(player);
                return true;
            }
        }

        openMainMenu(player);
        return true;
    }

    // ==================== GAMEPE STYLE FORMS ====================

    private void openMainMenu(Player player) {
        FormWindowSimple form = new FormWindowSimple(msg("menu-title"), "");
        form.addButton(new ElementButton(msg("btn-region-management"),
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_writable.png")));
        form.addButton(new ElementButton(msg("btn-create-region"),
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/campfire.png")));
        form.addButton(new ElementButton(msg("btn-my-regions"),
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_normal.png")));
        form.addButton(new ElementButton(msg("btn-current-info"),
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/empty_map.png")));
        form.addButton(new ElementButton(msg("btn-guide"),
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/knowledge_book.png")));
        player.showFormWindow(form, FORM_MAIN);
    }

    private void openCreateRegionForm(Player player) {
        UUID uuid = player.getUniqueId();
        Position p1 = pos1Map.get(uuid);
        Position p2 = pos2Map.get(uuid);
        if (p1 == null || p2 == null || p1.getLevel() != p2.getLevel()) {
            player.sendMessage(msg("select-positions-first"));
            return;
        }

        int max = getMaxRegions(player);
        int current = getPlayerRegionCount(player.getName());
        if (max != -1 && current >= max) {
            player.sendMessage(msg("region-limit-reached").replace("{limit}", String.valueOf(max)));
            return;
        }

        int total = calculateTotalBlocks(uuid);
        FormWindowCustom form = new FormWindowCustom(msg("btn-create-region"));
        form.addElement(new ElementLabel("§7Selected Area: §e" + total + " blocks\n§7Regions Used: §a" + current + (max == -1 ? " / Unlimited" : " / " + max)));
        form.addElement(new ElementInput("Region Name", "e.g. mybase"));
        player.showFormWindow(form, FORM_CREATE);
    }

    private void openManageListForm(Player player) {
        List<String> owned = new ArrayList<>();
        boolean isAdmin = player.isOp() || player.hasPermission("krikregion.admin");
        for (RegionData r : regions.values()) {
            if (isAdmin || r.owner.equalsIgnoreCase(player.getName())) {
                owned.add(r.name);
            }
        }
        if (owned.isEmpty()) {
            player.sendMessage(msg("no-regions"));
            return;
        }

        formListCache.put(player.getUniqueId(), owned);
        FormWindowSimple form = new FormWindowSimple(msg("btn-region-management"), "§7Select a region to manage:");
        for (String name : owned) {
            RegionData r = regions.get(name.toLowerCase());
            form.addButton(new ElementButton("§l" + r.name + "\n§r§8Owner: " + r.owner,
                    new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_writable.png")));
        }
        player.showFormWindow(form, FORM_MANAGE_LIST);
    }

    private void openSingleManageMenu(Player player, RegionData r) {
        selectedRegion.put(player.getUniqueId(), r.name.toLowerCase());
        String info = "§7Owner: §f" + r.owner + "\n"
                + "§7Residents: §a" + (r.residents.isEmpty() ? "None" : String.join(", ", r.residents)) + "\n"
                + "§7Guests: §e" + (r.guests.isEmpty() ? "None" : String.join(", ", r.guests));

        FormWindowSimple form = new FormWindowSimple("Manage: " + r.name, info);
        form.addButton(new ElementButton("Add Resident\n§8Full build & chest access",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/emerald.png")));
        form.addButton(new ElementButton("Add Guest\n§8Can open chests/doors only",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/gold_ingot.png")));
        form.addButton(new ElementButton("Remove Member\n§8Remove Resident or Guest",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/redstone_dust.png")));
        form.addButton(new ElementButton("Region Flags\n§8PvP, Break, Place, Chests...",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/comparator.png")));
        form.addButton(new ElementButton("Transfer Region\n§8Give ownership to player",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/ender_pearl.png")));
        form.addButton(new ElementButton("Teleport to Region\n§8Warp to region center",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/compass_item.png")));
        form.addButton(new ElementButton("Delete Region\n§cPermanently remove region",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));
        player.showFormWindow(form, FORM_MANAGE_SINGLE);
    }

    private List<String> getOnlinePlayerNames(Player exclude) {
        List<String> list = new ArrayList<>();
        list.add("-- Select Online Player --");
        for (Player p : Server.getInstance().getOnlinePlayers().values()) {
            if (!p.getName().equalsIgnoreCase(exclude.getName())) {
                list.add(p.getName());
            }
        }
        return list;
    }

    private void openAddResidentForm(Player player, RegionData r) {
        List<String> online = getOnlinePlayerNames(player);
        formListCache.put(player.getUniqueId(), online);

        FormWindowCustom form = new FormWindowCustom("Add Resident - " + r.name);
        form.addElement(new ElementLabel("§7Residents can §abreak, place, open chests, and interact §7in your region."));
        form.addElement(new ElementDropdown("Select Online Player", online));
        form.addElement(new ElementInput("Or Type Player Name (Optional)", "Player name"));
        player.showFormWindow(form, FORM_ADD_RESIDENT);
    }

    private void openAddGuestForm(Player player, RegionData r) {
        List<String> online = getOnlinePlayerNames(player);
        formListCache.put(player.getUniqueId(), online);

        FormWindowCustom form = new FormWindowCustom("Add Guest - " + r.name);
        form.addElement(new ElementLabel("§7Guests can §eONLY open chests & doors§7. They §cCANNOT break or place §7blocks."));
        form.addElement(new ElementDropdown("Select Online Player", online));
        form.addElement(new ElementInput("Or Type Player Name (Optional)", "Player name"));
        player.showFormWindow(form, FORM_ADD_GUEST);
    }

    private void openRemoveMemberForm(Player player, RegionData r) {
        List<String> members = new ArrayList<>();
        for (String res : r.residents) members.add("Resident: " + res);
        for (String gst : r.guests) members.add("Guest: " + gst);

        if (members.isEmpty()) {
            player.sendMessage(msg("no-members"));
            return;
        }

        formListCache.put(player.getUniqueId(), members);
        FormWindowCustom form = new FormWindowCustom("Remove Member - " + r.name);
        form.addElement(new ElementDropdown("Select Member to Remove", members));
        player.showFormWindow(form, FORM_REMOVE_MEMBER);
    }

    private void openFlagsForm(Player player, RegionData r) {
        FormWindowCustom form = new FormWindowCustom("Flags - " + r.name);
        for (int i = 0; i < FLAG_KEYS.length; i++) {
            form.addElement(new ElementToggle(FLAG_LABELS[i], r.getFlag(FLAG_KEYS[i])));
        }
        player.showFormWindow(form, FORM_FLAGS);
    }

    private void openTransferForm(Player player, RegionData r) {
        List<String> online = getOnlinePlayerNames(player);
        formListCache.put(player.getUniqueId(), online);

        FormWindowCustom form = new FormWindowCustom("Transfer Region - " + r.name);
        form.addElement(new ElementLabel("§cWarning: §7You will lose ownership of §f" + r.name + " §7after transferring."));
        form.addElement(new ElementDropdown("Select New Owner (Online)", online));
        form.addElement(new ElementInput("Or Type New Owner Name", "Player name"));
        player.showFormWindow(form, FORM_TRANSFER);
    }

    private void openDeleteConfirmForm(Player player, RegionData r) {
        FormWindowSimple form = new FormWindowSimple("Delete " + r.name + "?",
                "§7Are you sure you want to permanently delete region §f" + r.name + "§7?");
        form.addButton(new ElementButton("§cYes, Delete Region",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));
        form.addButton(new ElementButton("§aCancel"));
        player.showFormWindow(form, FORM_DELETE_CONFIRM);
    }

    private void openMyRegionsForm(Player player) {
        List<String> list = new ArrayList<>();
        for (RegionData r : regions.values()) {
            if (r.owner.equalsIgnoreCase(player.getName())
                    || r.residents.contains(player.getName().toLowerCase())
                    || r.guests.contains(player.getName().toLowerCase())) {
                list.add(r.name);
            }
        }
        if (list.isEmpty()) {
            player.sendMessage(msg("no-regions"));
            return;
        }
        formListCache.put(player.getUniqueId(), list);
        FormWindowSimple form = new FormWindowSimple(msg("btn-my-regions"), "§7Tap a region to teleport:");
        for (String name : list) {
            RegionData r = regions.get(name.toLowerCase());
            String role = r.owner.equalsIgnoreCase(player.getName()) ? "Owner"
                    : (r.residents.contains(player.getName().toLowerCase()) ? "Resident" : "Guest");
            form.addButton(new ElementButton("§l" + r.name + " §r§8[" + role + "]\n§8World: " + r.world));
        }
        player.showFormWindow(form, FORM_MY_REGIONS);
    }

    private void openCurrentRegionInfo(Player player) {
        RegionData r = getRegionAt(player);
        if (r == null) {
            player.sendMessage(msg("not-in-region"));
            return;
        }
        String content = "§7Region Name: §f" + r.name + "\n"
                + "§7Owner: §a" + r.owner + "\n"
                + "§7Residents: §f" + (r.residents.isEmpty() ? "None" : String.join(", ", r.residents)) + "\n"
                + "§7Guests: §e" + (r.guests.isEmpty() ? "None" : String.join(", ", r.guests)) + "\n"
                + "§7Bounds: §b(" + r.minX + ", " + r.minY + ", " + r.minZ + ") §7to §b(" + r.maxX + ", " + r.maxY + ", " + r.maxZ + ")\n\n"
                + "§l§6Active Flags:§r\n"
                + "§7PvP: " + formatBool(r.getFlag("pvp"))
                + " §8| §7Break: " + formatBool(r.getFlag("block-break"))
                + " §8| §7Place: " + formatBool(r.getFlag("block-place")) + "\n"
                + "§7Chest: " + formatBool(r.getFlag("chest"))
                + " §8| §7Interact: " + formatBool(r.getFlag("interact"))
                + " §8| §7Explosion: " + formatBool(r.getFlag("explosion"));

        FormWindowSimple form = new FormWindowSimple("Region Info: " + r.name, content);
        form.addButton(new ElementButton("Close"));
        player.showFormWindow(form, 48199);
    }

    private void openGuideForm(Player player) {
        FormWindowSimple form = new FormWindowSimple(msg("btn-guide"), msg("guide-text"));
        form.addButton(new ElementButton("Back to Menu"));
        player.showFormWindow(form, 48198);
    }

    private String formatBool(boolean b) {
        return b ? "§aALLOW" : "§cDENY";
    }

    // ==================== FORM RESPONSE HANDLER ====================

    @EventHandler
    public void onFormResponse(PlayerFormRespondedEvent event) {
        Player player = event.getPlayer();
        int id = event.getFormID();
        if (event.wasClosed() || event.getResponse() == null) return;

        if (id == 48198) {
            openMainMenu(player);
            return;
        }

        if (id == FORM_MAIN && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            if (btn == 0) openManageListForm(player);
            else if (btn == 1) openCreateRegionForm(player);
            else if (btn == 2) openMyRegionsForm(player);
            else if (btn == 3) openCurrentRegionInfo(player);
            else if (btn == 4) openGuideForm(player);
            return;
        }

        if (id == FORM_CREATE && event.getResponse() instanceof FormResponseCustom) {
            FormResponseCustom res = (FormResponseCustom) event.getResponse();
            String rawName = res.getInputResponse(1);
            if (rawName == null || rawName.trim().isEmpty()) {
                player.sendMessage(msg("invalid-name"));
                return;
            }
            String name = rawName.trim().replaceAll("[^a-zA-Z0-9_]", "");
            if (name.isEmpty() || name.length() > 20) {
                player.sendMessage(msg("invalid-name"));
                return;
            }
            if (regions.containsKey(name.toLowerCase())) {
                player.sendMessage(msg("region-exists"));
                return;
            }

            Position p1 = pos1Map.get(player.getUniqueId());
            Position p2 = pos2Map.get(player.getUniqueId());
            if (p1 == null || p2 == null || p1.getLevel() != p2.getLevel()) {
                player.sendMessage(msg("select-positions-first"));
                return;
            }

            int minX = Math.min(p1.getFloorX(), p2.getFloorX());
            int minY = Math.min(p1.getFloorY(), p2.getFloorY());
            int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
            int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
            int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
            int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());
            String world = p1.getLevel().getFolderName();

            if (overlapsExisting(world, minX, minY, minZ, maxX, maxY, maxZ)) {
                player.sendMessage(msg("region-overlap"));
                return;
            }

            RegionData r = new RegionData(name, player.getName(), world, minX, minY, minZ, maxX, maxY, maxZ);
            for (String flag : FLAG_KEYS) {
                r.flags.put(flag, getDefaultFlag(flag));
            }
            regions.put(name.toLowerCase(), r);
            saveRegions();

            pos1Map.remove(player.getUniqueId());
            pos2Map.remove(player.getUniqueId());
            clearSelectionBox(player);

            player.sendMessage(msg("region-created").replace("{region}", name));
            return;
        }

        if (id == FORM_MANAGE_LIST && event.getResponse() instanceof FormResponseSimple) {
            int idx = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            List<String> list = formListCache.get(player.getUniqueId());
            if (list == null || idx < 0 || idx >= list.size()) return;
            RegionData r = regions.get(list.get(idx).toLowerCase());
            if (r != null) openSingleManageMenu(player, r);
            return;
        }

        if (id == FORM_MANAGE_SINGLE && event.getResponse() instanceof FormResponseSimple) {
            String rKey = selectedRegion.get(player.getUniqueId());
            RegionData r = rKey == null ? null : regions.get(rKey);
            if (r == null) return;

            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            if (btn == 0) openAddResidentForm(player, r);
            else if (btn == 1) openAddGuestForm(player, r);
            else if (btn == 2) openRemoveMemberForm(player, r);
            else if (btn == 3) openFlagsForm(player, r);
            else if (btn == 4) openTransferForm(player, r);
            else if (btn == 5) teleportToRegion(player, r);
            else if (btn == 6) openDeleteConfirmForm(player, r);
            return;
        }

        if ((id == FORM_ADD_RESIDENT || id == FORM_ADD_GUEST) && event.getResponse() instanceof FormResponseCustom) {
            String rKey = selectedRegion.get(player.getUniqueId());
            RegionData r = rKey == null ? null : regions.get(rKey);
            if (r == null) return;

            FormResponseCustom res = (FormResponseCustom) event.getResponse();
            List<String> online = formListCache.get(player.getUniqueId());
            int dropIdx = res.getDropdownResponse(1).getElementID();
            String typed = res.getInputResponse(2);

            String target = "";
            if (typed != null && !typed.trim().isEmpty()) {
                target = typed.trim();
            } else if (online != null && dropIdx > 0 && dropIdx < online.size()) {
                target = online.get(dropIdx);
            }

            if (target.isEmpty() || target.equalsIgnoreCase(r.owner)) {
                player.sendMessage(msg("invalid-player"));
                return;
            }

            String lower = target.toLowerCase();
            r.residents.remove(lower);
            r.guests.remove(lower);

            if (id == FORM_ADD_RESIDENT) {
                r.residents.add(lower);
                saveRegions();
                player.sendMessage(msg("resident-added").replace("{player}", target).replace("{region}", r.name));
            } else {
                r.guests.add(lower);
                saveRegions();
                player.sendMessage(msg("guest-added").replace("{player}", target).replace("{region}", r.name));
            }
            return;
        }

        if (id == FORM_REMOVE_MEMBER && event.getResponse() instanceof FormResponseCustom) {
            String rKey = selectedRegion.get(player.getUniqueId());
            RegionData r = rKey == null ? null : regions.get(rKey);
            if (r == null) return;

            FormResponseCustom res = (FormResponseCustom) event.getResponse();
            List<String> members = formListCache.get(player.getUniqueId());
            int idx = res.getDropdownResponse(0).getElementID();
            if (members == null || idx < 0 || idx >= members.size()) return;

            String entry = members.get(idx);
            String target = entry.replace("Resident: ", "").replace("Guest: ", "").trim();
            r.residents.remove(target.toLowerCase());
            r.guests.remove(target.toLowerCase());
            saveRegions();
            player.sendMessage(msg("member-removed").replace("{player}", target).replace("{region}", r.name));
            return;
        }

        if (id == FORM_FLAGS && event.getResponse() instanceof FormResponseCustom) {
            String rKey = selectedRegion.get(player.getUniqueId());
            RegionData r = rKey == null ? null : regions.get(rKey);
            if (r == null) return;

            FormResponseCustom res = (FormResponseCustom) event.getResponse();
            for (int i = 0; i < FLAG_KEYS.length; i++) {
                r.flags.put(FLAG_KEYS[i], res.getToggleResponse(i));
            }
            saveRegions();
            player.sendMessage(msg("flags-updated").replace("{region}", r.name));
            return;
        }

        if (id == FORM_TRANSFER && event.getResponse() instanceof FormResponseCustom) {
            String rKey = selectedRegion.get(player.getUniqueId());
            RegionData r = rKey == null ? null : regions.get(rKey);
            if (r == null) return;

            FormResponseCustom res = (FormResponseCustom) event.getResponse();
            List<String> online = formListCache.get(player.getUniqueId());
            int dropIdx = res.getDropdownResponse(1).getElementID();
            String typed = res.getInputResponse(2);

            String newOwner = "";
            if (typed != null && !typed.trim().isEmpty()) {
                newOwner = typed.trim();
            } else if (online != null && dropIdx > 0 && dropIdx < online.size()) {
                newOwner = online.get(dropIdx);
            }

            if (newOwner.isEmpty() || newOwner.equalsIgnoreCase(r.owner)) {
                player.sendMessage(msg("invalid-player"));
                return;
            }

            r.owner = newOwner;
            r.residents.remove(newOwner.toLowerCase());
            r.guests.remove(newOwner.toLowerCase());
            saveRegions();
            player.sendMessage(msg("region-transferred").replace("{region}", r.name).replace("{player}", newOwner));
            return;
        }

        if (id == FORM_DELETE_CONFIRM && event.getResponse() instanceof FormResponseSimple) {
            String rKey = selectedRegion.get(player.getUniqueId());
            RegionData r = rKey == null ? null : regions.get(rKey);
            if (r == null) return;

            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            if (btn == 0) {
                regions.remove(r.name.toLowerCase());
                regionsConfig.remove(r.name);
                regionsConfig.save();
                player.sendMessage(msg("region-deleted").replace("{region}", r.name));
            } else {
                openSingleManageMenu(player, r);
            }
            return;
        }

        if (id == FORM_MY_REGIONS && event.getResponse() instanceof FormResponseSimple) {
            int idx = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            List<String> list = formListCache.get(player.getUniqueId());
            if (list == null || idx < 0 || idx >= list.size()) return;
            RegionData r = regions.get(list.get(idx).toLowerCase());
            if (r != null) teleportToRegion(player, r);
        }
    }

    private void teleportToRegion(Player player, RegionData r) {
        Level level = Server.getInstance().getLevelByName(r.world);
        if (level == null) {
            player.sendMessage(msg("world-not-found"));
            return;
        }
        int cx = (r.minX + r.maxX) / 2;
        int cz = (r.minZ + r.maxZ) / 2;
        int cy = level.getHighestBlockAt(cx, cz) + 1;
        if (cy < r.minY || cy > r.maxY + 5) cy = r.maxY + 1;
        player.teleport(new Position(cx + 0.5, cy, cz + 0.5, level));
        player.sendMessage(msg("teleported").replace("{region}", r.name));
    }

    // ==================== WAND & 12 PROTECTION FLAGS ====================

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWandInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Item item = event.getItem();
        if (item == null || item.getId() != Item.WOODEN_AXE) return;
        Block block = event.getBlock();
        if (block == null || block.getId() == 0) return;

        long now = System.currentTimeMillis();
        if (now - wandCooldown.getOrDefault(player.getUniqueId(), 0L) < 250) {
            event.setCancelled(true);
            return;
        }
        wandCooldown.put(player.getUniqueId(), now);

        if (event.getAction() == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
            event.setCancelled(true);
            setPos1(player, block);
        } else if (event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            setPos2(player, block);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWandBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Item item = player.getInventory().getItemInHand();
        if (item == null || item.getId() != Item.WOODEN_AXE) return;

        event.setCancelled(true);
        long now = System.currentTimeMillis();
        if (now - wandCooldown.getOrDefault(player.getUniqueId(), 0L) < 250) return;
        wandCooldown.put(player.getUniqueId(), now);

        setPos1(player, event.getBlock());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        RegionData r = getRegionAt(event.getBlock().getLocation());
        if (r == null || r.canBuild(player)) return;
        if (!r.getFlag("block-break")) {
            event.setCancelled(true);
            sendBottomWarning(player, "warn-break");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        RegionData r = getRegionAt(event.getBlock().getLocation());
        if (r == null || r.canBuild(player)) return;
        if (!r.getFlag("block-place")) {
            event.setCancelled(true);
            sendBottomWarning(player, "warn-place");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (block == null) return;

        RegionData r = getRegionAt(block.getLocation());
        if (r == null || r.canInteract(player)) return;

        int id = block.getId();
        if (isContainer(id)) {
            if (!r.getFlag("chest")) {
                event.setCancelled(true);
                sendBottomWarning(player, "warn-chest");
            }
        } else if (isInteractable(id)) {
            if (!r.getFlag("interact")) {
                event.setCancelled(true);
                sendBottomWarning(player, "warn-interact");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        RegionData r = getRegionAt(entity);
        if (r == null) return;

        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && entity instanceof Player) {
            if (!r.getFlag("fall-damage")) {
                event.setCancelled(true);
            }
            return;
        }

        if (event instanceof EntityDamageByEntityEvent) {
            Entity damager = ((EntityDamageByEntityEvent) event).getDamager();
            if (damager instanceof Player) {
                Player attacker = (Player) damager;
                if (entity instanceof Player) {
                    if (!r.getFlag("pvp")) {
                        event.setCancelled(true);
                        sendBottomWarning(attacker, "warn-pvp");
                    }
                } else if (entity instanceof EntityAnimal) {
                    if (!r.canBuild(attacker) && !r.getFlag("damage-animals")) {
                        event.setCancelled(true);
                        sendBottomWarning(attacker, "warn-animals");
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent event) {
        event.getBlockList().removeIf(b -> {
            RegionData r = getRegionAt(b.getLocation());
            return r != null && !r.getFlag("explosion");
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        RegionData r = getRegionAt(player);
        if (r != null && !r.canBuild(player) && !r.getFlag("item-drop")) {
            event.setCancelled(true);
            sendBottomWarning(player, "warn-drop");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemPickup(InventoryPickupItemEvent event) {
        if (!(event.getInventory().getHolder() instanceof Player)) return;
        Player player = (Player) event.getInventory().getHolder();
        RegionData r = getRegionAt(event.getItem());
        if (r != null && !r.canBuild(player) && !r.getFlag("item-pickup")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobSpawn(EntitySpawnEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof EntityMob) {
            RegionData r = getRegionAt(entity);
            if (r != null && !r.getFlag("mob-spawn")) {
                entity.close();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        RegionData r = getRegionAt(event.getBlock().getLocation());
        if (r != null && !r.getFlag("fire")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        RegionData r = getRegionAt(event.getBlock().getLocation());
        if (r != null && !r.getFlag("fire")) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        pos1Map.remove(uuid);
        pos2Map.remove(uuid);
        activeBoxOrigin.remove(uuid);
        wandCooldown.remove(uuid);
        warnCooldown.remove(uuid);
        selectedRegion.remove(uuid);
        formListCache.remove(uuid);
    }

    private boolean isContainer(int id) {
        return id == BlockID.CHEST || id == BlockID.TRAPPED_CHEST || id == BlockID.ENDER_CHEST
                || id == BlockID.FURNACE || id == BlockID.BURNING_FURNACE || id == BlockID.HOPPER_BLOCK
                || id == BlockID.DROPPER || id == BlockID.DISPENSER || id == BlockID.SHULKER_BOX
                || id == BlockID.UNDYED_SHULKER_BOX || id == BlockID.BARREL || id == BlockID.BLAST_FURNACE
                || id == BlockID.SMOKER || id == BlockID.BREWING_STAND_BLOCK;
    }

    private boolean isInteractable(int id) {
        return id == BlockID.WOODEN_DOOR_BLOCK || id == BlockID.SPRUCE_DOOR_BLOCK || id == BlockID.BIRCH_DOOR_BLOCK
                || id == BlockID.JUNGLE_DOOR_BLOCK || id == BlockID.ACACIA_DOOR_BLOCK || id == BlockID.DARK_OAK_DOOR_BLOCK
                || id == BlockID.TRAPDOOR || id == BlockID.FENCE_GATE || id == BlockID.SPRUCE_FENCE_GATE
                || id == BlockID.BIRCH_FENCE_GATE || id == BlockID.JUNGLE_FENCE_GATE || id == BlockID.ACACIA_FENCE_GATE
                || id == BlockID.TRAPDOOR || id == BlockID.FENCE_GATE || id == BlockID.FENCE_GATE_SPRUCE
                || id == BlockID.FENCE_GATE_BIRCH || id == BlockID.FENCE_GATE_JUNGLE || id == BlockID.FENCE_GATE_ACACIA
                || id == BlockID.FENCE_GATE_DARK_OAK || id == BlockID.LEVER || id == BlockID.STONE_BUTTON
                || id == BlockID.WOODEN_BUTTON || id == BlockID.BED_BLOCK || id == BlockID.CRAFTING_TABLE
                || id == BlockID.ANVIL || id == BlockID.ENCHANTING_TABLE || id == BlockID.NOTEBLOCK
                || id == BlockID.BEACON || id == BlockID.UNPOWERED_COMPARATOR || id == BlockID.POWERED_COMPARATOR
                || id == BlockID.UNPOWERED_REPEATER || id == BlockID.POWERED_REPEATER;

    // ==================== REGION MODEL ====================

    private static class RegionData {
        String name;
        String owner;
        String world;
        int minX, minY, minZ, maxX, maxY, maxZ;
        Set<String> residents = new HashSet<>();
        Set<String> guests = new HashSet<>();
        Map<String, Boolean> flags = new HashMap<>();

        RegionData(String name, String owner, String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            this.name = name;
            this.owner = owner;
            this.world = world;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
        }

        boolean canBuild(Player player) {
            if (player.isOp() || player.hasPermission("krikregion.admin")) return true;
            String n = player.getName().toLowerCase();
            return owner.equalsIgnoreCase(n) || residents.contains(n);
        }

        boolean canInteract(Player player) {
            if (canBuild(player)) return true;
            return guests.contains(player.getName().toLowerCase());
        }

        boolean getFlag(String key) {
            return flags.getOrDefault(key, false);
        }
    }
}
