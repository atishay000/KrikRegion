package com.krik.region;

import cn.nukkit.Player;
import cn.nukkit.block.Block;
import cn.nukkit.block.BlockID;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.entity.Entity;
import cn.nukkit.entity.EntityLiving;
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
import cn.nukkit.nbt.NBTIO;
import cn.nukkit.nbt.tag.CompoundTag;
import cn.nukkit.network.protocol.BlockEntityDataPacket;
import cn.nukkit.network.protocol.UpdateBlockPacket;
import cn.nukkit.plugin.PluginBase;
import cn.nukkit.utils.Config;

import java.io.File;
import java.nio.ByteOrder;
import java.util.*;

public class Main extends PluginBase implements Listener {

    private static final int FORM_MAIN = 88101;
    private static final int FORM_CREATE = 88102;
    private static final int FORM_MY_REGIONS = 88103;
    private static final int FORM_MANAGE_SELECT = 88104;
    private static final int FORM_MANAGE_MENU = 88105;
    private static final int FORM_ADD_MEMBER = 88106;
    private static final int FORM_REMOVE_MEMBER = 88107;
    private static final int FORM_FLAGS = 88108;
    private static final int FORM_DELETE_CONFIRM = 88109;

    private static final List<String> ALL_FLAGS = Arrays.asList(
            "pvp", "block-break", "block-place", "chest", "interact",
            "explosion", "item-drop", "item-pickup", "mob-spawn",
            "damage-animals", "fall-damage", "fire"
    );

    private Config regionsConfig;
    private final Map<String, RegionData> regions = new LinkedHashMap<>();
    private final Map<UUID, Position> pos1Map = new HashMap<>();
    private final Map<UUID, Position> pos2Map = new HashMap<>();
    private final Map<UUID, Position> activeVisualBlocks = new HashMap<>();
    private final Map<UUID, String> selectedRegionMap = new HashMap<>();
    private final Map<UUID, List<String>> listedRegionsMap = new HashMap<>();
    private final Map<UUID, Long> wandCooldown = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupDefaultConfig();
        regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);
        loadRegions();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("§aKrikRegion enabled! GamePE Menu, Structure Lines & SWorldEdit //wand active.");
    }

    @Override
    public void onDisable() {
        saveRegions();
    }

    private void setupDefaultConfig() {
        Config cfg = getConfig();
        if (!cfg.exists("default-limit")) {
            cfg.set("default-limit", 2);
        }
        if (!cfg.exists("rank-limits")) {
            Map<String, Integer> limits = new LinkedHashMap<>();
            limits.put("default", 2);
            limits.put("vip", 4);
            limits.put("premium", 6);
            limits.put("creative", 10);
            limits.put("deluxe", 15);
            limits.put("sponsor", 25);
            limits.put("administer", 999);
            cfg.set("rank-limits", limits);
        }
        cfg.save();
    }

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
            List<String> members = new ArrayList<>(regionsConfig.getStringList(path + "members"));

            Map<String, Boolean> flags = new LinkedHashMap<>();
            for (String f : ALL_FLAGS) {
                boolean def = f.equals("mob-spawn") || f.equals("damage-animals") || f.equals("fall-damage") || f.equals("item-drop") || f.equals("item-pickup");
                flags.put(f, regionsConfig.getBoolean(path + "flags." + f, def));
            }
            regions.put(name.toLowerCase(), new RegionData(name, owner, world, minX, minY, minZ, maxX, maxY, maxZ, members, flags));
        }
    }

    private void saveRegions() {
        regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);
        for (String key : new ArrayList<>(regionsConfig.getKeys(false))) {
            regionsConfig.remove(key);
        }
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
            regionsConfig.set(path + "members", r.members);
            for (Map.Entry<String, Boolean> entry : r.flags.entrySet()) {
                regionsConfig.set(path + "flags." + entry.getKey(), entry.getValue());
            }
        }
        regionsConfig.save();
    }

    // ==================== COMMANDS (/rg) ====================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("rg") && !command.getName().equalsIgnoreCase("region")) {
            return false;
        }

        if (args.length == 0) {
            if (!(sender instanceof Player)) {
                sender.sendMessage("§cOnly players can open the /rg menu.");
                return true;
            }
            openMainMenu((Player) sender);
            return true;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("reload")) {
            if (!sender.hasPermission("krikregion.admin") && !sender.isOp()) {
                sender.sendMessage("§7» §cYou don't have permission.");
                return true;
            }
            reloadConfig();
            loadRegions();
            sender.sendMessage("§7» §aKrikRegion config and regions reloaded!");
            return true;
        }

        if (sub.equals("setlimit")) {
            if (!sender.hasPermission("krikregion.admin") && !sender.isOp()) {
                sender.sendMessage("§7» §cYou don't have permission.");
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage("§7» §cUsage: /rg setlimit <rank> <amount>");
                return true;
            }
            try {
                int limit = Integer.parseInt(args[2]);
                getConfig().set("rank-limits." + args[1].toLowerCase(), limit);
                getConfig().save();
                sender.sendMessage("§7» §aRegion limit for rank §e" + args[1] + " §aset to §b" + limit);
            } catch (NumberFormatException e) {
                sender.sendMessage("§7» §cPlease enter a valid number.");
            }
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("§cThis command is for players only.");
            return true;
        }

        Player player = (Player) sender;

        switch (sub) {
            case "pos1":
                setPos1(player, player.getPosition());
                break;

            case "pos2":
                setPos2(player, player.getPosition());
                break;

            case "claim":
            case "create":
                if (args.length < 2) {
                    openCreateForm(player);
                    return true;
                }
                createRegion(player, args[1]);
                break;

            case "delete":
            case "remove":
                if (args.length < 2) {
                    player.sendMessage("§7» §cUsage: /rg delete <name>");
                    return true;
                }
                deleteRegion(player, args[1]);
                break;

            case "info":
                showCurrentRegionInfo(player);
                break;

            case "addmember":
                if (args.length < 3) {
                    player.sendMessage("§7» §cUsage: /rg addmember <region> <player>");
                    return true;
                }
                modifyMember(player, args[1], args[2], true);
                break;

            case "removemember":
                if (args.length < 3) {
                    player.sendMessage("§7» §cUsage: /rg removemember <region> <player>");
                    return true;
                }
                modifyMember(player, args[1], args[2], false);
                break;

            case "flag":
                if (args.length < 4) {
                    player.sendMessage("§7» §cUsage: /rg flag <region> <flag> <true|false>");
                    return true;
                }
                setFlagCommand(player, args[1], args[2].toLowerCase(), Boolean.parseBoolean(args[3]));
                break;

            default:
                openMainMenu(player);
                break;
        }
        return true;
    }

    // ==================== SELECTION & STRUCTURE LINES ====================

    private void setPos1(Player player, Position pos) {
        Position p1 = new Position(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ(), pos.getLevel());
        pos1Map.put(player.getUniqueId(), p1);
        player.sendMessage("§7» §fPosition 1 set to §a" + p1.getFloorX() + " " + p1.getFloorY() + " " + p1.getFloorZ());

        Position p2 = pos2Map.get(player.getUniqueId());
        if (p2 != null && p2.getLevel() == p1.getLevel()) {
            showSelectionOutline(player, p1, p2, false);
        }
    }

    private void setPos2(Player player, Position pos) {
        Position p2 = new Position(pos.getFloorX(), pos.getFloorY(), pos.getFloorZ(), pos.getLevel());
        pos2Map.put(player.getUniqueId(), p2);

        Position p1 = pos1Map.get(player.getUniqueId());
        if (p1 != null && p1.getLevel() == p2.getLevel()) {
            showSelectionOutline(player, p1, p2, true);
        } else {
            player.sendMessage("§7» §fPosition 2 set to §a" + p2.getFloorX() + " " + p2.getFloorY() + " " + p2.getFloorZ());
        }
    }

    public void showSelectionOutline(Player player, Position pos1, Position pos2, boolean announcePos2) {
        clearSelectionOutline(player);

        int minX = Math.min(pos1.getFloorX(), pos2.getFloorX());
        int minY = Math.min(pos1.getFloorY(), pos2.getFloorY());
        int minZ = Math.min(pos1.getFloorZ(), pos2.getFloorZ());

        int maxX = Math.max(pos1.getFloorX(), pos2.getFloorX());
        int maxY = Math.max(pos1.getFloorY(), pos2.getFloorY());
        int maxZ = Math.max(pos1.getFloorZ(), pos2.getFloorZ());

        int sizeX = (maxX - minX) + 1;
        int sizeY = (maxY - minY) + 1;
        int sizeZ = (maxZ - minZ) + 1;
        long totalBlocks = (long) sizeX * sizeY * sizeZ;

        // Fake Structure Block (ID 252) at Pos2
        UpdateBlockPacket blockPk = new UpdateBlockPacket();
        blockPk.x = pos2.getFloorX();
        blockPk.y = pos2.getFloorY();
        blockPk.z = pos2.getFloorZ();
        blockPk.blockRuntimeId = Block.get(252, 0).getRuntimeId();
        blockPk.flags = UpdateBlockPacket.FLAG_NETWORK;
        player.dataPacket(blockPk);

        // White Bounding Box Wireframe NBT
        try {
            CompoundTag nbt = new CompoundTag()
                    .putString("id", "StructureBlock")
                    .putInt("x", pos2.getFloorX())
                    .putInt("y", pos2.getFloorY())
                    .putInt("z", pos2.getFloorZ())
                    .putBoolean("isMovable", false)
                    .putString("structureName", "krik_rg")
                    .putInt("xStructureOffset", minX - pos2.getFloorX())
                    .putInt("yStructureOffset", minY - pos2.getFloorY())
                    .putInt("zStructureOffset", minZ - pos2.getFloorZ())
                    .putInt("xStructureSize", Math.min(sizeX, 64))
                    .putInt("yStructureSize", Math.min(sizeY, 64))
                    .putInt("zStructureSize", Math.min(sizeZ, 64))
                    .putInt("data", 1)
                    .putBoolean("showBoundingBox", true);

            BlockEntityDataPacket nbtPk = new BlockEntityDataPacket();
            nbtPk.x = pos2.getFloorX();
            nbtPk.y = pos2.getFloorY();
            nbtPk.z = pos2.getFloorZ();
            nbtPk.namedTag = NBTIO.write(nbt, ByteOrder.LITTLE_ENDIAN, true);
            player.dataPacket(nbtPk);
        } catch (Exception ignored) {}

        activeVisualBlocks.put(player.getUniqueId(), pos2.clone());

        if (announcePos2) {
            player.sendMessage("§7» §fPosition 2 set to §a" + pos2.getFloorX() + " " + pos2.getFloorY() + " " + pos2.getFloorZ() + " §7(§b" + totalBlocks + " blocks total§7)");
        }
    }

    public void clearSelectionOutline(Player player) {
        Position old = activeVisualBlocks.remove(player.getUniqueId());
        if (old != null && old.getLevel() != null) {
            UpdateBlockPacket resetPk = new UpdateBlockPacket();
            resetPk.x = old.getFloorX();
            resetPk.y = old.getFloorY();
            resetPk.z = old.getFloorZ();
            resetPk.blockRuntimeId = old.getLevel().getBlock(old).getRuntimeId();
            resetPk.flags = UpdateBlockPacket.FLAG_NETWORK;
            player.dataPacket(resetPk);
        }
    }

    // ==================== GAMEPE 5-BUTTON FORM UI ====================

    public void openMainMenu(Player player) {
        FormWindowSimple form = new FormWindowSimple("ᴍᴇɴᴜ", "");

        form.addButton(new ElementButton("ᴍᴀɴᴀɢᴇ ʀᴇɢɪᴏɴs",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_writable.png")));

        form.addButton(new ElementButton("ᴄʀᴇᴀᴛᴇ ʀᴇɢɪᴏɴ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/campfire.png")));

        form.addButton(new ElementButton("ᴍʏ ʀᴇɢɪᴏɴs",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_normal.png")));

        form.addButton(new ElementButton("ᴄᴜʀʀᴇɴᴛ ʀᴇɢɪᴏɴ ɪɴғᴏ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/map_empty.png")));

        form.addButton(new ElementButton("ɢᴜɪᴅᴇ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_portfolio.png")));

        player.showFormWindow(form, FORM_MAIN);
    }

    private void openCreateForm(Player player) {
        FormWindowCustom form = new FormWindowCustom("ᴄʀᴇᴀᴛᴇ ʀᴇɢɪᴏɴ");
        form.addElement(new ElementLabel("§7Select Pos1 & Pos2 using §e//wand §7(Wooden Axe) or §e/rg pos1 & /rg pos2§7."));
        form.addElement(new ElementInput("§fʀᴇɢɪᴏɴ ɴᴀᴍᴇ:", "myhome"));
        player.showFormWindow(form, FORM_CREATE);
    }

    private void openMyRegionsForm(Player player) {
        List<RegionData> owned = getOwnedRegions(player);
        StringBuilder sb = new StringBuilder();
        if (owned.isEmpty()) {
            sb.append("§cYou don't own any regions yet.");
        } else {
            sb.append("§7Your Regions (§a").append(owned.size()).append("§7/§e").append(getMaxLimitDisplay(player)).append("§7):\n\n");
            for (RegionData r : owned) {
                sb.append("§7» §e").append(r.name).append(" §8[§f").append(r.world).append("§8]\n")
                  .append("  §7Coords: §a").append(r.minX).append(", ").append(r.minY).append(", ").append(r.minZ)
                  .append(" §7to §a").append(r.maxX).append(", ").append(r.maxY).append(", ").append(r.maxZ).append("\n\n");
            }
        }
        FormWindowSimple form = new FormWindowSimple("ᴍʏ ʀᴇɢɪᴏɴs", sb.toString());
        form.addButton(new ElementButton("§cʙᴀᴄᴋ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));
        player.showFormWindow(form, FORM_MY_REGIONS);
    }

    private void openManageSelectForm(Player player) {
        List<RegionData> owned = getOwnedRegions(player);
        if (owned.isEmpty()) {
            player.sendMessage("§7» §cYou don't have any regions to manage.");
            return;
        }
        List<String> names = new ArrayList<>();
        FormWindowSimple form = new FormWindowSimple("ᴍᴀɴᴀɢᴇ ʀᴇɢɪᴏɴs", "§7Select a region to manage:");
        for (RegionData r : owned) {
            names.add(r.name.toLowerCase());
            form.addButton(new ElementButton("§f" + r.name + "\n§8ᴄʟɪᴄᴋ ᴛᴏ ᴍᴀɴᴀɢᴇ",
                    new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/book_writable.png")));
        }
        listedRegionsMap.put(player.getUniqueId(), names);
        player.showFormWindow(form, FORM_MANAGE_SELECT);
    }

    private void openRegionManageMenu(Player player, RegionData r) {
        selectedRegionMap.put(player.getUniqueId(), r.name.toLowerCase());
        String info = "§7ʀᴇɢɪᴏɴ: §e" + r.name + "\n§7ᴏᴡɴᴇʀ: §f" + r.owner + "\n§7ᴍᴇᴍʙᴇʀs: §a" + (r.members.isEmpty() ? "None" : String.join(", ", r.members));
        FormWindowSimple form = new FormWindowSimple("ᴍᴀɴᴀɢᴇ: " + r.name, info);

        form.addButton(new ElementButton("ᴀᴅᴅ ᴍᴇᴍʙᴇʀ\n§8ᴄʟɪᴄᴋ ᴛᴏ ᴀᴅᴅ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/emerald.png")));

        form.addButton(new ElementButton("ʀᴇᴍᴏᴠᴇ ᴍᴇᴍʙᴇʀ\n§8ᴄʟɪᴄᴋ ᴛᴏ ʀᴇᴍᴏᴠᴇ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/redstone_dust.png")));

        form.addButton(new ElementButton("ʀᴇɢɪᴏɴ ғʟᴀɢs\n§8ᴄʟɪᴄᴋ ᴛᴏ ᴇᴅɪᴛ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/comparator.png")));

        form.addButton(new ElementButton("§cᴅᴇʟᴇᴛᴇ ʀᴇɢɪᴏɴ\n§8ᴄʟɪᴄᴋ ᴛᴏ ᴅᴇʟᴇᴛᴇ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));

        player.showFormWindow(form, FORM_MANAGE_MENU);
    }

    private void openAddMemberForm(Player player, RegionData r) {
        FormWindowCustom form = new FormWindowCustom("ᴀᴅᴅ ᴍᴇᴍʙᴇʀ");
        form.addElement(new ElementInput("§fᴘʟᴀʏᴇʀ ɴᴀᴍᴇ:", "Steve"));
        player.showFormWindow(form, FORM_ADD_MEMBER);
    }

    private void openRemoveMemberForm(Player player, RegionData r) {
        FormWindowCustom form = new FormWindowCustom("ʀᴇᴍᴏᴠᴇ ᴍᴇᴍʙᴇʀ");
        form.addElement(new ElementLabel("§7Current members: §e" + (r.members.isEmpty() ? "None" : String.join(", ", r.members))));
        form.addElement(new ElementInput("§fᴘʟᴀʏᴇʀ ɴᴀᴍᴇ:", "Steve"));
        player.showFormWindow(form, FORM_REMOVE_MEMBER);
    }

    private void openFlagsForm(Player player, RegionData r) {
        FormWindowCustom form = new FormWindowCustom("ғʟᴀɢs: " + r.name);
        for (String flag : ALL_FLAGS) {
            form.addElement(new ElementToggle("§f" + flag, r.flags.getOrDefault(flag, false)));
        }
        player.showFormWindow(form, FORM_FLAGS);
    }

    private void openDeleteConfirmForm(Player player, RegionData r) {
        FormWindowSimple form = new FormWindowSimple("ᴅᴇʟᴇᴛᴇ ʀᴇɢɪᴏɴ", "§cAre you sure you want to delete region §e" + r.name + "§c?");
        form.addButton(new ElementButton("§cᴄᴏɴғɪʀᴍ ᴅᴇʟᴇᴛᴇ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));
        form.addButton(new ElementButton("§aᴄᴀɴᴄᴇʟ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/items/arrow.png")));
        player.showFormWindow(form, FORM_DELETE_CONFIRM);
    }

    private void showCurrentRegionInfo(Player player) {
        RegionData r = getRegionAt(player.getPosition());
        String content;
        if (r == null) {
            content = "§cYou are not standing inside any protected region.";
        } else {
            content = "§7ʀᴇɢɪᴏɴ ɴᴀᴍᴇ: §e" + r.name + "\n" +
                      "§7ᴏᴡɴᴇʀ: §a" + r.owner + "\n" +
                      "§7ᴍᴇᴍʙᴇʀs: §f" + (r.members.isEmpty() ? "None" : String.join(", ", r.members)) + "\n" +
                      "§7ʙᴏᴜɴᴅs: §b" + r.minX + ", " + r.minY + ", " + r.minZ + " §7-> §b" + r.maxX + ", " + r.maxY + ", " + r.maxZ + "\n" +
                      "§7ᴘᴠᴘ: " + (r.getFlag("pvp") ? "§aON" : "§cOFF") + " §8| §7ʙᴜɪʟᴅ: " + (r.getFlag("block-place") ? "§aON" : "§cOFF");
        }
        FormWindowSimple form = new FormWindowSimple("ᴄᴜʀʀᴇɴᴛ ʀᴇɢɪᴏɴ ɪɴғᴏ", content);
        form.addButton(new ElementButton("§cʙᴀᴄᴋ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));
        player.showFormWindow(form, FORM_MY_REGIONS);
    }

    private void openGuideForm(Player player) {
        String guide = "§e1. §fUse §a//wand §f(Wooden Axe) or §a/rg pos1 & /rg pos2 §fto select two corners.\n\n" +
                       "§e2. §fA white outline box will show your selected region area.\n\n" +
                       "§e3. §fOpen §a/rg §fand click §eCreate Region §fto protect your land.\n\n" +
                       "§e4. §fUse §eManage Regions §fto add friends or toggle PvP, Chest & Building flags.";
        FormWindowSimple form = new FormWindowSimple("ɢᴜɪᴅᴇ", guide);
        form.addButton(new ElementButton("§cʙᴀᴄᴋ",
                new ElementButtonImageData(ElementButtonImageData.IMAGE_DATA_TYPE_PATH, "textures/blocks/barrier.png")));
        player.showFormWindow(form, FORM_MY_REGIONS);
    }

    @EventHandler
    public void onFormResponse(PlayerFormRespondedEvent event) {
        Player player = event.getPlayer();
        int id = event.getFormID();
        if (event.wasClosed() || event.getResponse() == null) return;

        if (id == FORM_MAIN && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            switch (btn) {
                case 0: openManageSelectForm(player); break;
                case 1: openCreateForm(player); break;
                case 2: openMyRegionsForm(player); break;
                case 3: showCurrentRegionInfo(player); break;
                case 4: openGuideForm(player); break;
            }
        } else if (id == FORM_MY_REGIONS) {
            openMainMenu(player);
        } else if (id == FORM_CREATE && event.getResponse() instanceof FormResponseCustom) {
            String name = ((FormResponseCustom) event.getResponse()).getInputResponse(1);
            createRegion(player, name);
        } else if (id == FORM_MANAGE_SELECT && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            List<String> list = listedRegionsMap.get(player.getUniqueId());
            if (list != null && btn >= 0 && btn < list.size()) {
                RegionData r = regions.get(list.get(btn));
                if (r != null) openRegionManageMenu(player, r);
            }
        } else if (id == FORM_MANAGE_MENU && event.getResponse() instanceof FormResponseSimple) {
            String regKey = selectedRegionMap.get(player.getUniqueId());
            RegionData r = regKey != null ? regions.get(regKey) : null;
            if (r == null) return;
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            switch (btn) {
                case 0: openAddMemberForm(player, r); break;
                case 1: openRemoveMemberForm(player, r); break;
                case 2: openFlagsForm(player, r); break;
                case 3: openDeleteConfirmForm(player, r); break;
            }
        } else if (id == FORM_ADD_MEMBER && event.getResponse() instanceof FormResponseCustom) {
            String regKey = selectedRegionMap.get(player.getUniqueId());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(0);
            if (regKey != null && target != null && !target.trim().isEmpty()) {
                modifyMember(player, regKey, target.trim(), true);
            }
        } else if (id == FORM_REMOVE_MEMBER && event.getResponse() instanceof FormResponseCustom) {
            String regKey = selectedRegionMap.get(player.getUniqueId());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(1);
            if (regKey != null && target != null && !target.trim().isEmpty()) {
                modifyMember(player, regKey, target.trim(), false);
            }
        } else if (id == FORM_FLAGS && event.getResponse() instanceof FormResponseCustom) {
            String regKey = selectedRegionMap.get(player.getUniqueId());
            RegionData r = regKey != null ? regions.get(regKey) : null;
            if (r != null) {
                FormResponseCustom resp = (FormResponseCustom) event.getResponse();
                for (int i = 0; i < ALL_FLAGS.size(); i++) {
                    r.flags.put(ALL_FLAGS.get(i), resp.getToggleResponse(i));
                }
                saveRegions();
                player.sendMessage("§7» §aUpdated flags for region §e" + r.name + "§a!");
            }
        } else if (id == FORM_DELETE_CONFIRM && event.getResponse() instanceof FormResponseSimple) {
            String regKey = selectedRegionMap.get(player.getUniqueId());
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            if (btn == 0 && regKey != null) {
                deleteRegion(player, regKey);
            } else if (regKey != null && regions.containsKey(regKey)) {
                openRegionManageMenu(player, regions.get(regKey));
            }
        }
    }

    // ==================== REGION LOGIC & LIMITS ====================

    private void createRegion(Player player, String rawName) {
        if (rawName == null || rawName.trim().isEmpty()) {
            player.sendMessage("§7» §cPlease enter a valid region name.");
            return;
        }
        String name = rawName.trim().replaceAll("[^a-zA-Z0-9_]", "");
        if (name.isEmpty()) {
            player.sendMessage("§7» §cRegion name can only contain letters and numbers.");
            return;
        }
        if (regions.containsKey(name.toLowerCase())) {
            player.sendMessage("§7» §cA region with this name already exists.");
            return;
        }

        Position p1 = pos1Map.get(player.getUniqueId());
        Position p2 = pos2Map.get(player.getUniqueId());
        if (p1 == null || p2 == null || p1.getLevel() != p2.getLevel()) {
            player.sendMessage("§7» §cSelect Pos1 and Pos2 in the same world first using //wand or /rg pos1 & /rg pos2.");
            return;
        }

        int maxLimit = getPlayerRegionLimit(player);
        int currentCount = getOwnedRegions(player).size();
        if (maxLimit != -1 && currentCount >= maxLimit) {
            player.sendMessage("§7» §cYou reached your maximum region limit (§e" + maxLimit + "§c)!");
            return;
        }

        int minX = Math.min(p1.getFloorX(), p2.getFloorX());
        int minY = Math.min(p1.getFloorY(), p2.getFloorY());
        int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
        int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
        int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
        int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

        for (RegionData other : regions.values()) {
            if (!other.world.equalsIgnoreCase(p1.getLevel().getFolderName())) continue;
            if (minX <= other.maxX && maxX >= other.minX &&
                minY <= other.maxY && maxY >= other.minY &&
                minZ <= other.maxZ && maxZ >= other.minZ) {
                player.sendMessage("§7» §cThis selection overlaps with existing region §e" + other.name + "§c!");
                return;
            }
        }

        Map<String, Boolean> flags = new LinkedHashMap<>();
        for (String f : ALL_FLAGS) {
            boolean def = f.equals("mob-spawn") || f.equals("damage-animals") || f.equals("fall-damage") || f.equals("item-drop") || f.equals("item-pickup");
            flags.put(f, def);
        }

        RegionData region = new RegionData(name, player.getName(), p1.getLevel().getFolderName(), minX, minY, minZ, maxX, maxY, maxZ, new ArrayList<>(), flags);
        regions.put(name.toLowerCase(), region);
        saveRegions();
        clearSelectionOutline(player);
        player.sendMessage("§7» §aRegion §e" + name + " §acreated successfully!");
    }

    private void deleteRegion(Player player, String name) {
        RegionData r = regions.get(name.toLowerCase());
        if (r == null) {
            player.sendMessage("§7» §cRegion not found.");
            return;
        }
        if (!canManage(player, r)) {
            player.sendMessage("§7» §cYou are not the owner of this region.");
            return;
        }
        regions.remove(name.toLowerCase());
        saveRegions();
        player.sendMessage("§7» §aRegion §e" + r.name + " §adeleted.");
    }

    private void modifyMember(Player player, String regName, String target, boolean add) {
        RegionData r = regions.get(regName.toLowerCase());
        if (r == null || !canManage(player, r)) {
            player.sendMessage("§7» §cRegion not found or no permission.");
            return;
        }
        if (add) {
            if (!r.members.contains(target)) {
                r.members.add(target);
                saveRegions();
            }
            player.sendMessage("§7» §aAdded §e" + target + " §ato region §e" + r.name + "§a.");
        } else {
            r.members.removeIf(m -> m.equalsIgnoreCase(target));
            saveRegions();
            player.sendMessage("§7» §cRemoved §e" + target + " §cfrom region §e" + r.name + "§c.");
        }
    }

    private void setFlagCommand(Player player, String regName, String flag, boolean value) {
        RegionData r = regions.get(regName.toLowerCase());
        if (r == null || !canManage(player, r)) {
            player.sendMessage("§7» §cRegion not found or no permission.");
            return;
        }
        if (!ALL_FLAGS.contains(flag)) {
            player.sendMessage("§7» §cUnknown flag. Available: §e" + String.join(", ", ALL_FLAGS));
            return;
        }
        r.flags.put(flag, value);
        saveRegions();
        player.sendMessage("§7» §aFlag §e" + flag + " §aset to §b" + value + " §afor §e" + r.name + "§a.");
    }

    private int getPlayerRegionLimit(Player player) {
        if (player.hasPermission("krikregion.unlimited") || player.hasPermission("krikregion.admin") || player.isOp()) {
            return -1;
        }
        int best = getConfig().getInt("default-limit", 2);
        Map<String, Object> rankLimits = getConfig().getSection("rank-limits").getAllMap();
        for (Map.Entry<String, Object> entry : rankLimits.entrySet()) {
            String rank = entry.getKey().toLowerCase();
            if (player.hasPermission("krikregion.rank." + rank) || player.hasPermission("group." + rank)) {
                int val = Integer.parseInt(String.valueOf(entry.getValue()));
                if (val > best) best = val;
            }
        }
        for (int i = 1; i <= 100; i++) {
            if (player.hasPermission("krikregion.limit." + i) && i > best) {
                best = i;
            }
        }
        return best;
    }

    private String getMaxLimitDisplay(Player player) {
        int limit = getPlayerRegionLimit(player);
        return limit == -1 ? "∞" : String.valueOf(limit);
    }

    private List<RegionData> getOwnedRegions(Player player) {
        List<RegionData> list = new ArrayList<>();
        for (RegionData r : regions.values()) {
            if (r.owner.equalsIgnoreCase(player.getName()) || player.hasPermission("krikregion.admin") || player.isOp()) {
                list.add(r);
            }
        }
        return list;
    }

    private RegionData getRegionAt(Position pos) {
        if (pos == null || pos.getLevel() == null) return null;
        String world = pos.getLevel().getFolderName();
        int x = pos.getFloorX();
        int y = pos.getFloorY();
        int z = pos.getFloorZ();
        for (RegionData r : regions.values()) {
            if (r.world.equalsIgnoreCase(world) &&
                x >= r.minX && x <= r.maxX &&
                y >= r.minY && y <= r.maxY &&
                z >= r.minZ && z <= r.maxZ) {
                return r;
            }
        }
        return null;
    }

    private boolean canManage(Player player, RegionData r) {
        return r.owner.equalsIgnoreCase(player.getName()) || player.hasPermission("krikregion.admin") || player.isOp();
    }

    private boolean isMember(Player player, RegionData r) {
        if (canManage(player, r)) return true;
        for (String m : r.members) {
            if (m.equalsIgnoreCase(player.getName())) return true;
        }
        return false;
    }

    // ==================== WAND & 12 FLAGS PROTECTION EVENTS ====================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (block == null) return;

        // Clear visual outline if player touches fake structure block without wand
        Position vis = activeVisualBlocks.get(player.getUniqueId());
        if (vis != null && vis.getLevel() == block.getLevel() &&
            vis.getFloorX() == block.getFloorX() && vis.getFloorY() == block.getFloorY() && vis.getFloorZ() == block.getFloorZ()) {
            if (player.getInventory().getItemInHand().getId() != Item.WOODEN_AXE) {
                clearSelectionOutline(player);
            }
        }

        // SWorldEdit //wand Wooden Axe integration
        if (player.getInventory().getItemInHand().getId() == Item.WOODEN_AXE) {
            long now = System.currentTimeMillis();
            if (now - wandCooldown.getOrDefault(player.getUniqueId(), 0L) < 250) {
                event.setCancelled(true);
                return;
            }
            wandCooldown.put(player.getUniqueId(), now);

            if (event.getAction() == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
                setPos1(player, block);
                event.setCancelled(true);
                return;
            } else if (event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
                setPos2(player, block);
                event.setCancelled(true);
                return;
            }
        }

        RegionData r = getRegionAt(block);
        if (r == null || isMember(player, r)) return;

        int id = block.getId();
        if (isContainer(id)) {
            if (!r.getFlag("chest")) {
                event.setCancelled(true);
                player.sendMessage("§7» §cYou cannot open containers in this region.");
            }
        } else if (isInteractable(id)) {
            if (!r.getFlag("interact")) {
                event.setCancelled(true);
                player.sendMessage("§7» §cYou cannot interact here.");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();

        // SWorldEdit //wand left-click break support
        if (player.getInventory().getItemInHand().getId() == Item.WOODEN_AXE) {
            setPos1(player, block);
            event.setCancelled(true);
            return;
        }

        RegionData r = getRegionAt(block);
        if (r != null && !isMember(player, r) && !r.getFlag("block-break")) {
            event.setCancelled(true);
            player.sendMessage("§7» §cYou cannot break blocks in this region.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        RegionData r = getRegionAt(event.getBlock());
        if (r != null && !isMember(player, r) && !r.getFlag("block-place")) {
            event.setCancelled(true);
            player.sendMessage("§7» §cYou cannot place blocks in this region.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        RegionData r = getRegionAt(entity.getPosition());
        if (r == null) return;

        if (entity instanceof Player && event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            if (!r.getFlag("fall-damage")) {
                event.setCancelled(true);
                return;
            }
        }

        if (event instanceof EntityDamageByEntityEvent) {
            Entity damager = ((EntityDamageByEntityEvent) event).getDamager();
            if (entity instanceof Player && damager instanceof Player) {
                if (!r.getFlag("pvp")) {
                    event.setCancelled(true);
                    ((Player) damager).sendMessage("§7» §cPvP is disabled in this region.");
                }
            } else if (!(entity instanceof Player) && damager instanceof Player) {
                Player p = (Player) damager;
                if (!isMember(p, r) && !r.getFlag("damage-animals")) {
                    event.setCancelled(true);
                    p.sendMessage("§7» §cYou cannot damage animals/mobs in this region.");
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onExplode(EntityExplodeEvent event) {
        event.getBlockList().removeIf(b -> {
            RegionData r = getRegionAt(b);
            return r != null && !r.getFlag("explosion");
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        RegionData r = getRegionAt(p.getPosition());
        if (r != null && !isMember(p, r) && !r.getFlag("item-drop")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemPickup(InventoryPickupItemEvent event) {
        if (event.getInventory().getHolder() instanceof Player) {
            Player p = (Player) event.getInventory().getHolder();
            RegionData r = getRegionAt(event.getItem().getPosition());
            if (r != null && !isMember(p, r) && !r.getFlag("item-pickup")) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMobSpawn(EntitySpawnEvent event) {
        Entity e = event.getEntity();
        if (e instanceof EntityLiving && !(e instanceof Player)) {
            RegionData r = getRegionAt(e.getPosition());
            if (r != null && !r.getFlag("mob-spawn")) {
                e.close();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockIgnite(BlockIgniteEvent event) {
        RegionData r = getRegionAt(event.getBlock());
        if (r != null && !r.getFlag("fire")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBurn(BlockBurnEvent event) {
        RegionData r = getRegionAt(event.getBlock());
        if (r != null && !r.getFlag("fire")) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        activeVisualBlocks.remove(id);
        pos1Map.remove(id);
        pos2Map.remove(id);
        selectedRegionMap.remove(id);
        listedRegionsMap.remove(id);
    }

    private boolean isContainer(int id) {
        return id == BlockID.CHEST || id == BlockID.TRAPPED_CHEST || id == BlockID.ENDER_CHEST ||
               id == BlockID.FURNACE || id == BlockID.BURNING_FURNACE || id == BlockID.HOPPER_BLOCK ||
               id == BlockID.DROPPER || id == BlockID.DISPENSER || id == BlockID.SHULKER_BOX ||
               id == BlockID.UNDYED_SHULKER_BOX || id == BlockID.BARREL || id == BlockID.BLAST_FURNACE ||
               id == BlockID.SMOKER;
    }

    private boolean isInteractable(int id) {
        return id == BlockID.OAK_DOOR_BLOCK || id == BlockID.SPRUCE_DOOR_BLOCK || id == BlockID.BIRCH_DOOR_BLOCK ||
               id == BlockID.JUNGLE_DOOR_BLOCK || id == BlockID.ACACIA_DOOR_BLOCK || id == BlockID.DARK_OAK_DOOR_BLOCK ||
               id == BlockID.TRAPDOOR || id == BlockID.FENCE_GATE || id == BlockID.SPRUCE_FENCE_GATE ||
               id == BlockID.BIRCH_FENCE_GATE || id == BlockID.JUNGLE_FENCE_GATE || id == BlockID.DARK_OAK_FENCE_GATE ||
               id == BlockID.ACACIA_FENCE_GATE || id == BlockID.LEVER || id == BlockID.STONE_BUTTON ||
               id == BlockID.WOODEN_BUTTON || id == BlockID.ANVIL || id == BlockID.CRAFTING_TABLE ||
               id == BlockID.ENCHANTMENT_TABLE || id == BlockID.BED_BLOCK;
    }

    private static class RegionData {
        final String name;
        final String owner;
        final String world;
        final int minX, minY, minZ, maxX, maxY, maxZ;
        final List<String> members;
        final Map<String, Boolean> flags;

        RegionData(String name, String owner, String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, List<String> members, Map<String, Boolean> flags) {
            this.name = name;
            this.owner = owner;
            this.world = world;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.members = members;
            this.flags = flags;
        }

        boolean getFlag(String flag) {
            return flags.getOrDefault(flag, false);
        }
    }
}
