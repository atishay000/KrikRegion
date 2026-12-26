package com.krik.region;

import cn.nukkit.nbt.NBTIO;
import cn.nukkit.nbt.tag.CompoundTag;
import cn.nukkit.network.protocol.BlockEntityDataPacket;
import java.nio.ByteOrder;
import cn.nukkit.Player;
import cn.nukkit.block.Block;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.block.BlockPlaceEvent;
import cn.nukkit.event.player.PlayerFormRespondedEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.form.element.ElementButton;
import cn.nukkit.form.element.ElementInput;
import cn.nukkit.form.element.ElementLabel;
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
    private final Map<String, List<String>> playerRegionsCache = new HashMap<>();

    private static final int FORM_MAIN = 9001;
    private static final int FORM_CREATE = 9002;
    private static final int FORM_MY_REGIONS = 9003;
    private static final int FORM_MANAGE_REGION = 9004;
    private static final int FORM_ADD_MEMBER = 9005;
    private static final int FORM_REMOVE_MEMBER = 9006;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        this.saveDefaultConfig();
        this.saveResource("messages.yml", false);

        this.messages = new Config(new File(getDataFolder(), "messages.yml"), Config.YAML);
        this.regionsConfig = new Config(new File(getDataFolder(), "regions.yml"), Config.YAML);

        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("§aKrikRegion (KrikCraft GamePE Style) successfully enabled!");
                getServer().getScheduler().scheduleDelayedTask(this, () -> {
            for (cn.nukkit.command.Command cmd : getServer().getCommandMap().getCommands().values()) {
                String desc = cmd.getDescription();
                if (desc != null && !desc.isEmpty()) {
                    cmd.setDescription(toSmallCaps(desc));
                }
            }
        }, 1);
    }
    private String toSmallCaps(String text) {
        String normal = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
        String small  = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀsᴛᴜᴠᴡxʏᴢᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀsᴛᴜᴠᴡxʏᴢ";
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            int index = normal.indexOf(c);
            sb.append(index != -1 ? small.charAt(index) : c);
        }
        return sb.toString();
    }

    @Override
    public void onDisable() {
        if (regionsConfig != null) {
            regionsConfig.save();
        }
    }

    public String getMsg(String key) {
        String prefix = this.getConfig().getString("prefix", "&8[&b&lKrikCraft&8] &r");
        String text = this.messages.getString(key, "&cMessage missing: " + key);
        return TextFormat.colorize('&', prefix + text);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(getMsg("only-in-game"));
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
            Item wand = Item.get(Item.WOODEN_AXE, 0, 1);
            String wandName = this.getConfig().getString("wand-name", "&r&6&lʀᴇɢɪᴏɴ ᴡᴀɴᴅ");
            wand.setCustomName(TextFormat.colorize('&', wandName));
            player.getInventory().addItem(wand);
            player.sendMessage(getMsg("wand-received"));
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
                    player.sendMessage(getMsg("usage-delete"));
                } else {
                    deleteRegion(player, args[1]);
                }
                break;

            case "addmember":
                if (args.length < 3) {
                    player.sendMessage(getMsg("usage-addmember"));
                } else {
                    addMember(player, args[1], args[2]);
                }
                break;

            case "removemember":
                if (args.length < 3) {
                    player.sendMessage(getMsg("usage-removemember"));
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

    // ================= GAMEPE STYLE UI MENUS =================

    public void openMainMenu(Player player) {
        String name = player.getName();
        String p1 = pos1Map.containsKey(name) ? formatPos(pos1Map.get(name)) : "§cNot Set";
        String p2 = pos2Map.containsKey(name) ? formatPos(pos2Map.get(name)) : "§cNot Set";

        FormWindowSimple form = new FormWindowSimple(
                "§l§bᴋʀɪᴋᴄʀᴀꜰᴛ §8| §0ʀᴇɢɪᴏɴ ᴍᴇɴᴜ",
                "§7Apne area ko protect karne ke liye niche diye gaye options chunein:\n\n" +
                "§e▪ Pos 1: §f" + p1 + "\n" +
                "§e▪ Pos 2: §f" + p2 + "\n"
        );

        form.addButton(new ElementButton("§l§2Set Position 1\n§r§8Pehla kona set karein"));
        form.addButton(new ElementButton("§l§2Set Position 2\n§r§8Doosra kona set karein"));
        form.addButton(new ElementButton("§l§1Create Region\n§r§8Naya region banayein"));
        form.addButton(new ElementButton("§l§6My Regions\n§r§8Apne regions manage karein"));
        form.addButton(new ElementButton("§l§5Get Region Wand\n§r§8Wooden Axe lein"));
        form.addButton(new ElementButton("§l§cClose Menu"));

        player.showFormWindow(form, FORM_MAIN);
    }

    public void openCreateMenu(Player player) {
        String name = player.getName();
        if (!pos1Map.containsKey(name) || !pos2Map.containsKey(name)) {
            player.sendMessage(getMsg("select-pos-first"));
            return;
        }

        FormWindowCustom form = new FormWindowCustom("§l§bᴄʀᴇᴀᴛᴇ ɴᴇᴡ ʀᴇɢɪᴏɴ");
        form.addElement(new ElementLabel("§7Pos 1: §e" + formatPos(pos1Map.get(name)) + "\n§7Pos 2: §e" + formatPos(pos2Map.get(name))));
        form.addElement(new ElementInput("§l§1Region Name:", "jaise: myhome"));

        player.showFormWindow(form, FORM_CREATE);
    }

    public void openMyRegionsMenu(Player player) {
        List<String> owned = getOwnedRegions(player.getName());
        if (owned.isEmpty()) {
            player.sendMessage(getMsg("no-regions"));
            return;
        }

        playerRegionsCache.put(player.getName(), owned);

        FormWindowSimple form = new FormWindowSimple(
                "§l§6ᴍʏ ʀᴇɢɪᴏɴs",
                "§7Manage karne ke liye kisi region par click karein:"
        );

        for (String rg : owned) {
            form.addButton(new ElementButton("§l§2" + rg + "\n§r§8Click to manage"));
        }
        form.addButton(new ElementButton("§l§cBack"));

        player.showFormWindow(form, FORM_MY_REGIONS);
    }

    public void openManageRegionMenu(Player player, String rgName) {
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(getMsg("region-not-found"));
            return;
        }

        selectedRegion.put(player.getName(), rgName);
        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        List<String> members = regionsConfig.getStringList("regions." + rgName + ".members");
        String memberText = members.isEmpty() ? "None" : String.join(", ", members);

        FormWindowSimple form = new FormWindowSimple(
                "§l§8ʀᴇɢɪᴏɴ: §2" + rgName,
                "§e▪ Owner: §f" + owner + "\n" +
                "§e▪ Members: §f" + memberText + "\n"
        );

        form.addButton(new ElementButton("§l§2Add Member\n§r§8Friend ko access dein"));
        form.addButton(new ElementButton("§l§6Remove Member\n§r§8Member hatayein"));
        form.addButton(new ElementButton("§l§4Delete Region\n§r§8Region hamesha ke liye hatayein"));
        form.addButton(new ElementButton("§l§8Back"));

        player.showFormWindow(form, FORM_MANAGE_REGION);
    }

    public void openAddMemberMenu(Player player, String rgName) {
        FormWindowCustom form = new FormWindowCustom("§l§2ᴀᴅᴅ ᴍᴇᴍʙᴇʀ §8(" + rgName + ")");
        form.addElement(new ElementInput("§l§1Player ka naam likhein:", "jaise: Steve"));
        player.showFormWindow(form, FORM_ADD_MEMBER);
    }

    public void openRemoveMemberMenu(Player player, String rgName) {
        FormWindowCustom form = new FormWindowCustom("§l§6ʀᴇᴍᴏᴠᴇ ᴍᴇᴍʙᴇʀ §8(" + rgName + ")");
        form.addElement(new ElementInput("§l§1Player ka naam likhein:", "jaise: Steve"));
        player.showFormWindow(form, FORM_REMOVE_MEMBER);
    }

    @EventHandler
    public void onFormResponse(PlayerFormRespondedEvent event) {
        Player player = event.getPlayer();
        int formId = event.getFormID();

        if (event.wasClosed() || event.getResponse() == null) {
            return;
        }

        if (formId == FORM_MAIN && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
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
                    Item guiWand = Item.get(Item.WOODEN_AXE, 0, 1);
                    guiWand.setCustomName(TextFormat.colorize('&', this.getConfig().getString("wand-name", "&6&lKrik Wand")));
                    player.getInventory().addItem(guiWand);
                    player.sendMessage(getMsg("wand-received"));
                    break;
            }
        } else if (formId == FORM_CREATE && event.getResponse() instanceof FormResponseCustom) {
            String rgName = ((FormResponseCustom) event.getResponse()).getInputResponse(1);
            if (rgName == null || rgName.trim().isEmpty()) {
                player.sendMessage(getMsg("invalid-region-name"));
                return;
            }
            createRegion(player, rgName.trim());
        } else if (formId == FORM_MY_REGIONS && event.getResponse() instanceof FormResponseSimple) {
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            List<String> owned = playerRegionsCache.getOrDefault(player.getName(), Collections.emptyList());
            if (btn >= 0 && btn < owned.size()) {
                openManageRegionMenu(player, owned.get(btn));
            } else {
                openMainMenu(player);
            }
        } else if (formId == FORM_MANAGE_REGION && event.getResponse() instanceof FormResponseSimple) {
            String rgName = selectedRegion.get(player.getName());
            if (rgName == null) return;
            int btn = ((FormResponseSimple) event.getResponse()).getClickedButtonId();
            switch (btn) {
                case 0:
                    openAddMemberMenu(player, rgName);
                    break;
                case 1:
                    openRemoveMemberMenu(player, rgName);
                    break;
                case 2:
                    deleteRegion(player, rgName);
                    break;
                case 3:
                    openMyRegionsMenu(player);
                    break;
            }
        } else if (formId == FORM_ADD_MEMBER && event.getResponse() instanceof FormResponseCustom) {
            String rgName = selectedRegion.get(player.getName());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(0);
            if (rgName != null && target != null && !target.trim().isEmpty()) {
                addMember(player, rgName, target.trim());
            }
        } else if (formId == FORM_REMOVE_MEMBER && event.getResponse() instanceof FormResponseCustom) {
            String rgName = selectedRegion.get(player.getName());
            String target = ((FormResponseCustom) event.getResponse()).getInputResponse(0);
            if (rgName != null && target != null && !target.trim().isEmpty()) {
                removeMember(player, rgName, target.trim());
            }
        }
    }

    // ================= REGION LOGIC =================

    private void setPos1(Player player, Position pos) {
        pos1Map.put(player.getName(), pos.floor());
        player.sendMessage(getMsg("pos1-set").replace("{pos}", formatPos(pos)));
        showSelectionBox(player, pos1Map.get(player.getName()), pos2Map.get(player.getName()));
    }

    private void setPos2(Player player, Position pos) {
        pos2Map.put(player.getName(), pos.floor());
        player.sendMessage(getMsg("pos2-set").replace("{pos}", formatPos(pos)));
        showSelectionBox(player, pos1Map.get(player.getName()), pos2Map.get(player.getName()));
    }
    private final Map<String, Position> activeBoxBlock = new HashMap<>();

    private void showSelectionBox(Player player, Position p1, Position p2) {
        if (p1 == null || p2 == null || !p1.getLevel().equals(p2.getLevel())) return;

        hideSelectionBox(player);

        int minX = Math.min(p1.getFloorX(), p2.getFloorX());
        int minY = Math.min(p1.getFloorY(), p2.getFloorY());
        int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());

        int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
        int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
        int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

        int sizeX = (maxX - minX) + 1;
        int sizeY = (maxY - minY) + 1;
        int sizeZ = (maxZ - minZ) + 1;

        int bx = minX;
        int by = Math.max(1, minY - 1);
        int bz = minZ;

        Block fakeBlock = Block.get(Block.STRUCTURE_BLOCK);
        fakeBlock.x = bx;
        fakeBlock.y = by;
        fakeBlock.z = bz;
        fakeBlock.level = player.getLevel();
        player.getLevel().sendBlocks(new Player[]{player}, new Block[]{fakeBlock});

        try {
            CompoundTag nbt = new CompoundTag()
                    .putString("id", "StructureBlock")
                    .putInt("x", bx)
                    .putInt("y", by)
                    .putInt("z", bz)
                    .putInt("data", 1)
                    .putInt("xStructureOffset", minX - bx)
                    .putInt("yStructureOffset", minY - by)
                    .putInt("zStructureOffset", minZ - bz)
                    .putInt("xStructureSize", sizeX)
                    .putInt("yStructureSize", sizeY)
                    .putInt("zStructureSize", sizeZ)
                    .putByte("showBoundingBox", (byte) 1);

            BlockEntityDataPacket pk = new BlockEntityDataPacket();
            pk.x = bx;
            pk.y = by;
            pk.z = bz;
            pk.namedTag = NBTIO.write(nbt, ByteOrder.LITTLE_ENDIAN, true);
            player.dataPacket(pk);

            activeBoxBlock.put(player.getName(), new Position(bx, by, bz, player.getLevel()));
        } catch (Exception ignored) {}
    }

    private void hideSelectionBox(Player player) {
        Position old = activeBoxBlock.remove(player.getName());
        if (old != null && old.getLevel() != null) {
            Block realBlock = old.getLevel().getBlock(old);
            player.getLevel().sendBlocks(new Player[]{player}, new Block[]{realBlock});
        }
    }

    private void createRegion(Player player, String rgName) {
        String pName = player.getName();
        rgName = rgName.toLowerCase();

        if (!rgName.matches("^[a-z0-9_]{2,16}$")) {
            player.sendMessage(getMsg("invalid-region-name"));
            return;
        }

        if (!pos1Map.containsKey(pName) || !pos2Map.containsKey(pName)) {
            player.sendMessage(getMsg("select-pos-first"));
            return;
        }

        if (regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(getMsg("region-exists"));
            return;
        }

        Position p1 = pos1Map.get(pName);
        Position p2 = pos2Map.get(pName);

        if (!p1.getLevel().getFolderName().equals(p2.getLevel().getFolderName())) {
            player.sendMessage(getMsg("different-worlds"));
            return;
        }

        int maxRegions = getConfig().getInt("max-regions-per-player", 2);
        if (!player.hasPermission("krikregion.admin") && getOwnedRegions(pName).size() >= maxRegions) {
            player.sendMessage(getMsg("max-regions-reached").replace("{max}", String.valueOf(maxRegions)));
            return;
        }

        int minX = Math.min(p1.getFloorX(), p2.getFloorX());
        int maxX = Math.max(p1.getFloorX(), p2.getFloorX());
        int minY = Math.min(p1.getFloorY(), p2.getFloorY());
        int maxY = Math.max(p1.getFloorY(), p2.getFloorY());
        int minZ = Math.min(p1.getFloorZ(), p2.getFloorZ());
        int maxZ = Math.max(p1.getFloorZ(), p2.getFloorZ());

        int size = (maxX - minX + 1) * (maxZ - minZ + 1);
        int maxSize = getConfig().getInt("max-region-size", 5000);
        if (!player.hasPermission("krikregion.admin") && size > maxSize) {
            player.sendMessage(getMsg("region-too-big").replace("{max}", String.valueOf(maxSize)));
            return;
        }

        String world = p1.getLevel().getFolderName();
        if (isOverlapping(world, minX, maxX, minY, maxY, minZ, maxZ)) {
            player.sendMessage(getMsg("region-overlap"));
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
        regionsConfig.save();

        pos1Map.remove(pName);
        pos2Map.remove(pName);
        hideSelectionBox(player);

        player.sendMessage(getMsg("region-created").replace("{region}", rgName));
    }

    private void deleteRegion(Player player, String rgName) {
        rgName = rgName.toLowerCase();
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(getMsg("region-not-found"));
            return;
        }

        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        if (!owner.equalsIgnoreCase(player.getName()) && !player.hasPermission("krikregion.admin")) {
            player.sendMessage(getMsg("not-region-owner"));
            return;
        }

        Map<String, Object> all = regionsConfig.getSection("regions").getAllMap();
        all.remove(rgName);
        regionsConfig.set("regions", all);
        regionsConfig.save();

        player.sendMessage(getMsg("region-deleted").replace("{region}", rgName));
    }

    private void addMember(Player player, String rgName, String target) {
        rgName = rgName.toLowerCase();
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(getMsg("region-not-found"));
            return;
        }

        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        if (!owner.equalsIgnoreCase(player.getName()) && !player.hasPermission("krikregion.admin")) {
            player.sendMessage(getMsg("not-region-owner"));
            return;
        }

        List<String> members = regionsConfig.getStringList("regions." + rgName + ".members");
        if (!members.contains(target)) {
            members.add(target);
            regionsConfig.set("regions." + rgName + ".members", members);
            regionsConfig.save();
        }

        player.sendMessage(getMsg("member-added").replace("{player}", target).replace("{region}", rgName));
    }

    private void removeMember(Player player, String rgName, String target) {
        rgName = rgName.toLowerCase();
        if (!regionsConfig.exists("regions." + rgName)) {
            player.sendMessage(getMsg("region-not-found"));
            return;
        }

        String owner = regionsConfig.getString("regions." + rgName + ".owner");
        if (!owner.equalsIgnoreCase(player.getName()) && !player.hasPermission("krikregion.admin")) {
            player.sendMessage(getMsg("not-region-owner"));
            return;
        }

        List<String> members = regionsConfig.getStringList("regions." + rgName + ".members");
        members.removeIf(m -> m.equalsIgnoreCase(target));
        regionsConfig.set("regions." + rgName + ".members", members);
        regionsConfig.save();

        player.sendMessage(getMsg("member-removed").replace("{player}", target).replace("{region}", rgName));
    }

    // ================= PROTECTION & WAND EVENTS =================

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Item item = player.getInventory().getItemInHand();
if (item != null && item.getId() == Item.WOODEN_AXE) {
    setPos1(player, event.getBlock().getLocation());
    return;
}

        if (!canBuild(player, event.getBlock().getLocation())) {
            event.setCancelled(true);
            player.sendMessage(getMsg("no-build-permission"));
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (!canBuild(player, event.getBlock().getLocation())) {
            event.setCancelled(true);
            player.sendMessage(getMsg("no-build-permission"));
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        Item item = event.getItem();

        if (item != null && item.getId() == Item.WOODEN_AXE) {
    if (event.getAction() == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK) {
        setPos1(player, block.getLocation());
        return;
    } else if (event.getAction() == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
        setPos2(player, block.getLocation());
        return;
    }
}

        if (block != null && !canBuild(player, block.getLocation())) {
            event.setCancelled(true);
            player.sendMessage(getMsg("no-interact-permission"));
        }
    }

    // ================= HELPER METHODS =================

    private boolean canBuild(Player player, Location loc) {
        if (player.hasPermission("krikregion.admin")) {
            return true;
        }

        String rg = getRegionAt(loc);
        if (rg == null) {
            return true;
        }

        String owner = regionsConfig.getString("regions." + rg + ".owner", "");
        if (owner.equalsIgnoreCase(player.getName())) {
            return true;
        }

        List<String> members = regionsConfig.getStringList("regions." + rg + ".members");
        for (String m : members) {
            if (m.equalsIgnoreCase(player.getName())) {
                return true;
            }
        }
        return false;
    }

    private String getRegionAt(Location loc) {
        if (!regionsConfig.exists("regions")) return null;
        String world = loc.getLevel().getFolderName();
        int x = loc.getFloorX();
        int y = loc.getFloorY();
        int z = loc.getFloorZ();

        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String p = "regions." + rg;
            if (!world.equals(regionsConfig.getString(p + ".world"))) continue;
            if (x >= regionsConfig.getInt(p + ".minX") && x <= regionsConfig.getInt(p + ".maxX")
                    && y >= regionsConfig.getInt(p + ".minY") && y <= regionsConfig.getInt(p + ".maxY")
                    && z >= regionsConfig.getInt(p + ".minZ") && z <= regionsConfig.getInt(p + ".maxZ")) {
                return rg;
            }
        }
        return null;
    }

    private boolean isOverlapping(String world, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        if (!regionsConfig.exists("regions")) return false;
        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String p = "regions." + rg;
            if (!world.equals(regionsConfig.getString(p + ".world"))) continue;
            boolean overlapX = minX <= regionsConfig.getInt(p + ".maxX") && maxX >= regionsConfig.getInt(p + ".minX");
            boolean overlapY = minY <= regionsConfig.getInt(p + ".maxY") && maxY >= regionsConfig.getInt(p + ".minY");
            boolean overlapZ = minZ <= regionsConfig.getInt(p + ".maxZ") && maxZ >= regionsConfig.getInt(p + ".minZ");
            if (overlapX && overlapY && overlapZ) {
                return true;
            }
        }
        return false;
    }

    private List<String> getOwnedRegions(String playerName) {
        List<String> list = new ArrayList<>();
        if (!regionsConfig.exists("regions")) return list;
        for (String rg : regionsConfig.getSection("regions").getKeys(false)) {
            String owner = regionsConfig.getString("regions." + rg + ".owner", "");
            if (owner.equalsIgnoreCase(playerName)) {
                list.add(rg);
            }
        }
        return list;
    }

    private String formatPos(Position pos) {
        return pos.getFloorX() + ", " + pos.getFloorY() + ", " + pos.getFloorZ();
    }
}
